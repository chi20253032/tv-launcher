package com.example.m3etvlauncher.core.remote

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket

/** Sends something to a paired TV without the remote being open: a shared link, a picture or a notification. */
object RemoteOnce {
    private const val PART = 30_000

    /** Tries where the TV was last, then looks for it on the network. */
    suspend fun <T> with(ctx: Context, tv: Peer, search: Boolean = true, block: (RemoteProtocol.Link) -> T): Result<T> = withContext(Dispatchers.IO) {
        fun at(host: String, port: Int) = runCatching {
            check(host.isNotBlank() && port > 0)
            val s = Socket(); s.connect(InetSocketAddress(host, port), 3_000)
            val link = try { RemoteProtocol.open(s, tv, RemoteStore.get(ctx).id) } catch (e: Throwable) { runCatching { s.close() }; throw e }
            try { block(link) } finally { link.close() }
        }
        val first = at(tv.host, tv.port)
        if (first.isSuccess || !search || first.exceptionOrNull() is RemoteProtocol.UnknownPeer) return@withContext first
        val client = RemoteClient(ctx.applicationContext, CoroutineScope(Dispatchers.IO))
        try {
            client.discover()
            val f = withTimeoutOrNull(6_000) { client.found.first { l -> l.any { it.id == tv.id } } }?.firstOrNull { it.id == tv.id } ?: return@withContext first
            at(f.host, f.port).also { r -> if (r.isSuccess) RemoteStore.update(ctx) { d -> d.copy(tvs = d.tvs.map { if (it.id == tv.id) it.copy(host = f.host, port = f.port) else it }) } }
        } finally { client.close() }
    }

    suspend fun link(ctx: Context, tv: Peer, url: String) = with(ctx, tv) { it.ask(Request("open", url)) }

    suspend fun picture(ctx: Context, tv: Peer, uri: Uri): Result<Reply> {
        val data = withContext(Dispatchers.Default) { loadPicture(ctx, uri)?.let { jpeg(it, 85) } } ?: return Result.failure(IllegalArgumentException("not a picture"))
        return with(ctx, tv) { l ->
            var r = l.ask(Request("picture_begin"))
            var i = 0
            while (r.ok && i < data.size) { r = l.ask(Request("picture_part", data.copyOfRange(i, minOf(i + PART, data.size)).b64())); i += PART }
            if (r.ok) l.ask(Request("picture_end")) else r
        }
    }

    suspend fun note(ctx: Context, tv: Peer, n: RemoteNote) = with(ctx, tv, search = false) { it.ask(Request("note", remoteJson.encodeToString(RemoteNote.serializer(), n))) }
}
