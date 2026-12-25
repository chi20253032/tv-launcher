package com.example.m3etvlauncher.core.remote

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
        /** Where it listens now, 0 when off. */
        @Volatile var port = 0; private set
        val connected = MutableStateFlow<Set<String>>(emptySet())
    }

    private var socket: ServerSocket? = null
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private var listener: NsdManager.RegistrationListener? = null
    private val slots = Semaphore(6)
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

    override fun handle(r: Request): Reply = runBlocking {
        withTimeoutOrNull(8_000) {
            when (r.op) {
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
