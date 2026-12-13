package com.example.m3etvlauncher.core

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.shizuku.ShizukuManager
import com.example.m3etvlauncher.shizuku.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Launcher settings backup that survives uninstalling the app.
 *
 * Targets:
 *  - Shizuku: /data/local/tmp/m3e/backup.json — owned by the shell user, untouched by uninstall.
 *  - Downloads: Download/M3ELauncher/backup.json — public storage, also kept on uninstall. After a
 *    reinstall the file belongs to the old install, so it is read through Shizuku or a file picker.
 *  - Android backup (allowBackup): restored by the system on reinstall when device backup is on.
 */
object Backup {
    const val FILE = "backup.json"
    const val DIR = "M3ELauncher"
    const val SHIZUKU_DIR = "/data/local/tmp/m3e"
    const val SHIZUKU_PATH = "$SHIZUKU_DIR/$FILE"
    private val sdcardPath get() = "${Environment.getExternalStorageDirectory().absolutePath}/${Environment.DIRECTORY_DOWNLOADS}/$DIR/$FILE"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    @Serializable
    data class Envelope(val version: Int = 1, val savedAt: Long, val includesSecrets: Boolean, val prefs: Prefs)

    enum class Source(val label: String) { Shizuku("Shizuku 保存"), Downloads("ダウンロードフォルダ"), Picked("選んだファイル"), Older("過去のバックアップ") }
    const val GENERATIONS = 5

    data class Found(val source: Source, val envelope: Envelope) {
        val summary: String get() {
            val p = envelope.prefs
            val date = java.text.SimpleDateFormat("yyyy/M/d HH:mm", java.util.Locale.JAPAN).format(java.util.Date(envelope.savedAt))
            return "$date ・ プロフィール ${p.profiles.size} ・ お気に入り ${p.profiles.sumOf { it.favorites.size }}"
        }
    }

    /** What goes into a backup: no history; PIN and TMDB key only when asked. */
    fun sanitize(p: Prefs, includeSecrets: Boolean): Prefs = p.copy(
        history = emptyList(),
        onboardingDone = true,
        pin = if (includeSecrets) p.pin else "",
        tmdbKey = if (includeSecrets) p.tmdbKey else "",
    )

    /** Restored settings keep the current secrets when the backup has none. */
    fun merge(current: Prefs, e: Envelope): Prefs = e.prefs.copy(
        history = current.history,
        onboardingDone = true,
        pin = if (e.includesSecrets) e.prefs.pin else current.pin,
        tmdbKey = if (e.includesSecrets) e.prefs.tmdbKey else current.tmdbKey,
    )

    fun encode(p: Prefs, includeSecrets: Boolean = true, now: Long = System.currentTimeMillis()): String =
        json.encodeToString(Envelope.serializer(), Envelope(savedAt = now, includesSecrets = includeSecrets, prefs = sanitize(p, includeSecrets)))

    /** Accepts the envelope and the older bare-Prefs format. */
    fun decodeEnvelope(text: String): Envelope =
        runCatching { json.decodeFromString(Envelope.serializer(), text) }.getOrElse {
            Envelope(savedAt = 0, includesSecrets = true, prefs = json.decodeFromString(Prefs.serializer(), text))
        }

    fun decode(s: String): Prefs = decodeEnvelope(s).prefs

    const val QR_PREFIX = "M3E1:"

