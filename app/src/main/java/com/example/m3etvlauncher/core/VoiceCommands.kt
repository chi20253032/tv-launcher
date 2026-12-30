package com.example.m3etvlauncher.core

/** Spoken commands: "YouTubeを開いて", "Netflixで鬼滅を検索", otherwise a plain search. */
object VoiceCommands {
    sealed interface Command {
        data class Open(val pkg: String) : Command
        data class SearchIn(val pkg: String, val query: String) : Command
        data class Search(val query: String) : Command
        /** Volume as a share of the maximum (0..100), or a step up/down. */
        data class Volume(val percent: Int? = null, val step: Int = 0) : Command
        data class Mute(val on: Boolean) : Command
        /** A device switch through Shizuku. */
        data class Shell(val cmd: String, val label: String) : Command
        data class Do(val action: com.example.m3etvlauncher.data.KeyAction) : Command
    }

    private val volume = Regex("^(音量|ボリューム)\\s*(を)?\\s*(\\d{1,3})\\s*(%|パーセント)?\\s*(に)?\\s*(して|する)?(ください)?[。.!！]?$")
    private fun device(t: String): Command? {
        volume.matchEntire(t)?.let { m -> return Command.Volume(percent = m.groupValues[3].toInt().coerceIn(0, 100)) }
        val n = t.replace(" ", "").replace("　", "")
        return when {
            Regex("(音量|ボリューム)を?(上げ|あげ|大きく)").containsMatchIn(n) -> Command.Volume(step = 1)
            Regex("(音量|ボリューム)を?(下げ|さげ|小さく)").containsMatchIn(n) -> Command.Volume(step = -1)
            Regex("ミュート(解除|を解除|をやめ)|消音(解除|を解除)").containsMatchIn(n) -> Command.Mute(false)
            Regex("ミュート|消音|音を消").containsMatchIn(n) -> Command.Mute(true)
            Regex("(wi-?fi|ワイファイ)を?(オフ|切|消|止)", RegexOption.IGNORE_CASE).containsMatchIn(n) -> Command.Shell("svc wifi disable", "Wi-Fi オフ")
            Regex("(wi-?fi|ワイファイ)を?(オン|つけ|入れ|付け)", RegexOption.IGNORE_CASE).containsMatchIn(n) -> Command.Shell("svc wifi enable", "Wi-Fi オン")
            Regex("(bluetooth|ブルートゥース)を?(オフ|切|消|止)", RegexOption.IGNORE_CASE).containsMatchIn(n) -> Command.Shell("svc bluetooth disable", "Bluetooth オフ")
            Regex("(bluetooth|ブルートゥース)を?(オン|つけ|入れ|付け)", RegexOption.IGNORE_CASE).containsMatchIn(n) -> Command.Shell("svc bluetooth enable", "Bluetooth オン")
            Regex("(画面|テレビ)を?(消して|オフ|切って)|おやすみ").containsMatchIn(n) -> Command.Shell("input keyevent 223", "画面オフ")
            Regex("^番組表(を?(開いて|見せて|出して|ひらいて))?$").containsMatchIn(n) -> Command.Do(com.example.m3etvlauncher.data.KeyAction.Guide)
            Regex("^(設定|セッテイ)を?(開いて|ひらいて|見せて)$").containsMatchIn(n) -> Command.Do(com.example.m3etvlauncher.data.KeyAction.Settings)
            Regex("^ホーム(に|へ)?(戻って|もどって|戻る)?$").containsMatchIn(n) -> Command.Do(com.example.m3etvlauncher.data.KeyAction.Home)
            Regex("^(一時停止|止めて|とめて|再生して|続きを再生)(して)?$").containsMatchIn(n) -> Command.Do(com.example.m3etvlauncher.data.KeyAction.PlayPause)
            else -> null
        }
    }

    /** "YouTubeを開いて、音量を20にして": split where one request ends and the next begins. Each part must be a command of its own, or the whole stays one. */
    fun parseAll(text: String, apps: List<Pair<String, String>>): List<Command> {
        val parts = text.trim().split(Regex("(?<=て)(?:から|、|,|\\s)*(?:そして|それから|あと)?\\s*|、|(?:そして|それから)")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size in 2..5) {
            val each = parts.map { parse(it, apps) }
            if (each.none { it is Command.Search }) return each
        }
        return listOf(parse(text, apps))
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
        device(t)?.let { return it }
        searchIn.matchEntire(t)?.let { m -> findApp(m.groupValues[1], apps)?.let { return Command.SearchIn(it, m.groupValues[2].trim()) } }
        open.matchEntire(t)?.let { m -> findApp(m.groupValues[1], apps)?.let { return Command.Open(it) } }
        return Command.Search(t)
    }
}
