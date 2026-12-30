package com.example.m3etvlauncher.core.remote

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The phone remote's connection, over plain sockets on the local network.
 *
 * Pairing: both sides make a fresh P-256 key. The phone first sends only a hash of its key (a commitment), then the
 * TV sends its key, then the phone shows its own. Both derive a 6-digit number from the two keys and the people
 * compare it. Someone in between would need the numbers to match by luck: the commitment stops them from trying keys
 * until they do. The shared secret becomes a long-term key kept on both devices.
 *
 * Afterwards each connection derives fresh AES-GCM keys, one per direction, from that key and two random values.
 */
object RemoteCrypto {
    const val VERSION = 1
    private const val MAX_FRAME = 64 * 1024
    /** Between paired devices: pieces of files and pictures of the screen. */
    private const val MAX_PAIRED = 1536 * 1024
    private val random = SecureRandom()

    fun nonce(n: Int = 32) = ByteArray(n).also(random::nextBytes)
    fun newKeys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()
    fun sha(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { parts.forEach { update(ByteBuffer.allocate(4).putInt(it.size).array()); update(it) }; digest() }
    fun mac(key: ByteArray, vararg parts: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(sha(*parts)) }

    /** The number shown on both screens. */
    fun code(phoneKey: ByteArray, tvKey: ByteArray, phoneNonce: ByteArray, tvNonce: ByteArray): String =
        "%06d".format(java.util.Locale.ROOT, (ByteBuffer.wrap(sha("code".toByteArray(), phoneKey, tvKey, phoneNonce, tvNonce)).long and Long.MAX_VALUE) % 1_000_000)

    /** The long-term key both sides keep. */
    fun secret(mine: KeyPair, theirs: ByteArray, transcript: ByteArray): ByteArray {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirs)) as java.security.interfaces.ECPublicKey
        // Only a point on the same curve: other curves could leak our key.
        require(key.params.curve == (mine.public as java.security.interfaces.ECPublicKey).params.curve && onCurve(key)) { "bad key" }
        val z = KeyAgreement.getInstance("ECDH").run { init(mine.private); doPhase(key, true); generateSecret() }
        return mac(z, "pair".toByteArray(), transcript)
    }

    private fun onCurve(k: java.security.interfaces.ECPublicKey): Boolean {
        val p = (k.params.curve.field as java.security.spec.ECFieldFp).p
        val x = k.w.affineX; val y = k.w.affineY
        if (x.signum() < 0 || y.signum() < 0 || x >= p || y >= p) return false
        return y.multiply(y).mod(p) == x.multiply(x).multiply(x).add(k.params.curve.a.multiply(x)).add(k.params.curve.b).mod(p)
    }

    fun write(out: DataOutputStream, data: ByteArray) { out.writeInt(data.size); out.write(data); out.flush() }
    fun read(inp: DataInputStream, max: Int = MAX_FRAME): ByteArray {
        val n = inp.readInt()
        if (n !in 1..max) throw IOException("bad frame")
        return ByteArray(n).also(inp::readFully)
    }

    /** One encrypted connection. Messages are numbered, so none can be repeated, dropped or reordered unnoticed. */
    class Channel(private val inp: DataInputStream, private val out: DataOutputStream, secret: ByteArray, phoneNonce: ByteArray, tvNonce: ByteArray, phone: Boolean) {
        private val toTv = SecretKeySpec(mac(secret, "to-tv".toByteArray(), phoneNonce, tvNonce), "AES")
        private val toPhone = SecretKeySpec(mac(secret, "to-phone".toByteArray(), phoneNonce, tvNonce), "AES")
        private val sendKey = if (phone) toTv else toPhone
        private val readKey = if (phone) toPhone else toTv
        private var sent = 0L
        private var got = 0L

        private fun cipher(mode: Int, key: SecretKeySpec, n: Long) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(0).putLong(n).array())) }
        @Synchronized fun send(text: String) = write(out, cipher(Cipher.ENCRYPT_MODE, sendKey, sent++).doFinal(text.toByteArray()))
        fun receive(): String = String(cipher(Cipher.DECRYPT_MODE, readKey, got++).doFinal(read(inp, MAX_PAIRED)))
    }
}
