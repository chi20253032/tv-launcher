package com.example.m3etvlauncher.core.remote

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.m3etvlauncher.MainActivity
import com.example.m3etvlauncher.core.Actions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream

/** [kind]: slide, video, file or apk. [index] of [count]: photos of one slideshow. */
@Serializable data class FileHead(val name: String, val size: Long, val kind: String, val mime: String = "", val index: Int = 0, val count: Int = 1)

/** A bare file name: no folders, nothing hidden, no control characters. */
fun safeName(n: String): String = n.substringAfterLast('/').substringAfterLast('\\').filter { !it.isISOControl() && it !in "<>:\"|?*" }.trim().trimStart('.').takeLast(120).ifBlank { "file" }

/** Files a phone sends. One at a time per phone; pieces go to a temporary file and are kept only when complete. */
class Incoming(private val ctx: Context) {
    private var head: FileHead? = null
    private var out: FileOutputStream? = null
    private var got = 0L
    private val dir get() = File(ctx.cacheDir, "incoming").apply { mkdirs() }
    private val tmp = File(ctx.cacheDir, "incoming_${System.identityHashCode(this)}.part")

    @Synchronized fun begin(h: FileHead): Reply {
        drop()
        if (h.size <= 0 || h.kind !in KINDS) return Reply(false, "送れない種類のファイルです")
        if (h.size > ctx.cacheDir.usableSpace - SPARE) return Reply(false, "テレビの空き容量が足りません")
        if (h.kind == "slide" && h.index == 0 || h.kind == "video") clear()
        head = h; got = 0; out = FileOutputStream(tmp)
        return Reply(true)
    }

    @Synchronized fun part(b: ByteArray): Boolean {
        val h = head ?: return false; val o = out ?: return false
        if (got + b.size > h.size) { drop(); return false }
        o.write(b); got += b.size; return true
    }

    /** The finished file's description and where it is, or null when something is missing. */
    @Synchronized fun end(): Pair<FileHead, File>? {
        val h = head ?: return null
        runCatching { out?.close() }; out = null; head = null
        if (got != h.size) { tmp.delete(); return null }
        val f = File(dir, (if (h.kind == "slide") "slide_%04d_".format(h.index) else "") + safeName(h.name))
        f.delete()
        return if (tmp.renameTo(f)) h to f else null
    }

    @Synchronized fun drop() { runCatching { out?.close() }; out = null; head = null; tmp.delete() }
    private fun clear() { Show.stop(); dir.listFiles()?.forEach { it.delete() } }

    /** Shows, keeps or installs what arrived. */
    suspend fun use(h: FileHead, f: File): Reply = when (h.kind) {
        "slide" -> if (h.index < h.count - 1) Reply(true) else {
            Show.slides.value = dir.listFiles().orEmpty().filter { it.name.startsWith("slide_") }.sortedBy { it.name }
            front("テレビに表示しました") { Show.stop() }
        }
        "video" -> { Show.video.value = f; front("テレビで再生します") { Show.stop() } }
        "apk" -> {
            // The TV's own installer asks the person at the TV; nothing is installed without that.
            // Through our own screen: only this app may hand its file to the installer.
            val i = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "install").putExtra(MainActivity.EXTRA_QUERY, f.name)
            if (Actions.open(ctx, i)) Reply(true, "テレビの画面でインストールを確認してください") else Reply(false, "テレビ側でホームを開いてから、もう一度送ってください")
        }
        else -> {
            val ok = runCatching { keep(h, f) }.isSuccess; f.delete()
            if (ok) { OnScreen.show(ctx, OnScreen.Note("ファイルを受け取りました", safeName(h.name), "ダウンロードの中の M3E に保存しました")); Reply(true, "テレビのダウンロードに保存しました") } else Reply(false, "テレビに保存できませんでした")
        }
    }

    private suspend fun front(done: String, undo: () -> Unit): Reply = if (OnScreen.bringForward(ctx)) Reply(true, done) else { undo(); Reply(false, "テレビ側でホームを開くか、Shizuku を起動してください") }

    private fun keep(h: FileHead, f: File) {
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, safeName(h.name)); put(MediaStore.Downloads.MIME_TYPE, h.mime.ifBlank { "application/octet-stream" }); put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/M3E") }
            val u: Uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            runCatching { ctx.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }.onFailure { ctx.contentResolver.delete(u, null, null); throw it }
        } else f.copyTo(File(File(ctx.getExternalFilesDir(null), "M3E").apply { mkdirs() }, safeName(h.name)), overwrite = true)
    }

    companion object {
        /** Shows the installer for a file a phone sent; it asks the person at the TV. */
        fun install(ctx: Context, name: String): Boolean { val f = File(File(ctx.cacheDir, "incoming"), safeName(name)); if (!f.isFile) return false
            return runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        private val KINDS = setOf("slide", "video", "file", "apk"); private const val SPARE = 200L * 1024 * 1024; const val PART = 512 * 1024 }
}

/** Photos and videos from a phone on this screen. */
object Show {
    val slides = MutableStateFlow<List<File>>(emptyList())
    val video = MutableStateFlow<File?>(null)
    fun stop() { slides.value = emptyList(); video.value = null }
}
