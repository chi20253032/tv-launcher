package com.example.m3etvlauncher.core.remote

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.core.FullCompile
import com.example.m3etvlauncher.core.NowPlaying
import com.example.m3etvlauncher.core.Parsers
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

/** What the TV is playing, as sent to the phone. */
@Serializable
data class RemoteTrack(val title: String, val artist: String, val playing: Boolean, val position: Long, val duration: Long, val speed: Float, val prev: Boolean, val next: Boolean, val seek: Boolean) {
    fun toTrack(art: Bitmap?) = NowPlaying.Track("", title, artist, art, playing, position, duration, speed, android.os.SystemClock.elapsedRealtime(), prev, next, seek)
}

@Serializable
data class RemoteNote(val app: String, val title: String, val text: String)

internal val remoteJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Only plain web links may be opened from a phone: no file, intent or app-private addresses. */
fun webLink(text: String): String? = Regex("https?://[^\\s\"'<>\\\\]+", RegexOption.IGNORE_CASE).find(text)?.value?.take(4_000)

/** Collects a picture sent in pieces. */
class PictureParts(private val max: Int = 6 * 1024 * 1024) {
    private var buf: ByteArrayOutputStream? = null
    @Synchronized fun begin() { buf = ByteArrayOutputStream() }
    @Synchronized fun add(part: ByteArray): Boolean {
        val b = buf ?: return false
        if (b.size() + part.size > max) { buf = null; return false }
        b.write(part); return true
    }
    @Synchronized fun end(): ByteArray? = buf?.toByteArray()?.takeIf { it.isNotEmpty() }.also { buf = null }
}

/** Messages and pictures shown on this screen for a while. Drawn by the launcher, or over other apps by the overlay service. */
object OnScreen {
    data class Note(val app: String, val title: String, val text: String, val at: Long = System.nanoTime())
    val note = MutableStateFlow<Note?>(null)
    val picture = MutableStateFlow<Bitmap?>(null)
    /** A message from the family across the screen, until it is closed or a minute is over. */
    val big = MutableStateFlow<Note?>(null)
    val canDraw get() = FullCompile.visible.value || overlay
    /** Set while the overlay service can draw over other apps. */
    @Volatile var overlay = false

    suspend fun show(ctx: Context, n: Note) {
        if (FullCompile.visible.value || overlay) note.value = n
        // Android lets background apps show only plain toasts.
        else withContext(Dispatchers.Main) { Toast.makeText(ctx, listOf(n.app, n.title, n.text).filter { it.isNotBlank() }.joinToString("\n").take(200), Toast.LENGTH_LONG).show() }
    }

    /** Starts [i] even when we are in the background; Android allows that only through Shizuku. */
    suspend fun openLink(ctx: Context, url: String): Boolean {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (FullCompile.visible.value && withContext(Dispatchers.Main) { runCatching { ctx.startActivity(i) }.isSuccess }) return true
        return ShizukuManager.quietExec("am start -a android.intent.action.VIEW -d ${Parsers.shQuote(url)}")?.let { it.ok && "Error" !in it.out + it.err } == true
    }

    suspend fun bringForward(ctx: Context): Boolean {
        if (FullCompile.visible.value) return true
        return ShizukuManager.quietExec("am start -n ${ctx.packageName}/${MainActivity::class.java.name}")?.ok == true
    }
}

internal fun jpeg(b: Bitmap, quality: Int): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
internal fun ByteArray.b64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
internal fun String.unb64(): ByteArray? = runCatching { Base64.decode(this, Base64.NO_WRAP) }.getOrNull()

internal fun scaled(b: Bitmap, side: Int): Bitmap {
    val k = side / maxOf(b.width, b.height).toFloat()
    val soft = if (android.os.Build.VERSION.SDK_INT >= 26 && b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    return if (k >= 1f) soft else Bitmap.createScaledBitmap(soft, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
}

/** Reads a shared picture no larger than a TV needs, turned the right way up. */
internal fun loadPicture(ctx: Context, uri: Uri, side: Int = 1920): Bitmap? = runCatching {
    if (android.os.Build.VERSION.SDK_INT >= 28) android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        val k = side / maxOf(info.size.width, info.size.height).toFloat()
        if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    } else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= side) s *= 2
        val turn = ctx.contentResolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        } ?: 0f
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }?.let { b ->
            val b2 = scaled(b, side)
            if (turn == 0f) b2 else Bitmap.createBitmap(b2, 0, 0, b2.width, b2.height, android.graphics.Matrix().apply { postRotate(turn) }, true)
        }
    }
}.getOrNull()
