package com.example.m3etvlauncher.core

/** Marks and small letters for kana typed on the M3E keyboard. */
object Kana {
    // Each group cycles: plain → voiced → half-voiced / small → plain.
    private val groups = listOf(
        "かが", "きぎ", "くぐ", "けげ", "こご", "さざ", "しじ", "すず", "せぜ", "そぞ", "ただ", "ちぢ", "てで", "とど",
        "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ",
        "あぁ", "いぃ", "うぅゔ", "えぇ", "おぉ", "つっづ", "やゃ", "ゆゅ", "よょ", "わゎ",
    )
    private val next: Map<Char, Char> = groups.flatMap { g -> g.indices.map { g[it] to g[(it + 1) % g.length] } }.toMap()
    private const val PLAIN = "かきくけこさしすせそたちつてとはひふへほう"
    private const val VOICED = "がぎぐげござじずぜぞだぢづでどばびぶべぼゔ"
    private const val HALF_FROM = "はひふへほ"
    private const val HALF_TO = "ぱぴぷぺぽ"

    /** The 小゛゜ key of a phone keyboard: the next variant of [c], or null when it has none. */
    fun cycle(c: Char): Char? = next[c]

    /** The ゛ key: か → が, は → ば, ば → ぱ, and back to plain. Null when [c] can't take a mark. */
    fun voice(c: Char): Char? {
        PLAIN.indexOf(c).let { if (it >= 0) return VOICED[it] }
        if (c == 'っ') return 'づ'
        val i = VOICED.indexOf(c)
        if (i >= 0) return HALF_FROM.indexOf(PLAIN[i]).let { if (it >= 0) HALF_TO[it] else PLAIN[i] }
        return HALF_TO.indexOf(c).let { if (it >= 0) HALF_FROM[it] else null }
    }
}
