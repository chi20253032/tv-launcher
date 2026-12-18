package com.example.m3etvlauncher.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

data class AppEntry(
    val packageName: String,
    val label: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap,
    val isTvApp: Boolean,
    /** Monochrome layer of the adaptive icon (Android 13+), for themed icons. */
    val mono: ImageBitmap? = null,
    /** Foreground layer of the adaptive icon (the logo without its background), for color extraction. */
    val fg: ImageBitmap? = null,
)

class AppRepository(private val context: Context) {
    private val pm = context.packageManager

    /** What decides how icons are drawn. */
    data class IconConfig(
        val iconPack: String = "", val themed: Boolean = true, val appIcons: Map<String, String> = emptyMap(),
        val style: String = "app", val themeColor: Int = 0xFF6750A4.toInt(), val tvPackIcons: Boolean = true,
    )

    suspend fun loadApps(iconPack: String = "", themed: Boolean = true): List<AppEntry> = loadApps(IconConfig(iconPack, themed))

    /** [only]: load just these packages (the ones on screen first), or all apps when null. */
    suspend fun loadApps(cfg: IconConfig, only: Set<String>? = null): List<AppEntry> = withContext(Dispatchers.IO) { kotlinx.coroutines.coroutineScope {
        val iconPack = cfg.iconPack; val themed = cfg.themed
        val builtin = iconPack.takeIf { it.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX) }
        val pack = iconPack.takeIf { it.isNotBlank() && builtin == null }?.let { com.example.m3etvlauncher.core.IconPacks.load(context, it) }
        val leanback = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0
        )
        val normal = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        )
        val tvPkgs = leanback.map { it.activityInfo.packageName }.toSet()
        // Apps load in parallel (icons are the slow part), and each icon is loaded once.
        (leanback + normal)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName && (only == null || it.activityInfo.packageName in only) }
            .map { ri -> async {
                val ai = ri.activityInfo
                val raw = ri.loadIcon(pm)
                val adaptive = raw as? android.graphics.drawable.AdaptiveIconDrawable
                val banner: Drawable? = ai.loadBanner(pm) ?: ai.applicationInfo.loadBanner(pm)
                AppEntry(
                    packageName = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    // With an icon pack the pack's icons are shown, also where the TV home would show the banner.
                    banner = if (iconPack.isBlank() || !cfg.tvPackIcons) banner?.toImage(320, 180) else null,
                    icon = run {
                        val own = cfg.appIcons[ai.packageName]
                        val shape = own?.takeIf { it.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX) } ?: builtin
                        val packed = if (own != null) null else pack?.icon(android.content.ComponentName(ai.packageName, ai.name))
                        when {
                            own == "original" -> raw.toImage(192, 192)
                            own?.startsWith("file:") == true -> runCatching {
                                val f = java.io.File(context.filesDir, "custom_icons/${ai.packageName}.png")
                                val pic = android.graphics.drawable.BitmapDrawable(context.resources, android.graphics.BitmapFactory.decodeFile(f.path))
                                com.example.m3etvlauncher.core.IconShapes.render(builtin ?: (com.example.m3etvlauncher.core.IconShapes.PREFIX + "circle"), pic)!!.asImageBitmap()
                            }.getOrElse { raw.toImage(192, 192) }
                            packed != null -> packed.toImage(192, 192)
                            shape != null -> cachedShape(ai, shape, cfg, raw)?.asImageBitmap() ?: raw.toImage(192, 192)
                            pack != null -> pack.fallback(raw)?.asImageBitmap() ?: raw.toImage(192, 192)
                            else -> raw.toImage(192, 192)
                        }
                    },
                    isTvApp = ai.packageName in tvPkgs,
                    fg = runCatching { adaptive?.foreground?.toImage(64, 64) }.getOrNull(),
                    mono = if (themed && iconPack.isBlank() && android.os.Build.VERSION.SDK_INT >= 33)
                        runCatching { adaptive?.monochrome?.toImage(192, 192) }.getOrNull() else null,
                )
            } }
            .awaitAll()
            .sortedBy { it.label.lowercase() }
    } }

    private val calendars by lazy {
        runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet()) +
            setOf("com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar")
    }
    private fun isCalendar(pkg: String) = pkg in calendars
    private val clocks by lazy {
        runCatching { pm.queryIntentActivities(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 0).map { it.activityInfo.packageName }.toSet() }.getOrDefault(emptySet()) +
            setOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage")
    }
    fun isClock(pkg: String) = pkg in clocks

    /** The clock icon of the built-in pack at the current minute, or null when [pkg] isn't a clock or no shape applies. */
    fun clockIcon(pkg: String, cfg: IconConfig): ImageBitmap? {
        if (!isClock(pkg)) return null
        val own = cfg.appIcons[pkg]
        if (own != null && !own.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX)) return null
        val shape = own ?: cfg.iconPack.takeIf { it.startsWith(com.example.m3etvlauncher.core.IconShapes.PREFIX) } ?: return null
        val raw = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return null
        return com.example.m3etvlauncher.core.IconShapes.renderClock(shape, raw, style = cfg.style, themeColor = cfg.themeColor)?.asImageBitmap()
    }

    /** Built-in shaped icons are kept on disk, so later starts don't draw them again. */
    private fun cachedShape(ai: android.content.pm.ActivityInfo, shape: String, cfg: IconConfig, raw: Drawable): Bitmap? {
        val ver = runCatching { pm.getPackageInfo(ai.packageName, 0).let { "${it.longVersionCode}-${it.lastUpdateTime}" } }.getOrDefault("0")
        val key = "${ai.packageName}_${ai.name.hashCode()}_${ver}_${shape.removePrefix(com.example.m3etvlauncher.core.IconShapes.PREFIX)}_${cfg.style}_${if (cfg.style == "theme") cfg.themeColor else 0}".replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = java.io.File(context.cacheDir, "icons").apply { mkdirs() }
        val f = java.io.File(dir, "$key.png")
        if (isClock(ai.packageName)) return com.example.m3etvlauncher.core.IconShapes.renderClock(shape, raw, style = cfg.style, themeColor = cfg.themeColor)
        if (isCalendar(ai.packageName)) return com.example.m3etvlauncher.core.IconShapes.renderCalendar(shape, raw, style = cfg.style, themeColor = cfg.themeColor)
        if (f.exists()) runCatching { android.graphics.BitmapFactory.decodeFile(f.path) }.getOrNull()?.let { return it }
        val b = com.example.m3etvlauncher.core.IconShapes.render(shape, raw, style = cfg.style, themeColor = cfg.themeColor) ?: return null
        runCatching { f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    fun launchIntent(pkg: String): Intent? =
        pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)

    /** Emits whenever a package is added/removed/changed. */
    fun packageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { trySend(Unit) }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private fun Drawable.toImage(w: Int, h: Int): ImageBitmap {
        val iw = intrinsicWidth.takeIf { it > 0 } ?: w
        val ih = intrinsicHeight.takeIf { it > 0 } ?: h
        val scale = minOf(w.toFloat() / iw, h.toFloat() / ih, 1f).let { if (it <= 0f) 1f else it }
        return toBitmap((iw * scale).toInt().coerceAtLeast(1), (ih * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .asImageBitmap()
    }
}

