package com.example.m3etvlauncher.core.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** The phone end of the remote: finds TVs, pairs, and sends buttons and text. */
class RemoteClient(private val ctx: Context, private val scope: CoroutineScope, val found: MutableStateFlow<List<Found>> = MutableStateFlow(emptyList())) {
    data class Found(val id: String, val name: String, val host: String, val port: Int)

    /** The number to compare while pairing. */
    val code = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    private var link: RemoteProtocol.Link? = null
    private var linked: String? = null
    private val lock = Mutex()
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private var discovery: NsdManager.DiscoveryListener? = null
    private val waiting = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun discover() {
        if (discovery != null) return
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) = Unit
            override fun onDiscoveryStopped(t: String) = Unit
            override fun onStartDiscoveryFailed(t: String, e: Int) { discovery = null; message.value = "テレビを探せませんでした（$e）" }
            override fun onStopDiscoveryFailed(t: String, e: Int) = Unit
            override fun onServiceFound(i: NsdServiceInfo) { synchronized(waiting) { waiting += i }; resolveNext() }
            override fun onServiceLost(i: NsdServiceInfo) { found.value = found.value.filter { it.name != i.serviceName } }
        }
        discovery = l
        runCatching { nsd?.discoverServices(RemoteServer.TYPE, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { discovery = null }
    }

    /** Older Android resolves one service at a time. */
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val next = synchronized(waiting) { if (resolving) return; waiting.removeFirstOrNull()?.also { resolving = true } } ?: return
        fun done() { synchronized(waiting) { resolving = false }; resolveNext() }
        runCatching {
            nsd?.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, e: Int) = done()
                override fun onServiceResolved(i: NsdServiceInfo) {
                    val id = i.attributes["id"]?.let { String(it) }; val host = i.host?.hostAddress
                    if (id != null && host != null) found.value = found.value.filter { it.id != id } + Found(id, i.serviceName, host, i.port)
                    done()
                }
            })
        }.onFailure { done() }
    }

    fun close() {
        discovery?.let { runCatching { nsd?.stopServiceDiscovery(it) } }; discovery = null
        val l = link; link = null
        if (l != null) kotlin.concurrent.thread { l.close() }   // never on the main thread
    }

    private fun connect(host: String, port: Int) = Socket().apply { connect(InetSocketAddress(host, port), 5_000) }

    fun pair(tv: Found, onDone: (Peer) -> Unit) = scope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching { connect(tv.host, tv.port).use { s -> RemoteProtocol.pairPhone(s, RemoteStore.get(ctx).id, RemoteStore.deviceName(ctx)) { code.value = it } } }
        }
        code.value = null
        r.onSuccess { p ->
            // The address book entry keeps the id the TV announces under.
            RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.filter { it.id != p.id } + p) }
            message.value = "${p.name} とつながりました"; onDone(p)
        }.onFailure { message.value = "つなげませんでした。テレビで「スマホリモコン」の画面を開いたまま、もう一度試してください" }
    }

    /** Pairs with what the TV's QR code says. */
    suspend fun pair(l: PairLink): Result<Peer> = withContext(Dispatchers.IO) {
        runCatching { connect(l.host, l.port).use { s -> RemoteProtocol.pairByQr(s, RemoteStore.get(ctx).id, RemoteStore.deviceName(ctx), l.token) } }
            .onSuccess { p -> RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.filter { it.id != p.id } + p, current = p.id) } }
    }

    /** One question with its answer. [patience]: how long the TV may take. */
    suspend fun query(tv: Peer, r: Request, patience: Int = 10_000): Result<Reply> = lock.withLock { withContext(Dispatchers.IO) { ask(tv, r, patience) } }

    /** Drops the connection, for example after the network changed. */
    fun reset() { val l = link; link = null; if (l != null) kotlin.concurrent.thread { l.close() } }

    fun send(tv: Peer, r: Request) = scope.launch {
        val reply = lock.withLock { withContext(Dispatchers.IO) { ask(tv, r) } }
        reply.onSuccess { if (!it.ok || it.message.isNotBlank()) message.value = it.message else if (message.value != null) message.value = null }
            .onFailure { message.value = if (it is RemoteProtocol.UnknownPeer) "テレビ側で登録が消えています。もう一度つなぎ直してください" else "テレビにつながりません。同じ Wi-Fi か、テレビのリモコン設定を確認してください" }
    }

    /** What the TV is playing, or null. Quiet: a TV that is off shows no error. */
    suspend fun nowPlaying(tv: Peer, before: com.example.m3etvlauncher.core.NowPlaying.Track?): com.example.m3etvlauncher.core.NowPlaying.Track? = lock.withLock { withContext(Dispatchers.IO) {
        val m = ask(tv, Request("now")).getOrNull()?.takeIf { it.ok }?.message?.takeIf { it.isNotBlank() } ?: return@withContext null
        val t = runCatching { remoteJson.decodeFromString(RemoteTrack.serializer(), m) }.getOrNull() ?: return@withContext null
        val art = if (before != null && before.title == t.title && before.artist == t.artist && before.art != null) before.art
            else ask(tv, Request("art")).getOrNull()?.message?.takeIf { it.isNotBlank() }?.unb64()?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
        t.toTrack(art)
    } }

    private fun ask(tv: Peer, r: Request, patience: Int = 10_000): Result<Reply> {
        if (linked != tv.id) { link?.close(); link = null }
        // An idle connection may have ended: connect afresh once. Only a connection that was already open is retried.
        link?.let { l -> runCatching { l.patience(patience); return Result.success(l.ask(r)) }; l.close(); link = null }
        return runCatching {
            val at = found.value.firstOrNull { it.id == tv.id }
            val l = RemoteProtocol.open(connect(at?.host ?: tv.host, at?.port ?: tv.port), tv, RemoteStore.get(ctx).id)
            link = l; linked = tv.id
            if (at != null && (at.host != tv.host || at.port != tv.port)) RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.map { if (it.id == tv.id) it.copy(host = at.host, port = at.port) else it }) }
            l.patience(patience); l.ask(r)
        }
    }
}

/** The address in a TV's QR code: m3etv://pair?h=192.168.1.5&p=4000&c=<token>&n=<name>. */
class PairLink(val host: String, val port: Int, val token: ByteArray, val name: String) {
    companion object {
        fun make(host: String, port: Int, token: ByteArray, name: String) = "m3etv://pair?h=$host&p=$port&c=${java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(token)}&n=${java.net.URLEncoder.encode(name.take(40), "UTF-8")}"
        /** Null unless it is one of ours and points inside the house. */
        fun parse(text: String): PairLink? = runCatching {
            require(text.startsWith("m3etv://pair?"))
            val q = text.substringAfter('?').split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
            val host = q.getValue("h"); require(Regex("(\\d{1,3}\\.){3}\\d{1,3}").matches(host) && java.net.InetAddress.getByName(host).let { it.isSiteLocalAddress || it.isLinkLocalAddress })
            val port = q.getValue("p").toInt(); require(port in 1..65535)
            val token = java.util.Base64.getUrlDecoder().decode(q.getValue("c")); require(token.size == 16)
            PairLink(host, port, token, q["n"].orEmpty().filter { !it.isISOControl() }.take(40))
        }.getOrNull()
    }
}
