package com.example.m3etvlauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TvProgram(
    val title: String,
    val description: String,
    val poster: String?,
    val previewVideo: String?,
    val intentUri: String?,
    val packageName: String?,
    val channelId: Long,
)

data class TvChannelRow(val id: Long, val packageName: String, val name: String, val programs: List<TvProgram>)

/**
 * Reads Watch Next and app preview channels from TvProvider.
 * Third-party apps normally can't read other apps' rows, so we first try directly
 * (works when READ_EPG_DATA suffices on the device) and then via the shell `content` command.
 */
class TvContentRepository(private val context: Context) {
    private val cols = listOf("_id", "title", "short_description", "poster_art_uri", "preview_video_uri", "intent_uri", "package_name", "channel_id")

    suspend fun watchNext(): List<TvProgram> = query("content://android.media.tv/watch_next_program", cols - "channel_id")
        .map { it.toProgram() }

    suspend fun channels(): List<TvChannelRow> {
        val chans = query("content://android.media.tv/channel", listOf("_id", "package_name", "display_name", "type", "browsable"))
            .filter { it["type"] == "TYPE_PREVIEW" && it["browsable"] != "0" }
        if (chans.isEmpty()) return emptyList()
        val programs = query("content://android.media.tv/preview_program", cols).map { it.toProgram() }.groupBy { it.channelId }
        return chans.mapNotNull { c ->
            val id = c["_id"]?.toLongOrNull() ?: return@mapNotNull null
            val list = programs[id].orEmpty()
            if (list.isEmpty()) null else TvChannelRow(id, c["package_name"].orEmpty(), c["display_name"].orEmpty(), list)
        }
    }

    fun intentFor(p: TvProgram): Intent? = runCatching {
        p.intentUri?.let { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }
    }.getOrNull()?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun Map<String, String>.toProgram() = TvProgram(
        title = this["title"].orEmpty(),
        description = this["short_description"].orEmpty(),
        poster = this["poster_art_uri"]?.takeIf { it.isNotBlank() && it != "NULL" },
        previewVideo = this["preview_video_uri"]?.takeIf { it.isNotBlank() && it != "NULL" },
        intentUri = this["intent_uri"]?.takeIf { it.isNotBlank() && it != "NULL" },
        packageName = this["package_name"],
        channelId = this["channel_id"]?.toLongOrNull() ?: -1,
    )

    private suspend fun query(uri: String, projection: List<String>): List<Map<String, String>> =
        direct(uri, projection) ?: shell(uri, projection)

    private suspend fun direct(uri: String, projection: List<String>): List<Map<String, String>>? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(Uri.parse(uri), projection.toTypedArray(), null, null, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) add(projection.indices.associate { i -> projection[i] to (c.getString(i) ?: "") })
                }
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /** Parses `content query` output: "Row: 0 a=1, b=two, c=NULL". */
    private suspend fun shell(uri: String, projection: List<String>): List<Map<String, String>> {
        val r = ShizukuManager.tryExec("content query --uri $uri --projection ${projection.joinToString(":")}") ?: return emptyList()
        if (!r.ok) return emptyList()
        val keyRegex = Regex(", (${projection.joinToString("|") { Regex.escape(it) }})=")
        return r.out.lineSequence().filter { it.startsWith("Row:") }.map { line ->
            val body = line.substringAfter(' ').substringAfter(' ') // drop "Row: N "
            val normalized = ", $body"
            val matches = keyRegex.findAll(normalized).toList()
            matches.mapIndexed { i, m ->
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else normalized.length
                m.groupValues[1] to normalized.substring(m.range.last + 1, end)
            }.toMap()
        }.toList()
    }
}
