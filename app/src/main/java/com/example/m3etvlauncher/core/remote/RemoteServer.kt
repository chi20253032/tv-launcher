package com.example.m3etvlauncher.core.remote

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.core.Actions
import com.example.m3etvlauncher.core.Backup
import com.example.m3etvlauncher.core.Usage
import com.example.m3etvlauncher.core.VoiceRunner
import com.example.m3etvlauncher.data.Guide
import com.example.m3etvlauncher.data.GuideNow
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.service.SleepTimerReceiver
import kotlinx.serialization.builtins.ListSerializer
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.PersistableBundle
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.ThemeShare
import com.example.m3etvlauncher.service.LauncherIme
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.ServerSocket
import java.util.concurrent.Semaphore
import kotlin.concurrent.thread

/** The TV end of the phone remote. Listens only while the user has turned it on. */
class RemoteServer(private val ctx: Context) : RemoteProtocol.Host {
    /** A phone waiting for an answer at the TV. */
    class Asking(val name: String, val code: String, val answer: CompletableDeferred<Boolean>)

    companion object {
        const val TYPE = "_m3eremote._tcp"
        /** True while the pairing screen is open; phones can't ask at any other time. */
        val pairingOpen = MutableStateFlow(false)
        val asking = MutableStateFlow<Asking?>(null)
        /** The one-time token in the QR code on the pairing screen; null when it isn't shown. */
        val qr = MutableStateFlow<ByteArray?>(null)
        fun newQr() { qr.value = RemoteCrypto.nonce().copyOf(16) }
        /** An address phones on this network can reach. */
        fun address(ctx: Context): String? = runCatching {
            val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
            cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }?.firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()
        /** Where it listens now, 0 when off. */
        @Volatile var port = 0; private set
        val connected = MutableStateFlow<Set<String>>(emptySet())
        private val SLOW = setOf("state", "put_end", "frame", "guide", "voice")
        private const val NEED_SHIZUKU = "テレビ側で Shizuku を起動してください"
        private const val NOT_PARENT = "テレビの「スマホリモコン」で、このスマホを保護者にしてください"
        private const val ICON = 112
        private val FROM_PHONE = setOf(KeyAction.Home, KeyAction.Search, KeyAction.Notifications, KeyAction.QuickSettings, KeyAction.AllApps, KeyAction.Inputs, KeyAction.Guide, KeyAction.Settings,
            KeyAction.Screensaver, KeyAction.Sleep, KeyAction.SidePanel, KeyAction.Macro, KeyAction.Mute, KeyAction.PlayPause, KeyAction.Pip)
    }

    private var socket: ServerSocket? = null
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private var listener: NsdManager.RegistrationListener? = null
    private val slots = Semaphore(10)
    private val asks = Semaphore(1)

