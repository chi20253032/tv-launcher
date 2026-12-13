package com.example.m3etvlauncher.core

/** Spoken commands: "YouTubeを開いて", "Netflixで鬼滅を検索", otherwise a plain search. */
object VoiceCommands {
    sealed interface Command {
        data class Open(val pkg: String) : Command
        data class SearchIn(val pkg: String, val query: String) : Command
        data class Search(val query: String) : Command
    }

    private val open = Regex("^(.+?)\\s*(を|)\\s*(開いて|ひらいて|開く|起動して|起動|つけて|見せて|再生)\\s*(ください)?[。.!！]?$")
    private val searchIn = Regex("^(.+?)\\s*で\\s*(.+?)\\s*(を)?\\s*(検索|探して|さがして|見たい|再生)\\s*(して)?(ください)?[。.!！]?$")

    private fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC).lowercase().replace(" ", "").replace("　", "")

    /** Best app for a spoken name: exact, then contains either way. [apps] are (package, label). */
    fun findApp(name: String, apps: List<Pair<String, String>>): String? {
        val n = norm(name); if (n.isEmpty()) return null
        return apps.firstOrNull { norm(it.second) == n }?.first
            ?: apps.firstOrNull { norm(it.second).contains(n) }?.first
            ?: apps.filter { n.contains(norm(it.second)) && norm(it.second).length >= 2 }.maxByOrNull { it.second.length }?.first
    }

    fun parse(text: String, apps: List<Pair<String, String>>): Command {
        val t = text.trim()
        searchIn.matchEntire(t)?.let { m -> findApp(m.groupValues[1], apps)?.let { return Command.SearchIn(it, m.groupValues[2].trim()) } }
        open.matchEntire(t)?.let { m -> findApp(m.groupValues[1], apps)?.let { return Command.Open(it) } }
        return Command.Search(t)
    }
}
