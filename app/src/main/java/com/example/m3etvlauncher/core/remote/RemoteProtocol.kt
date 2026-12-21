package com.example.m3etvlauncher.core.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.util.Base64

/** A device this one is paired with. */
@Serializable
data class Peer(val id: String, val name: String, val secret: String, val host: String = "", val port: Int = 0)

@Serializable
data class Hello(val v: Int = RemoteCrypto.VERSION, val op: String, val id: String = "", val name: String = "", val key: String = "", val nonce: String = "", val commit: String = "")

/** What the phone may ask for. Nothing outside this list exists: there is no way to run a command. */
@Serializable
data class Request(val op: String, val value: String = "")
@Serializable
data class Reply(val ok: Boolean, val message: String = "")

/** Remote buttons and their Android key codes. */
enum class RemoteKey(val code: Int) {
    Up(19), Down(20), Left(21), Right(22), Ok(23), Back(4), Home(3), VolumeUp(24), VolumeDown(25), Mute(164),
    PlayPause(85), Rewind(89), Forward(90), Menu(82), Delete(67), Enter(66), Sleep(223), Wake(224),
}

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
private fun raw(s: String): ByteArray = Base64.getDecoder().decode(s)
internal fun String.hello() = json.decodeFromString(Hello.serializer(), this)

/** Both ends of the conversation. Blocking; call off the main thread. */
object RemoteProtocol {
    private const val WAIT_MS = 10_000
    /** People need time to compare the numbers. */
    private const val PAIR_MS = 90_000

    private fun DataOutputStream.say(h: Hello) = RemoteCrypto.write(this, json.encodeToString(Hello.serializer(), h).toByteArray())
    private fun DataInputStream.hear() = String(RemoteCrypto.read(this)).hello()

    // ---- phone side ----

    /** Pairs with the TV at [socket]. [show] gets the number to compare. Returns the new peer once the TV's owner allows it. */
    fun pairPhone(socket: Socket, myId: String, myName: String, show: (String) -> Unit): Peer {
        socket.soTimeout = WAIT_MS
        val inp = DataInputStream(socket.getInputStream()); val out = DataOutputStream(socket.getOutputStream())
        val keys = RemoteCrypto.newKeys(); val mine = keys.public.encoded; val nonce = RemoteCrypto.nonce()
        out.say(Hello(op = "pair", id = myId, name = myName, commit = b64(RemoteCrypto.sha(mine, nonce))))
        val tv = inp.hear()
        if (tv.op == "no") throw IOException("closed")
        val theirs = raw(tv.key); val theirNonce = raw(tv.nonce)
        out.say(Hello(op = "key", key = b64(mine), nonce = b64(nonce)))
        val secret = RemoteCrypto.secret(keys, theirs, RemoteCrypto.sha(mine, theirs, nonce, theirNonce))
        show(RemoteCrypto.code(mine, theirs, nonce, theirNonce))
        socket.soTimeout = PAIR_MS
        // The answer comes encrypted, so only the TV with the other half of the key can say yes.
        if (RemoteCrypto.Channel(inp, out, secret, nonce, theirNonce, phone = true).receive() != "paired") throw IOException("refused")
        return Peer(tv.id, tv.name, b64(secret), socket.inetAddress?.hostAddress.orEmpty(), socket.port)
    }

    fun open(socket: Socket, peer: Peer, myId: String): Link {
        socket.soTimeout = WAIT_MS; socket.tcpNoDelay = true
        val inp = DataInputStream(socket.getInputStream()); val out = DataOutputStream(socket.getOutputStream())
        val nonce = RemoteCrypto.nonce()
        out.say(Hello(op = "open", id = myId, nonce = b64(nonce)))
        val tv = inp.hear()
        if (tv.op == "no") throw UnknownPeer()
        val ch = RemoteCrypto.Channel(inp, out, raw(peer.secret), nonce, raw(tv.nonce), phone = true)
        ch.send("hi")
        if (ch.receive() != "hi") throw IOException("bad greeting")
        return Link(socket, ch)
    }

    class UnknownPeer : IOException("unknown peer")

    class Link(private val socket: Socket, private val ch: RemoteCrypto.Channel) {
        @Synchronized fun ask(r: Request): Reply { ch.send(json.encodeToString(Request.serializer(), r)); return json.decodeFromString(Reply.serializer(), ch.receive()) }
        fun close() { runCatching { socket.close() } }
    }

    // ---- TV side ----

    interface Host {
        val id: String
        val name: String
        fun peer(id: String): Peer?
        /** Asks the person at the TV; blocks until they answer. False at once when the TV isn't pairing now. */
        fun allow(name: String, code: String): Boolean
        val pairing: Boolean
        fun paired(p: Peer)
        fun handle(r: Request): Reply
        fun connected(p: Peer, on: Boolean) {}
    }

    /** Serves one connection until it ends. */
    fun serve(socket: Socket, host: Host) { socket.use {
        socket.soTimeout = WAIT_MS; socket.tcpNoDelay = true
        val inp = DataInputStream(socket.getInputStream()); val out = DataOutputStream(socket.getOutputStream())
        val hi = inp.hear()
        when {
            hi.v != RemoteCrypto.VERSION -> out.say(Hello(op = "no"))
            hi.op == "pair" -> servePairing(inp, out, hi, host)
            hi.op == "open" -> {
                val p = host.peer(hi.id) ?: return out.say(Hello(op = "no"))
                val nonce = RemoteCrypto.nonce()
                out.say(Hello(op = "open", nonce = b64(nonce)))
                val ch = RemoteCrypto.Channel(inp, out, raw(p.secret), raw(hi.nonce), nonce, phone = false)
                if (ch.receive() != "hi") return
                ch.send("hi")
                socket.soTimeout = 5 * 60_000   // an idle phone connects again when it is used
                host.connected(p, true)
                try {
                    // A phone removed while connected loses control at once.
                    while (true) { val m = ch.receive(); if (host.peer(p.id)?.secret != p.secret) return; ch.send(json.encodeToString(Reply.serializer(), host.handle(json.decodeFromString(Request.serializer(), m)))) }
                } finally { host.connected(p, false) }
            }
            else -> out.say(Hello(op = "no"))
        }
    } }

    private fun servePairing(inp: DataInputStream, out: DataOutputStream, hi: Hello, host: Host) {
        if (!host.pairing) return out.say(Hello(op = "no"))
        val keys = RemoteCrypto.newKeys(); val mine = keys.public.encoded; val nonce = RemoteCrypto.nonce()
        out.say(Hello(op = "key", id = host.id, name = host.name, key = b64(mine), nonce = b64(nonce)))
        val phone = inp.hear()
        val theirs = raw(phone.key); val theirNonce = raw(phone.nonce)
        if (!RemoteCrypto.sha(theirs, theirNonce).contentEquals(raw(hi.commit))) throw IOException("key changed")
        val secret = RemoteCrypto.secret(keys, theirs, RemoteCrypto.sha(theirs, mine, theirNonce, nonce))
        val name = hi.name.filter { !it.isISOControl() }.take(40).ifBlank { "スマホ" }
        val yes = host.allow(name, RemoteCrypto.code(theirs, mine, theirNonce, nonce))
        if (yes) host.paired(Peer(hi.id.take(64), name, b64(secret)))
        RemoteCrypto.Channel(inp, out, secret, theirNonce, nonce, phone = false).send(if (yes) "paired" else "no")
    }
}
