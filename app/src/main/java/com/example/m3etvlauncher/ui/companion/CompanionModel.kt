package com.example.m3etvlauncher.ui.companion

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m3etvlauncher.core.App
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.PhoneHome
import com.example.m3etvlauncher.core.UpdateModel
import com.example.m3etvlauncher.core.remote.FileHead
import com.example.m3etvlauncher.core.remote.Incoming
import com.example.m3etvlauncher.core.remote.Named
import com.example.m3etvlauncher.core.remote.PairLink
import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteClient
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.RemoteLayout
import com.example.m3etvlauncher.core.remote.RemoteLayoutStore
import com.example.m3etvlauncher.core.remote.RemoteOnce
import com.example.m3etvlauncher.core.remote.RemoteProtocol
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Reply
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.core.remote.UsageReport
import com.example.m3etvlauncher.core.remote.b64
import com.example.m3etvlauncher.core.remote.jpeg
import com.example.m3etvlauncher.core.remote.loadPicture
import com.example.m3etvlauncher.core.remote.remoteJson
import com.example.m3etvlauncher.core.remote.unb64
import com.example.m3etvlauncher.data.GuideNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

/** Why the TV can't be reached, in words, with what repairs it. */
enum class Trouble(val text: String, val fix: String) {
    NoWifi("このスマホが Wi-Fi につながっていません。テレビと同じ Wi-Fi につないでください", "Wi-Fi の設定を開く"),
    Removed("テレビ側で、このスマホの登録が消えています", "もう一度つなぐ"),
    Away("テレビが見つかりません。電源が切れているか、別の Wi-Fi にいるか、テレビの「スマホからの操作を受け付ける」がオフです", "もう一度探す"),
}
sealed interface LinkState { data object Trying : LinkState; data object On : LinkState; data class Off(val why: Trouble) : LinkState }

class CompanionModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    val client = RemoteClient(app, viewModelScope)
    /** Waits for news on a connection of its own, so buttons never wait behind it. */
    private val watcher = RemoteClient(app, viewModelScope, client.found)

    val tvs: StateFlow<List<Peer>>
    val tv: StateFlow<Peer?>
    val link = MutableStateFlow<LinkState>(LinkState.Trying)
    val info = MutableStateFlow<TvInfo?>(null)
    /** A TV with a version before 8.0 knows only the old operations. */
    val old = MutableStateFlow(false)
    val track = MutableStateFlow<NowPlaying.Track?>(null)
    val apps = MutableStateFlow<List<Named>>(emptyList())
    val icons = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val guide = MutableStateFlow<List<GuideNow>?>(null)
    val message = MutableStateFlow<String?>(null)
    val sending = MutableStateFlow<Float?>(null)
    val home = MutableStateFlow<PhoneHome.State?>(null)
    val layout: StateFlow<RemoteLayout>
    val updates = UpdateModel(app, viewModelScope) { message.value = it }

    init {
        RemoteStore.get(app); RemoteLayoutStore.get(app)
        tvs = RemoteStore.data.map { it?.tvs.orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, RemoteStore.get(app).tvs)
        fun pick(d: RemoteStore.Data) = d.tvs.firstOrNull { it.id == d.current } ?: d.tvs.firstOrNull()
        tv = RemoteStore.data.map { d -> d?.let(::pick) }.stateIn(viewModelScope, SharingStarted.Eagerly, pick(RemoteStore.get(app)))
        layout = RemoteLayoutStore.layout.map { it ?: RemoteLayout() }.stateIn(viewModelScope, SharingStarted.Eagerly, RemoteLayoutStore.get(app))
        viewModelScope.launch { client.message.collect { if (it != null) { message.value = it; client.message.value = null } } }
        viewModelScope.launch(Dispatchers.IO) { home.value = runCatching { PhoneHome.release(app) }.getOrNull() }
        viewModelScope.launch { delay(5_000); if (App.instance.prefs.current().updateCheck) updates.check() }
    }

    private var watching: Job? = null
    /** Runs while the app is on screen. */
    fun start() {
        if (watching != null) return
        client.discover()
        watching = viewModelScope.launch {
            launch { tv.map { it?.id }.distinctUntilChanged().collect { info.value = null; track.value = null; apps.value = emptyList(); guide.value = null; old.value = false; link.value = LinkState.Trying; client.reset(); watcher.reset() } }
            launch { while (true) { val t = tv.value; if (t != null && link.value == LinkState.On) track.value = client.nowPlaying(t, track.value); delay(3_000) } }
            watch()
        }
    }
    fun stop() { watching?.cancel(); watching = null; client.close(); watcher.close() }
    override fun onCleared() = stop()

    private suspend fun watch() {
        var misses = 0
        while (true) {
            val t = tv.value ?: run { delay(500); null } ?: continue
            val before = info.value?.seq
            val r = watcher.query(t, Request("state", before?.toString().orEmpty()), 40_000)
            if (tv.value?.id != t.id) continue
            val reply = r.getOrNull()
            if (reply == null) {
                misses++
                if (misses >= 2 || r.exceptionOrNull() is RemoteProtocol.UnknownPeer) { link.value = LinkState.Off(why(r.exceptionOrNull())); info.value = null }
                delay(minOf(8_000L, 1_000L * misses)); continue
            }
            misses = 0; link.value = LinkState.On
            if (!reply.ok) { old.value = true; delay(5_000); continue }
            runCatching { remoteJson.decodeFromString(TvInfo.serializer(), reply.message) }.getOrNull()?.let { info.value = it }
            if (apps.value.isEmpty()) loadApps(t)
        }
    }

    private fun why(e: Throwable?): Trouble {
        if (e is RemoteProtocol.UnknownPeer) return Trouble.Removed
        val cm = ctx.getSystemService(ConnectivityManager::class.java); val c = cm.getNetworkCapabilities(cm.activeNetwork)
        val local = c?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true || c?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true || c?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        return if (local) Trouble.Away else Trouble.NoWifi
    }

    /** Searches from the beginning. */
    fun retry() { link.value = LinkState.Trying; stop(); client.found.value = emptyList(); start() }
    fun forget(t: Peer) = RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.filter { it.id != t.id }) }
    fun choose(t: Peer) = RemoteStore.update(ctx) { it.copy(current = t.id) }
    fun pair(l: PairLink) = viewModelScope.launch {
        message.value = "つないでいます…"
        client.pair(l).onSuccess { message.value = "${it.name} とつながりました"; client.reset(); watcher.reset(); link.value = LinkState.Trying }
            .onFailure { message.value = "つなげませんでした。同じ Wi-Fi か確かめて、テレビの新しい QR コードを読み取ってください" }
    }

    // ---- sending ----
    fun launch(f: suspend () -> Unit) { viewModelScope.launch { f() } }
    fun send(r: Request) { tv.value?.let { client.send(it, r) } }
    fun key(k: RemoteKey) = send(Request("key", k.name))
    fun edit(f: (RemoteLayout) -> RemoteLayout) = RemoteLayoutStore.update(ctx, f)
    suspend fun ask(op: String, value: String = "", patience: Int = 12_000): Reply? = tv.value?.let { client.query(it, Request(op, value), patience).getOrNull() }

    // Moves come faster than the network: what piles up goes in one step.
    private var dx = 0f; private var dy = 0f; private var moving: Job? = null
    fun move(x: Float, y: Float) {
        dx += x; dy += y
        if (moving?.isActive == true) return
        moving = viewModelScope.launch { while (dx != 0f || dy != 0f) { val a = dx; val b = dy; dx = 0f; dy = 0f; val r = ask("pointer", "move $a $b"); if (r?.ok == false) { message.value = r.message; return@launch }; if (r == null) return@launch } }
    }

    private var typing: Job? = null; private var last: String? = null
    /** The newest text wins; older ones that didn't leave yet are dropped. */
    fun type(text: String) { last = text; if (typing?.isActive == true) return
        typing = viewModelScope.launch { while (true) { val t = last ?: break; last = null; val r = ask("field_set", t); if (r?.ok == false) message.value = r.message; delay(60) } } }

    fun launchApp(a: Named) { send(Request("launch", a.id)); edit { l -> l.copy(recent = (listOf(a.id) + l.recent).distinct().take(6)) } }

    private suspend fun loadApps(t: Peer) {
        val r = client.query(t, Request("apps")).getOrNull()?.takeIf { it.ok } ?: return
        apps.value = runCatching { remoteJson.decodeFromString(ListSerializer(Named.serializer()), r.message) }.getOrDefault(emptyList())
    }
    fun icon(id: String) { if (id in icons.value) return
        viewModelScope.launch { ask("icon", id)?.takeIf { it.ok }?.message?.unb64()?.let { b -> icons.value += id to b } } }

    fun loadGuide() = viewModelScope.launch { guide.value = null
        guide.value = ask("guide", patience = 45_000)?.takeIf { it.ok }?.let { runCatching { remoteJson.decodeFromString(ListSerializer(GuideNow.serializer()), it.message) }.getOrNull() }.orEmpty() }

    suspend fun usage(): UsageReport? = ask("usage")?.let { r -> if (!r.ok) { message.value = r.message; null } else runCatching { remoteJson.decodeFromString(UsageReport.serializer(), r.message) }.getOrNull() }

    /** Pictures as a slideshow, one video, files or an app, on a connection of their own. */
    fun upload(uris: List<Uri>, kind: String) = viewModelScope.launch {
        val t = tv.value ?: return@launch
        if (sending.value != null || uris.isEmpty()) return@launch
        sending.value = 0f
        try {
            if (old.value) { // The old way: one picture.
                val r = if (kind == "slide") RemoteOnce.picture(ctx, t, uris.first()).getOrNull() else null
                message.value = r?.message ?: "テレビの M3E Launcher を 8.0 以上に更新してください"; return@launch
            }
            uris.forEachIndexed { i, u ->
                val r = withContext(Dispatchers.IO) { uploadOne(t, u, kind, i, uris.size) }
                if (r?.ok != true) { message.value = r?.message?.ifBlank { null } ?: "途中で止まりました。もう一度送ってください"; return@launch }
                if (i == uris.lastIndex) message.value = r.message
            }
        } finally { sending.value = null }
    }

    private suspend fun uploadOne(t: Peer, u: Uri, kind: String, i: Int, n: Int): Reply? {
        val cr = ctx.contentResolver
        // Photos are made no larger than a TV shows; everything else goes as it is.
        val small = if (kind == "slide") loadPicture(ctx, u, 3840)?.let { jpeg(it, 88) } ?: return Reply(false, "この写真は開けませんでした") else null
        var name = "file"; var size = small?.size?.toLong() ?: -1L
        if (small == null) cr.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { name = c.getString(0) ?: name; if (!c.isNull(1)) size = c.getLong(1) } }
        else name = "photo.jpg"
        if (size <= 0) size = runCatching { cr.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull() ?: -1L
        if (size <= 0) return Reply(false, "このファイルは大きさが分からず送れません")
        return RemoteOnce.with(ctx, t) { l ->
            l.patience(50_000)
            var r = l.ask(Request("put_begin", remoteJson.encodeToString(FileHead.serializer(), FileHead(name, size, kind, cr.getType(u).orEmpty(), i, n))))
            if (r.ok) (small?.inputStream() ?: cr.openInputStream(u)!!).use { s ->
                val buf = ByteArray(Incoming.PART); var sent = 0L
                while (r.ok) {
                    var k = 0; while (k < buf.size) { val x = s.read(buf, k, buf.size - k); if (x < 0) break; k += x }
                    if (k == 0) break
                    r = l.ask(Request("put_part", buf.copyOf(k).b64())); sent += k; sending.value = (i + sent.toFloat() / size) / n
                }
            }
            if (r.ok) l.ask(Request("put_end")) else r
        }.getOrNull()
    }

    suspend fun frame(width: Int, quality: Int): ByteArray? { val r = ask("frame", "$width $quality", 45_000); if (r?.ok == false) message.value = r.message; return r?.takeIf { it.ok }?.message?.unb64() }

    /** Saves the TV's screen among this phone's photos. */
    fun screenshot() = viewModelScope.launch {
        message.value = "画面を写しています…"
        val b = frame(1920, 92) ?: run { if (message.value == "画面を写しています…") message.value = "画面を写せませんでした"; return@launch }
        message.value = withContext(Dispatchers.IO) { runCatching {
            val name = "TV_${java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())}.jpg"
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/M3E") }
                ctx.contentResolver.openOutputStream(ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!)!!.use { it.write(b) }
                "写真アプリの M3E に保存しました"
            } else { java.io.File(ctx.getExternalFilesDir("Pictures"), name).writeBytes(b); "アプリのフォルダに保存しました（$name）" }
        }.getOrDefault("保存できませんでした") }
    }

    // ---- several TVs ----
    fun everyTv(r: Request, done: String) = viewModelScope.launch {
        val out = tvs.value.map { t -> t to RemoteOnce.with(ctx, t, search = false) { it.ask(r) }.getOrNull() }
        val bad = out.filter { it.second?.ok != true }
        message.value = if (bad.isEmpty()) done else bad.joinToString("、") { it.first.name } + " には届きませんでした"
    }
    fun copySettings(from: Peer, to: Peer) = viewModelScope.launch {
        val s = RemoteOnce.with(ctx, from) { it.ask(Request("settings_get")) }.getOrNull()
        if (s?.ok != true) { message.value = s?.message ?: "${from.name} につながりません"; return@launch }
        val r = RemoteOnce.with(ctx, to) { it.ask(Request("settings_put", s.message)) }.getOrNull()
        message.value = if (r == null) "${to.name} につながりません" else r.message
    }

    /** Apps on this phone, for choosing whose notifications go to the TV. */
    suspend fun phoneApps(): List<Named> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { it.packageName != ctx.packageName }.map { Named(it.packageName, pm.getApplicationLabel(it).toString()) }.sortedBy { it.name.lowercase() }
    }
}
