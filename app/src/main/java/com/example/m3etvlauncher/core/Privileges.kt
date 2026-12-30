package com.example.m3etvlauncher.core

import android.content.Context
import android.os.Build
import com.example.m3etvlauncher.shizuku.ShizukuManager

/** Grants every permission/role our features need, using Shizuku. */
object Privileges {
    private fun c(ctx: Context, cls: String) = android.content.ComponentName(ctx.packageName, cls).flattenToShortString()

    const val TV_LISTINGS = "android.permission.READ_TV_LISTINGS"

    /** Whether this device knows the permission for TV listings. */
    fun hasTvListings(ctx: Context): Boolean = runCatching { ctx.packageManager.getPermissionInfo(TV_LISTINGS, 0) }.isSuccess

    suspend fun grantAll(ctx: Context): List<Pair<String, Boolean>> {
        val pkg = ctx.packageName
        val results = mutableListOf<Pair<String, Boolean>>()
        suspend fun run(label: String, cmd: String) {
            results += label to (ShizukuManager.tryExec(cmd)?.ok == true)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            run("Bluetooth 接続", "pm grant $pkg android.permission.BLUETOOTH_CONNECT")
            run("Bluetooth スキャン", "pm grant $pkg android.permission.BLUETOOTH_SCAN")
        }
        run("マイク", "pm grant $pkg android.permission.RECORD_AUDIO")
        if (Build.VERSION.SDK_INT >= 33) run("写真", "pm grant $pkg android.permission.READ_MEDIA_IMAGES")
        else run("写真", "pm grant $pkg android.permission.READ_EXTERNAL_STORAGE")
        // READ_EPG_DATA comes with the installation and cannot be granted; phones and some boxes have no listings at all.
        if (hasTvListings(ctx)) run("番組情報", "pm grant $pkg $TV_LISTINGS")
        run("使用状況", "appops set $pkg GET_USAGE_STATS allow")
        run("通知の読み取り", "cmd notification allow_listener ${c(ctx, "com.example.m3etvlauncher.service.NotificationService")}")
        run("設定の書き込み", "appops set $pkg WRITE_SETTINGS allow")
        return results
    }

    /** The overlay service is shared: volume display, taught buttons, side panel and the phone's pointer. */
    fun overlayNeeded(p: com.example.m3etvlauncher.data.Prefs) = p.volumeOverlay || p.buttons.isNotEmpty()

    fun overlayEnabled(ctx: Context) = runCatching { android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_accessibility_services") }.getOrNull().orEmpty().contains("${ctx.packageName}/")

    suspend fun enableVolumeOverlay(ctx: Context, enable: Boolean): Boolean {
        val comp = c(ctx, "com.example.m3etvlauncher.service.VolumeAccessibilityService")
        val cur = ShizukuManager.tryExec("settings get secure enabled_accessibility_services")?.out?.trim()
            ?.takeIf { it != "null" }.orEmpty()
        val set = cur.split(':').filter { it.isNotBlank() }.toMutableSet()
        if (enable) set += comp else set -= comp
        val r1 = ShizukuManager.tryExec("settings put secure enabled_accessibility_services '${set.joinToString(":")}'")
        val r2 = ShizukuManager.tryExec("settings put secure accessibility_enabled ${if (set.isEmpty()) 0 else 1}")
        return r1?.ok == true && r2?.ok == true
    }

    /**
     * The keyboard's id exactly as the system lists it ("pkg/.service.LauncherIme"). `ime enable`
     * only accepts that form; the fully-qualified "pkg/pkg.service.LauncherIme" was rejected as an
     * unknown input method, so switching failed even with Shizuku running.
     */
    fun imeId(ctx: Context): String =
        ctx.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            ?.inputMethodList?.firstOrNull { it.packageName == ctx.packageName }?.id
            ?: android.content.ComponentName(ctx.packageName, "${ctx.packageName}.service.LauncherIme").flattenToShortString()

    fun isKeyboardSelected(ctx: Context): Boolean =
        android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD) == imeId(ctx)

    /** Enables and selects the keyboard; returns null on success, otherwise the reason. */
    suspend fun enableKeyboard(ctx: Context): String? {
        ShizukuManager.refresh()
        when (ShizukuManager.state.value) {
            com.example.m3etvlauncher.shizuku.ShizukuState.NotRunning -> return "Shizuku が起動していません"
            com.example.m3etvlauncher.shizuku.ShizukuState.NoPermission -> {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { ShizukuManager.requestPermission() }
                return "Shizuku の許可が必要です。表示された画面で「常に許可」を選んでから、もう一度押してください"
            }
            com.example.m3etvlauncher.shizuku.ShizukuState.Ready -> Unit
        }
        val id = imeId(ctx)
        val en = ShizukuManager.tryExec("ime enable ${Parsers.shQuote(id)}") ?: return "Shizuku でコマンドを実行できませんでした"
        val set = ShizukuManager.tryExec("ime set ${Parsers.shQuote(id)}") ?: return "Shizuku でコマンドを実行できませんでした"
        kotlinx.coroutines.delay(300)
        if (isKeyboardSelected(ctx)) ctx.getSharedPreferences("keep", Context.MODE_PRIVATE).edit().putBoolean("keyboard", true).apply()
        return if (isKeyboardSelected(ctx)) null
        else (set.err.ifBlank { set.out }.ifBlank { en.err.ifBlank { en.out } }).trim().ifBlank { "切り替えが反映されませんでした" }
    }

