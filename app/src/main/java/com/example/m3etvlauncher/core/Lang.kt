package com.example.m3etvlauncher.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.m3etvlauncher.BuildConfig
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale

enum class AppLanguage(val label: String) { Auto("自動（端末の言語）"), Ja("日本語"), En("English") }

/** The app is written in Japanese; this shows it in English. The table is assets/en.txt, one "Japanese<tab>English" per line. */
object Lang {
    /** Null while Japanese is shown. Screens reading it are drawn again when it changes. */
    private var table by mutableStateOf<Table?>(null)
    val english get() = table != null
    val locale: Locale get() = if (english) Locale.ENGLISH else Locale.JAPAN

    fun start(app: App) { app.scope.launch { app.prefs.prefs.map { it.language }.distinctUntilChanged().collect { l ->
        // Automated tests look for the Japanese words, whatever language their emulator uses.
        val en = l == AppLanguage.En || (l == AppLanguage.Auto && !BuildConfig.DEBUG && Locale.getDefault().language != "ja")
        table = if (en) runCatching { Table(app.assets.open("en.txt").bufferedReader().readLines()) }.getOrNull() else null
    } } }

    fun tr(s: String): String = table?.get(s) ?: s

    class Table(lines: List<String>) {
        private val exact = HashMap<String, String>()
        private class Pattern(val regex: Regex, val parts: List<String>, val to: String)
        private val patterns: List<Pattern>
        private val cache = Collections.synchronizedMap(object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 400
        })

        init {
            val p = mutableListOf<Pattern>()
            lines.filter { '\t' in it }.forEach { l ->
                val (ja, en) = l.split('\t', limit = 2).map { it.replace("\\n", "\n") }
                if ("{}" !in ja) exact[ja] = en
                else { val parts = ja.split("{}"); p += Pattern(Regex(parts.joinToString("(.*?)") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL), parts.filter { it.isNotBlank() }, en) }
            }
            // The most specific pattern goes first.
            patterns = p.sortedByDescending { x -> x.parts.sumOf { it.length } }
        }

        fun knows(ja: String) = ja in exact
        operator fun get(s: String): String = if (s.none { it > '\u2E7F' }) s else cache[s] ?: find(s, 0).also { cache[s] = it }

        private fun whole(s: String, depth: Int): String? = exact[s] ?: if (depth > 3) null else patterns.firstNotNullOfOrNull { p ->
            if (p.parts.any { it !in s }) return@firstNotNullOfOrNull null
            val m = p.regex.matchEntire(s) ?: return@firstNotNullOfOrNull null
            val v = m.groupValues.drop(1).map { find(it, depth + 1) }.iterator()
            Regex("\\{\\}").replace(p.to) { Regex.escapeReplacement(if (v.hasNext()) v.next() else "").replace("\\$", "$").replace("\\\\", "\\") }
        }

        /** The whole text, or else its parts: many lines are put together from a label and a value. */
        private fun find(s: String, depth: Int): String {
            if (s.none { it > '\u2E7F' }) return s
            whole(s, depth)?.let { return it }
            for (cut in CUTS) {
                if (cut !in s) continue
                val parts = s.split(cut); val out = parts.map { if (depth > 3) it else exact[it.trim()] ?: find(it, depth + 1) }
                if (out != parts) return out.joinToString(if (cut == "、" || cut == "・") ", " else cut)
            }
            // A known label at the front: "音量: 30".
            return exact.keys.filter { it.length > 2 && s.startsWith(it) && it.last() in " :" }.maxByOrNull { it.length }?.let { exact[it] + find(s.drop(it.length), depth + 1) } ?: s
        }
        private companion object { val CUTS = listOf("\n", " ・ ", ": ", "、", " → ", "・") }
    }
}

/** [s] in the language the app is shown in. */
fun tr(s: String): String = Lang.tr(s)