    fun start() {
        if (socket != null) return
        val last = RemoteStore.get(ctx).port
        val s = runCatching { ServerSocket(last) }.getOrElse { ServerSocket(0) }; socket = s
        if (s.localPort != last) RemoteStore.update(ctx) { it.copy(port = s.localPort) }
        Companion.port = s.localPort
        thread(name = "remote", isDaemon = true) {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                // Only the local network, and a few connections at a time.
                val a = c.inetAddress
                if (!(a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress || a.address.let { it.size == 16 && (it[0].toInt() and 0xFE) == 0xFC }) || !slots.tryAcquire()) { runCatching { c.close() }; continue }
                thread(isDaemon = true) { try { runCatching { RemoteProtocol.serve(c, this) } } finally { slots.release() } }
            }
        }
        val info = NsdServiceInfo().apply { serviceName = name.take(40); serviceType = TYPE; this.port = s.localPort; setAttribute("id", this@RemoteServer.id) }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) = Unit
            override fun onServiceUnregistered(i: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) = Unit
        }
        runCatching { nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l); listener = l }
    }

    fun stop() {
        listener?.let { runCatching { nsd?.unregisterService(it) } }; listener = null
        runCatching { socket?.close() }; socket = null; Companion.port = 0
        connected.value = emptySet()
    }

    override val id get() = RemoteStore.get(ctx).id
    override val name get() = RemoteStore.deviceName(ctx)
    override fun peer(id: String) = RemoteStore.get(ctx).takeIf { it.enabled }?.phones?.firstOrNull { it.id == id }
    override val pairing get() = pairingOpen.value && asking.value == null
    override fun allow(name: String, code: String): Boolean {
        if (!pairingOpen.value || !asks.tryAcquire()) return false
        val a = Asking(name, code, CompletableDeferred())
        try { asking.value = a; return runBlocking { withTimeoutOrNull(80_000) { a.answer.await() } } == true }
        finally { asking.value = null; asks.release() }
    }
    override fun paired(p: Peer) = RemoteStore.update(ctx) { d -> d.copy(phones = d.phones.filter { it.id != p.id } + p) }
    override fun connected(p: Peer, on: Boolean) { connected.value = if (on) connected.value + p.id else connected.value - p.id }

    override fun qrToken() = qr.value.takeIf { pairingOpen.value }
    override fun qrUsed() { newQr() }

    override fun handle(p: Peer, r: Request): Reply = runBlocking {
        withTimeoutOrNull(if (r.op in SLOW) 45_000 else 8_000) {
            when (r.op) {
                // The state now, or as soon as something changes: a phone asks again after each answer.
                "state" -> { r.value.toLongOrNull()?.let { TvNow.wait(it, 25_000) }; Reply(true, remoteJson.encodeToString(TvInfo.serializer(), TvNow.info(ctx, p.parent))) }
                "field_set" -> if (withContext(Dispatchers.Main) { LauncherIme.current?.setFromRemote(r.value.take(5_000)) } == true) Reply(true) else Reply(false, "テレビの入力欄が閉じています")
                "field_done" -> if (withContext(Dispatchers.Main) { LauncherIme.current?.doneFromRemote() } == true) Reply(true) else key(RemoteKey.Enter.code)
                "apps" -> Reply(true, remoteJson.encodeToString(ListSerializer(Named.serializer()), apps()))
                "icon" -> if (apps().none { it.id == r.value }) Reply(false) else Reply(true, runCatching { png(ctx.packageManager.getApplicationIcon(r.value)).b64() }.getOrDefault(""))
                "launch" -> (if (apps().none { it.id == r.value }) "アプリが見つかりません" else Actions.app(ctx, App.instance.prefs.current(), r.value)).let { Reply(it == null, it.orEmpty()) }
                "pointer" -> pointer(r.value)
                "pad" -> { val (k, d) = r.value.split(' ').let { it[0] to (it.getOrNull(1) == "1") }
                    PadKey.entries.firstOrNull { it.name == k }?.let { if (ShizukuManager.injectPad(it.code, d)) Reply(true) else Reply(false, NEED_SHIZUKU) } ?: Reply(false, "未対応のボタンです") }
                "action" -> {
                    val a = KeyAction.entries.firstOrNull { it.name == r.value.substringBefore(' ') }?.takeIf { it in FROM_PHONE }
                    if (a == null) Reply(false, "未対応の操作です") else Actions.run(ctx, KeyBinding(a, r.value.substringAfter(' ', ""))).let { Reply(it == null, it.orEmpty()) }
                }
                "voice" -> Reply(true, VoiceRunner.run(ctx, r.value.take(300), apps().map { it.id to it.name }) { q ->
                    Actions.open(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "search").putExtra(MainActivity.EXTRA_QUERY, q)) })
                "put_begin" -> if (kids()) Reply(false, "テレビがキッズプロフィールのため受け取れません") else inbox(p).begin(remoteJson.decodeFromString(FileHead.serializer(), r.value))
                "put_part" -> if (r.value.unb64()?.let(inbox(p)::part) == true) Reply(true) else Reply(false, "途中で止まりました。もう一度送ってください")
                "put_end" -> inbox(p).end()?.let { (h, f) -> inbox(p).use(h, f) } ?: Reply(false, "途中で止まりました。もう一度送ってください")
                // [width] [quality]
                "frame" -> r.value.split(' ').mapNotNull { it.toIntOrNull() }.let { v ->
                    if (!ShizukuManager.ready) Reply(false, NEED_SHIZUKU)
                    else ShizukuManager.capture((v.getOrNull(0) ?: 960).coerceIn(320, 1920), (v.getOrNull(1) ?: 60).coerceIn(20, 95))?.let { Reply(true, it.b64()) } ?: Reply(false, "画面を写せませんでした") }
                "guide" -> Reply(true, remoteJson.encodeToString(ListSerializer(GuideNow.serializer()), Guide.now()))
                "tune" -> r.value.toLongOrNull()?.let { id ->
                    if (kids()) Reply(false, "テレビがキッズプロフィールのため開けません")
                    else if (Actions.open(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "tune").putExtra(MainActivity.EXTRA_QUERY, id.toString()))) Reply(true, "テレビで開きました") else Reply(false, Actions.CANT)
                } ?: Reply(false, "チャンネルが見つかりません")
                "message" -> { OnScreen.big.value = OnScreen.Note(p.name, "", r.value.take(300))
                    // Where our own overlay can't be drawn, the ordinary message has to do.
                    if (!OnScreen.canDraw) { OnScreen.big.value = null; OnScreen.show(ctx, OnScreen.Note(p.name, "", r.value.take(300))) }
                    Reply(true, "テレビに出しました") }
                "sleep" -> { val m = (r.value.toIntOrNull() ?: 0).coerceIn(0, 600); SleepTimerReceiver.set(ctx, m); Reply(true, if (m == 0) "スリープタイマーを止めました" else "$m 分後に画面を消します") }
                "volume" -> { val am = ctx.getSystemService(android.media.AudioManager::class.java); val s = android.media.AudioManager.STREAM_MUSIC
                    r.value.toIntOrNull()?.let { runCatching { am.setStreamVolume(s, it.coerceIn(0, am.getStreamMaxVolume(s)), 0) } }; Reply(true) }
                "usage" -> if (!p.parent) Reply(false, NOT_PARENT) else {
                    val names = apps(all = true).associate { it.id to it.name }
                    Reply(true, remoteJson.encodeToString(UsageReport.serializer(), UsageReport(
                        Usage.todayMinutes(ctx).filterKeys { it != ctx.packageName }.entries.sortedByDescending { it.value }.take(30).map { UsageLine(names[it.key] ?: it.key, it.value) },
                        Usage.weekMinutes(ctx).map { UsageLine(it.first, it.second) })))
                }
                "grant" -> if (!p.parent) Reply(false, NOT_PARENT) else {
                    val m = r.value.toIntOrNull() ?: 0; val prefs = App.instance.prefs
                    if (m !in 0..180) Reply(false, "未対応の操作です")
                    else if (m == 0) { TvNow.answered(); OnScreen.show(ctx, OnScreen.Note(p.name, "", "今日はここまでにしよう")); Reply(true, "断りました") }
                    else if (!prefs.current().profile.kids) Reply(false, "テレビはキッズプロフィールではありません")
                    else { prefs.update { d -> d.copy(profiles = d.profiles.map { if (it.id == d.profile.id) it.withBonus(m) else it }) }; TvNow.answered()
                        OnScreen.show(ctx, OnScreen.Note(p.name, "", "あと $m 分使えます")); Reply(true, "$m 分のばしました") }
                }
                "settings_get" -> if (kids()) Reply(false, "テレビがキッズプロフィールです") else Reply(true, Backup.compact(App.instance.prefs.current()))
                "settings_put" -> if (kids()) Reply(false, "テレビがキッズプロフィールです") else Backup.fromCompact(r.value)?.let { e -> App.instance.prefs.update { Backup.merge(it, e) }; Reply(true, "設定をそろえました") } ?: Reply(false, "設定を読み込めませんでした")
                "key" -> RemoteKey.entries.firstOrNull { it.name == r.value }?.let { key(it.code) } ?: Reply(false, "未対応のボタンです")
                "text" -> text(r.value.take(2_000))
                "theme" -> {
                    val next = ThemeShare.apply(App.instance.prefs.current(), r.value)
                    if (next == null) Reply(false, "テーマを読み込めませんでした") else { App.instance.prefs.update { ThemeShare.apply(it, r.value) ?: it }; Reply(true, "テーマを送りました") }
                }
                "now" -> Reply(true, NowPlaying.track.value?.let { t ->
                    remoteJson.encodeToString(RemoteTrack.serializer(), RemoteTrack(t.title.take(200), t.artist.take(200), t.playing, t.positionNow(), t.duration, t.speed, t.canPrev, t.canNext, t.canSeek)) }.orEmpty())
                "art" -> Reply(true, NowPlaying.track.value?.art?.let { runCatching { jpeg(scaled(it, 256), 75).takeIf { j -> j.size < 40_000 }?.b64() }.getOrNull() }.orEmpty())
                "media" -> NowPlaying.Command.entries.firstOrNull { it.name == r.value }?.let { c ->
                    if (withContext(Dispatchers.Main) { NowPlaying.send(c) }) Reply(true) else Reply(false, "再生中のものがありません") } ?: Reply(false, "未対応の操作です")
                "open" -> when {
                    App.instance.prefs.current().profile.kids -> Reply(false, "テレビがキッズプロフィールのため開けません")
                    else -> webLink(r.value)?.let { if (OnScreen.openLink(ctx, it)) Reply(true, "テレビで開きました") else Reply(false, "テレビで開けませんでした。テレビ側で Shizuku を起動してください") } ?: Reply(false, "Web のリンクではありません")
                }
                "picture_begin" -> { if (App.instance.prefs.current().profile.kids) Reply(false, "テレビがキッズプロフィールのため表示できません") else { picture.begin(); Reply(true) } }
                "picture_part" -> if (r.value.unb64()?.let(picture::add) == true) Reply(true) else Reply(false, "写真が大きすぎます")
                "picture_end" -> {
                    val b = picture.end()?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
                    if (b == null) Reply(false, "写真を読み込めませんでした") else {
                        OnScreen.picture.value = b
                        if (OnScreen.bringForward(ctx)) Reply(true, "テレビに表示しました") else { OnScreen.picture.value = null; Reply(false, "テレビ側でホームを開くか、Shizuku を起動してください") }
                    }
                }
                "note" -> if (!RemoteStore.get(ctx).showNotes) Reply(false, "テレビ側で通知の表示がオフです") else {
                    val n = remoteJson.decodeFromString(RemoteNote.serializer(), r.value)
                    OnScreen.show(ctx, OnScreen.Note(n.app.take(60), n.title.take(120), n.text.take(300))); Reply(true)
                }
                else -> Reply(false, "未対応の操作です")
            }
        } ?: Reply(false, "テレビが応答しませんでした")
    }

    private val picture = PictureParts()
    private val inboxes = java.util.concurrent.ConcurrentHashMap<String, Incoming>()
    private fun inbox(p: Peer) = inboxes.getOrPut(p.id) { Incoming(ctx) }
    private suspend fun kids() = App.instance.prefs.current().profile.kids

    /** Apps a phone may list and start: what the current profile shows. */
    private suspend fun apps(all: Boolean = false): List<Named> = withContext(Dispatchers.IO) {
        val pr = App.instance.prefs.current().profile; val pm = ctx.packageManager
        listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER).flatMap { c -> pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(c), 0) }
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { all || (it.packageName != ctx.packageName && it.packageName !in pr.hidden && (!pr.kids || it.packageName in pr.allowed)) }
            .map { Named(it.packageName, pm.getApplicationLabel(it).toString()) }
            .sortedWith(compareBy({ n -> pr.favorites.indexOf(n.id).let { if (it < 0) Int.MAX_VALUE else it } }, { it.name.lowercase() }))
    }

    private fun png(d: android.graphics.drawable.Drawable): ByteArray {
        val b = android.graphics.Bitmap.createBitmap(ICON, ICON, android.graphics.Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, ICON, ICON); d.draw(android.graphics.Canvas(b))
        return java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** "move dx dy" (shares of the width), "click", "scroll dy", "tap x y" and "swipe x1 y1 x2 y2" (shares of the screen). */
    private suspend fun pointer(v: String): Reply {
        val w = v.split(' '); val n = w.drop(1).mapNotNull { it.toFloatOrNull()?.takeIf { f -> f.isFinite() } }
        if (!ShizukuManager.ready) return Reply(false, NEED_SHIZUKU)
        val (sw, sh) = Pointer.size(ctx)
        val ok = when {
            w[0] == "move" && n.size == 2 -> { Pointer.move(ctx, n[0].coerceIn(-1f, 1f), n[1].coerceIn(-1f, 1f)); true }
            w[0] == "click" -> Pointer.click()
            w[0] == "scroll" && n.size == 1 -> Pointer.scroll(ctx, n[0].coerceIn(-0.8f, 0.8f))
            w[0] == "tap" && n.size == 2 -> Pointer.tap(n[0].coerceIn(0f, 0.999f) * sw, n[1].coerceIn(0f, 0.999f) * sh)
            w[0] == "swipe" && n.size == 4 -> n.map { it.coerceIn(0f, 0.999f) }.let { Pointer.swipe(it[0] * sw, it[1] * sh, it[2] * sw, it[3] * sh, 220) }
            else -> return Reply(false, "未対応の操作です")
        }
        return if (ok) Reply(true) else Reply(false, "テレビが操作を受け付けませんでした")
    }

    private suspend fun key(code: Int): Reply {
        if (!ShizukuManager.ready) return Reply(false, "テレビ側で Shizuku を起動してください")
        if (ShizukuManager.injectKey(code)) return Reply(true)
        // Slower, but works where the direct way is closed.
        return if (ShizukuManager.tryExec("input keyevent $code")?.ok == true) Reply(true) else Reply(false, "テレビがボタンを受け付けませんでした")
    }

    private suspend fun text(t: String): Reply {
        if (t.isEmpty()) return Reply(true)
        if (withContext(Dispatchers.Main) { LauncherIme.current?.typeFromRemote(t) } == true) return Reply(true, "入力しました")
        if (!ShizukuManager.ready) return Reply(false, "テレビ側で入力欄を開き、M3E キーボードか Shizuku を使ってください")
        // Never through a shell command: those are written to the diagnostics log.
        if (ShizukuManager.injectText(t)) return Reply(true, "入力しました")
        val cb = ctx.getSystemService(ClipboardManager::class.java)
        cb.setPrimaryClip(ClipData.newPlainText("リモコン", t).apply { description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) } })
        val r = key(279)   // paste
        App.instance.scope.launch { delay(1_500); runCatching { if (android.os.Build.VERSION.SDK_INT >= 28) cb.clearPrimaryClip() else cb.setPrimaryClip(ClipData.newPlainText("", "")) } }
        return if (r.ok) Reply(true, "入力しました") else r
    }
}