    suspend fun enableScreensaver(ctx: Context): Boolean {
        val comp = c(ctx, "com.example.m3etvlauncher.service.LauncherDream")
        val ok = ShizukuManager.tryExec(
            "settings put secure screensaver_components $comp && settings put secure screensaver_enabled 1"
        )?.ok == true
        if (ok) ctx.getSharedPreferences("keep", Context.MODE_PRIVATE).edit().putBoolean("screensaver", true).apply()
        return ok
    }

    private suspend fun dreaming(): Boolean {
        val d = ShizukuManager.tryExec("dumpsys dreams")?.out ?: return false
        return Regex("mCurrentDream=(?!null)\\S").containsMatchIn(d) || d.contains("mIsDreaming=true") || d.contains("isDreaming=true")
    }

    /**
     * Starts the screensaver now. The old way (`am start com.android.systemui/.Somnambulator`) does
     * nothing on Android TV, whose System UI has no such activity. Tries, in order:
     * `cmd dreams start-dreaming`, IDreamManager.dream() through Shizuku, then the in-app screensaver.
     * Returns a message describing what happened.
     */
    suspend fun startScreensaver(ctx: Context): String {
        val tried = mutableListOf<String>()
        // Starting it once must not change which screensaver the TV uses: another one stays the default, and ours shows in the app.
        val ours = runCatching { android.provider.Settings.Secure.getString(ctx.contentResolver, "screensaver_components") }.getOrNull().orEmpty().contains(ctx.packageName)
        if (ShizukuManager.ready && ours) {
            val r = ShizukuManager.tryExec("cmd dreams start-dreaming")
            kotlinx.coroutines.delay(1500)
            if (dreaming()) return "スクリーンセーバーを開始しました"
            tried += "cmd dreams: ${(r?.err?.ifBlank { r.out } ?: "実行できません").trim().take(80)}"
            val e = ShizukuManager.startDream()
            kotlinx.coroutines.delay(1500)
            if (dreaming()) return "スクリーンセーバーを開始しました"
            tried += "IDreamManager: ${e.ifBlank { "開始されませんでした" }.take(80)}"
        } else tried += if (ours) "Shizuku 未接続" else "テレビの既定は別のスクリーンセーバーです"
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            ctx.startActivity(android.content.Intent(ctx, com.example.m3etvlauncher.ui.screensaver.ScreensaverActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return "アプリ内のスクリーンセーバーを表示しました（${tried.joinToString(" / ")}）"
    }

    /** One line per integration: is it set up, and if not, what is missing. */
    suspend fun diagnose(ctx: Context): List<Pair<String, String>> {
        val cr = ctx.contentResolver
        fun secure(k: String) = runCatching { android.provider.Settings.Secure.getString(cr, k) }.getOrNull().orEmpty()
        val pkg = ctx.packageName
        val ime = imeId(ctx)
        val keyboard = when {
            secure("default_input_method") == ime -> "使用中"
            secure("enabled_input_methods").contains(ime) -> "有効（未選択）"
            else -> "無効"
        }
        val dream = if (secure("screensaver_components").contains(pkg)) "M3E を使用中" else "他のスクリーンセーバー"
        val a11y = if (secure("enabled_accessibility_services").contains(pkg)) "有効" else "無効"
        val notif = if (secure("enabled_notification_listeners").contains(pkg)) "許可済み" else "未許可"
        val usage = runCatching {
            val ops = ctx.getSystemService(android.app.AppOpsManager::class.java)
            ops.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), pkg) == android.app.AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
        val home = runCatching {
            ctx.packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        }.getOrNull()
        return listOf(
            "デフォルトのホーム" to if (home == pkg) "M3E Launcher" else (home ?: "未設定（選択画面）"),
            "M3E キーボード" to keyboard,
            "スクリーンセーバー" to dream,
            "音量表示（ユーザー補助）" to a11y,
            "通知の読み取り" to notif,
            "使用状況へのアクセス" to if (usage) "許可済み" else "未許可",
        )
    }

    /** Re-applies integrations the user turned on, if the system reset them. */
    suspend fun keepServices(ctx: Context, prefs: com.example.m3etvlauncher.data.Prefs) {
        if (!prefs.keepServices || !ShizukuManager.ready) return
        val cr = ctx.contentResolver
        fun secure(k: String) = runCatching { android.provider.Settings.Secure.getString(cr, k) }.getOrNull().orEmpty()
        if (secure("enabled_input_methods").contains(imeId(ctx)) && secure("default_input_method").isNotEmpty() &&
            ctx.getSharedPreferences("keep", Context.MODE_PRIVATE).getBoolean("keyboard", false) && !isKeyboardSelected(ctx)) enableKeyboard(ctx)
        if (overlayNeeded(prefs) && !secure("enabled_accessibility_services").contains(ctx.packageName)) enableVolumeOverlay(ctx, true)
        if (ctx.getSharedPreferences("keep", Context.MODE_PRIVATE).getBoolean("screensaver", false) && !secure("screensaver_components").contains(ctx.packageName)) enableScreensaver(ctx)
    }
}
