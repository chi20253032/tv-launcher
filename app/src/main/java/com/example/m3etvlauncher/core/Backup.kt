package com.example.m3etvlauncher.core

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.m3etvlauncher.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/** Exports/imports launcher settings as JSON in the Downloads folder. */
object Backup {
    const val FILE = "m3e-launcher-backup.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    suspend fun export(ctx: Context, prefs: Prefs): String = withContext(Dispatchers.IO) {
        val text = json.encodeToString(Prefs.serializer(), prefs.copy(history = emptyList()))
        if (Build.VERSION.SDK_INT >= 29) {
            val r = ctx.contentResolver
            findDownload(ctx)?.let { r.delete(it, null, null) }
            val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, FILE)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
            }) ?: error("保存できませんでした")
            r.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            "ダウンロードフォルダに $FILE を保存しました"
        } else {
            val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FILE)
            f.writeText(text)
            "${f.absolutePath} に保存しました"
        }
    }

    suspend fun import(ctx: Context): Prefs = withContext(Dispatchers.IO) {
        val text = if (Build.VERSION.SDK_INT >= 29) {
            val uri = findDownload(ctx) ?: error("$FILE が見つかりません")
            ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        } else File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FILE).readText()
        json.decodeFromString(Prefs.serializer(), text)
    }

    private fun findDownload(ctx: Context): android.net.Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        ctx.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME}=?", arrayOf(FILE), "${MediaStore.Downloads.DATE_MODIFIED} DESC",
        )?.use { c -> if (c.moveToFirst()) return android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)) }
        return null
    }

    /** Validates a backup round-trip; used by tests. */
    fun encode(p: Prefs) = json.encodeToString(Prefs.serializer(), p)
    fun decode(s: String) = json.decodeFromString(Prefs.serializer(), s)
}
