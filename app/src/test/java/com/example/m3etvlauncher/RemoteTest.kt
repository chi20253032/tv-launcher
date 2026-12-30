package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.remote.Peer
import com.example.m3etvlauncher.core.remote.RemoteProtocol
import com.example.m3etvlauncher.core.remote.Reply
import com.example.m3etvlauncher.core.remote.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class RemoteTest {
    private class Tv(override var pairing: Boolean = true, val answer: Boolean = true) : RemoteProtocol.Host {
        override val id = "tv1"; override val name = "リビング"
        val peers = CopyOnWriteArrayList<Peer>(); val got = CopyOnWriteArrayList<Request>()
        @Volatile var code = ""
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        init { thread(isDaemon = true) { while (true) { val s = runCatching { server.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { RemoteProtocol.serve(s, this) } } } } }
        override fun peer(id: String) = peers.firstOrNull { it.id == id }
        override fun allow(name: String, code: String): Boolean { this.code = code; return answer }
        override fun paired(p: Peer) { peers.removeIf { it.id == p.id }; peers += p }
        override fun handle(p: Peer, r: Request): Reply { got += r; return Reply(true, r.value) }
        @Volatile var token: ByteArray? = null; @Volatile var used = 0
        override fun qrToken() = token
        override fun qrUsed() { used++; token = null }
        fun socket() = Socket(server.inetAddress, server.localPort)
    }

    @Test fun pairThenControl() {
        val tv = Tv(); var shown = ""
        val peer = RemoteProtocol.pairPhone(tv.socket(), "phone1", "Pixel") { shown = it }
        assertEquals(6, shown.length); assertEquals(tv.code, shown)
        val link = RemoteProtocol.open(tv.socket(), peer, "phone1")
        repeat(50) { assertEquals("日本語$it", link.ask(Request("text", "日本語$it")).message) }
        assertEquals(50, tv.got.size)
        // Removing the phone on the TV cuts it off, also while connected.
        tv.peers.clear()
        assertThrows(Exception::class.java) { link.ask(Request("key", "Up")) }
        assertThrows(RemoteProtocol.UnknownPeer::class.java) { RemoteProtocol.open(tv.socket(), peer, "phone1") }
        assertEquals(50, tv.got.size)
    }

    @Test fun nothingWorksWithoutPermission() {
        assertThrows(Exception::class.java) { RemoteProtocol.pairPhone(Tv(pairing = false).socket(), "p", "x") {} }
        val no = Tv(answer = false)
        assertThrows(Exception::class.java) { RemoteProtocol.pairPhone(no.socket(), "p", "x") {} }
        assertTrue(no.peers.isEmpty())
        // The right id with the wrong key gets nowhere.
        val tv = Tv(); val real = RemoteProtocol.pairPhone(tv.socket(), "phone1", "Pixel") {}
        val fake = real.copy(secret = java.util.Base64.getEncoder().encodeToString(ByteArray(32)))
        assertThrows(Exception::class.java) { RemoteProtocol.open(tv.socket(), fake, "phone1").ask(Request("key", "Home")) }
        assertTrue(tv.got.isEmpty())
    }

    /** Someone between the two devices ends up with different numbers on the two screens. */
    @Test fun aMiddlemanChangesTheNumber() {
        val tv = Tv(); val middle = Tv()
        var shown = ""
        RemoteProtocol.pairPhone(middle.socket(), "phone1", "Pixel") { shown = it }
        RemoteProtocol.pairPhone(tv.socket(), "phone1", "Pixel") {}
        assertTrue(shown != tv.code)
    }

    /** The QR code works once, only with its own token, and leaves nothing behind when it is wrong. */
    @Test fun qrPairsOnceAndOnlyWithItsToken() {
        val tv = Tv(); val t = ByteArray(16) { it.toByte() }; tv.token = t
        assertThrows(Exception::class.java) { RemoteProtocol.pairByQr(tv.socket(), "p1", "Pixel", ByteArray(16)) }
        assertTrue(tv.peers.isEmpty())
        tv.token = t
        val peer = RemoteProtocol.pairByQr(tv.socket(), "p1", "Pixel", t)
        assertEquals("ok", RemoteProtocol.open(tv.socket(), peer, "p1").ask(Request("text", "ok")).message)
        assertTrue(tv.used >= 1 && tv.token == null)
        assertThrows(Exception::class.java) { RemoteProtocol.pairByQr(tv.socket(), "p2", "Other", t) }
        assertEquals(listOf("p1"), tv.peers.map { it.id })
    }
}
