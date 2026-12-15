package com.example.m3etvlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Last app list saved on disk (labels, icons, banners), so the home screen can draw at once on a cold start
 * while the real list loads from the package manager.
 */
object AppSnapshot {
    private fun dir(ctx: Context) = File(ctx.cacheDir, "apps_snapshot").apply { mkdirs() }

    suspend fun load(ctx: Context): List<AppEntry>? = withContext(Dispatchers.IO) { coroutineScope {
        val d = dir(ctx); val idx = File(d, "index.json")
        if (!idx.exists()) return@coroutineScope null
        runCatching {
            val arr = JSONArray(idx.readText())
            (0 until arr.length()).map { i -> async {
                val o = arr.getJSONObject(i); val pkg = o.getString("p")
                val icon = img(File(d, "$pkg.i.webp")) ?: return@async null
                AppEntry(pkg, o.getString("l"), img(File(d, "$pkg.b.webp")), icon, o.getBoolean("t"))
            } }.awaitAll().filterNotNull().takeIf { it.isNotEmpty() }
        }.getOrNull()
    } }

    suspend fun save(ctx: Context, apps: List<AppEntry>) = withContext(Dispatchers.IO) {
        runCatching {
            val d = dir(ctx); val arr = JSONArray()
            val keep = HashSet<String>()
            apps.forEach { a ->
                arr.put(JSONObject().put("p", a.packageName).put("l", a.label).put("t", a.isTvApp))
                write(File(d, "${a.packageName}.i.webp"), a.icon); keep += "${a.packageName}.i.webp"
                a.banner?.let { write(File(d, "${a.packageName}.b.webp"), it); keep += "${a.packageName}.b.webp" }
            }
            File(d, "index.json").writeText(arr.toString()); keep += "index.json"
            d.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        }
    }

    private fun img(f: File): ImageBitmap? = if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
    @Suppress("DEPRECATION")
    private fun write(f: File, b: ImageBitmap) = f.outputStream().use {
        b.asAndroidBitmap().compress(if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 90, it)
    }
}