    /** Small text form for a QR code: no secrets, no history, gzip + base64. */
    fun compact(p: Prefs): String {
        val slim = p.copy(watchlist = emptyList(), searchHistory = emptyList())
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.GZIPOutputStream(out).use { it.write(encode(slim, includeSecrets = false, now = 0).toByteArray()) }
        }.toByteArray()
        return QR_PREFIX + java.util.Base64.getEncoder().withoutPadding().encodeToString(bytes)
    }

    /** Reverses [compact]; null when the text is not a launcher QR backup. */
    fun fromCompact(text: String): Envelope? = runCatching {
        val t = text.trim()
        require(t.startsWith(QR_PREFIX))
        val bytes = java.util.Base64.getDecoder().decode(t.removePrefix(QR_PREFIX))
        decodeEnvelope(java.util.zip.GZIPInputStream(bytes.inputStream()).use { it.readBytes() }.decodeToString())
    }.getOrNull()

    private fun shizukuReady() = ShizukuManager.state.value == ShizukuState.Ready

    // ---------------- writing ----------------

    suspend fun saveShizuku(text: String): Boolean {
        if (!shizukuReady()) return false
        val b64 = Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
        val r = ShizukuManager.tryExec("mkdir -p $SHIZUKU_DIR && echo $b64 | base64 -d > $SHIZUKU_PATH.tmp && mv $SHIZUKU_PATH.tmp $SHIZUKU_PATH")
        if (r?.ok == true) {
            // Keep the last few generations so an unwanted change can be undone.
            ShizukuManager.tryExec("mkdir -p $SHIZUKU_DIR/gen && cp $SHIZUKU_PATH $SHIZUKU_DIR/gen/backup-\$(date +%s).json && " +
                "ls -1t $SHIZUKU_DIR/gen/*.json | tail -n +${GENERATIONS + 1} | xargs rm -f")
        }
        return r?.ok == true
    }

    suspend fun saveDownloads(ctx: Context, text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val r = ctx.contentResolver
                val uri = ownDownload(ctx) ?: r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, FILE)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DIR")
                })
                if (uri != null) { r.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }; return@runCatching true }
                // A file left by a previous install is not ours to overwrite; replace it through Shizuku.
                if (shizukuReady()) {
                    val b64 = Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
                    return@runCatching ShizukuManager.tryExec("mkdir -p \"${File(sdcardPath).parent}\" && echo $b64 | base64 -d > \"$sdcardPath\"")?.ok == true
                }
                false
            } else {
                File(sdcardPath).apply { parentFile?.mkdirs() }.writeText(text); true
            }
        }.onFailure { android.util.Log.w("M3E", "backup to Downloads failed", it) }.getOrDefault(false)
    }

    data class SaveResult(val shizuku: Boolean?, val downloads: Boolean?) {
        val message: String get() = buildList {
            shizuku?.let { add("Shizuku 保存: ${if (it) "OK" else "失敗（Shizuku を確認）"}") }
            downloads?.let { add("ダウンロード: ${if (it) "OK" else "失敗"}") }
        }.joinToString("\n").ifEmpty { "保存先が選ばれていません" }
    }

    suspend fun save(ctx: Context, p: Prefs): SaveResult {
        val text = encode(p, p.backupSecrets)
        val r = SaveResult(
            shizuku = if (p.backupShizuku) saveShizuku(text) else null,
            downloads = if (p.backupDownloads) saveDownloads(ctx, text) else null,
        )
        val sp = ctx.getSharedPreferences("backup_state", Context.MODE_PRIVATE).edit()
        val now = System.currentTimeMillis()
        if (r.shizuku == true) sp.putLong("shizuku", now)
        if (r.downloads == true) sp.putLong("downloads", now)
        sp.apply()
        return r
    }

    fun lastSaved(ctx: Context, source: Source): Long =
        ctx.getSharedPreferences("backup_state", Context.MODE_PRIVATE).getLong(source.name.lowercase(), 0L)

    // ---------------- finding ----------------

    private suspend fun readShizuku(path: String): String? {
        if (!shizukuReady()) return null
        val r = ShizukuManager.tryExec("cat \"$path\"") ?: return null
        return r.out.takeIf { r.ok && it.isNotBlank() }
    }

    private fun readDownloadsDirect(ctx: Context): String? {
        ownDownload(ctx)?.let { uri -> return runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull() }
        return runCatching { File(sdcardPath).takeIf { it.canRead() }?.readText() }.getOrNull()
    }

    /** All backups we can see, newest first. */
    suspend fun find(ctx: Context): List<Found> = withContext(Dispatchers.IO) {
        ShizukuManager.refresh()
        buildList {
            readShizuku(SHIZUKU_PATH)?.let { t -> runCatching { add(Found(Source.Shizuku, decodeEnvelope(t))) } }
            (readDownloadsDirect(ctx) ?: readShizuku(sdcardPath))?.let { t -> runCatching { add(Found(Source.Downloads, decodeEnvelope(t))) } }
            if (shizukuReady()) {
                val files = ShizukuManager.tryExec("ls -1t $SHIZUKU_DIR/gen/ 2>/dev/null")?.out?.lines()?.filter { it.endsWith(".json") }.orEmpty()
                // The newest generation equals the main file; list the older ones.
                files.drop(1).take(GENERATIONS).forEach { f ->
                    readShizuku("$SHIZUKU_DIR/gen/$f")?.let { t -> runCatching { add(Found(Source.Older, decodeEnvelope(t))) } }
                }
            }
        }.sortedWith(compareBy<Found> { it.source == Source.Older }.thenByDescending { it.envelope.savedAt })
    }

    fun readPicked(ctx: Context, uri: android.net.Uri): Found =
        Found(Source.Picked, decodeEnvelope(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }))

    private fun ownDownload(ctx: Context): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            ctx.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf(FILE, "${Environment.DIRECTORY_DOWNLOADS}/$DIR%"), "${MediaStore.Downloads.DATE_MODIFIED} DESC",
            )?.use { c -> if (c.moveToFirst()) android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) else null }
        }.getOrNull()
    }
}
