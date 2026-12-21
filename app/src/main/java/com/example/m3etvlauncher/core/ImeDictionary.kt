package com.example.m3etvlauncher.core

import android.content.Context
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.GZIPInputStream

/** The conversion dictionary: unpacked once, then mapped, so it takes no app memory while typing. */
object ImeDictionary {
    private const val VERSION = 1   // raise when the files in assets/ime change
    @Volatile var converter: KanaKanji? = null
        private set
    private var learned: LinkedHashMap<String, String>? = null

    /** Kept out of backups: what was typed stays on this device. */
    private fun dir(ctx: Context) = File(ctx.noBackupFilesDir, "ime").apply { mkdirs() }

    /** Call off the main thread: the first time takes a moment. */
    @Synchronized fun load(ctx: Context): KanaKanji? {
        converter?.let { return it }
        return runCatching { KanaKanji(map(ctx, "words"), map(ctx, "matrix")) }.getOrNull()?.also { converter = it }
    }

    private fun map(ctx: Context, name: String): ByteBuffer {
        val f = File(dir(ctx), "$name-$VERSION.bin")
        if (!f.exists()) {
            dir(ctx).listFiles { x -> x.name.startsWith("$name-") }?.forEach { it.delete() }
            // Written under another name first, so a cut-off copy is never used.
            val tmp = File(dir(ctx), "$name.tmp")
            GZIPInputStream(ctx.assets.open("ime/$name.bin.gz")).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            check(tmp.renameTo(f))
        }
        return RandomAccessFile(f, "r").use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()) }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val type = MapSerializer(String.serializer(), String.serializer())
    private fun file(ctx: Context) = File(dir(ctx), "learned.json")

    @Synchronized fun learned(ctx: Context): Map<String, String> = LinkedHashMap(memory(ctx))
    private fun memory(ctx: Context) = learned ?: LinkedHashMap(runCatching { json.decodeFromString(type, file(ctx).readText()) }.getOrDefault(emptyMap())).also { learned = it }

    /** Remembers the spelling chosen for a reading; the newest [MAX] are kept. */
    @Synchronized fun learn(ctx: Context, reading: String, text: String) {
        val m = memory(ctx)
        m.remove(reading); m[reading] = text
        while (m.size > MAX) m.remove(m.keys.first())
        runCatching { file(ctx).writeText(json.encodeToString(type, m)) }
    }

    @Synchronized fun forget(ctx: Context) { learned = LinkedHashMap(); file(ctx).delete() }
    private const val MAX = 500
}
