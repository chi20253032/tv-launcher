package com.example.m3etvlauncher.core

/**
 * The kana being typed and what it may become. Pure state: every call returns what to commit to the text field and
 * what to show underlined there.
 */
class Composer(private val convert: (String) -> List<KanaKanji.Candidate>) {
    /** [commit] goes into the field for good; [composing] replaces the underlined text ("" removes it). */
    data class Edit(val commit: String = "", val composing: String = "")

    var reading = ""
        private set
    /** The candidate shown in the field while pressing 変換, or -1 while typing. */
    var picked = -1
        private set
    private var cachedFor: String? = null
    private var cached: List<KanaKanji.Candidate> = emptyList()

    val active get() = reading.isNotEmpty()
    fun candidates(): List<KanaKanji.Candidate> {
        if (reading.isEmpty()) return emptyList()
        if (cachedFor != reading) { cached = convert(reading); cachedFor = reading }
        return cached
    }

    /** Candidates worked out elsewhere (a background thread) for [forReading]. */
    fun offer(forReading: String, list: List<KanaKanji.Candidate>) { if (forReading == reading && cachedFor != reading) { cached = list; cachedFor = forReading } }

    private fun shown(): String = candidateText() ?: reading
    private fun candidateText() = cached.getOrNull(picked)?.takeIf { picked >= 0 }?.let { it.text + reading.drop(it.length) }
    private fun edit(commit: String = "") = Edit(commit, shown())

    fun type(text: String): Edit {
        // Typing after 変換 keeps the conversion and starts the next word.
        val done = if (picked >= 0) take() else ""
        // The dictionary takes a limited reading; very long input is kept as typed.
        val overflow = if (reading.length + text.length > KanaKanji.MAX_READING) reading.also { reading = "" } else ""
        reading += text
        return edit(done + overflow)
    }

    /** Applies a mark or small-letter change to the last kana. Null when nothing is being typed. */
    fun change(f: (Char) -> Char?): Edit? {
        if (reading.isEmpty()) return null
        picked = -1
        f(reading.last())?.let { reading = reading.dropLast(1) + it }
        return edit()
    }

    /** Null when nothing is being typed: the field's own text should be deleted instead. */
    fun delete(): Edit? {
        if (reading.isEmpty()) return null
        if (picked >= 0) picked = -1 else reading = reading.dropLast(1)
        return edit()
    }

    /** 変換: the next candidate that covers the whole reading. */
    fun next(): Edit {
        val list = candidates()
        val whole = list.indices.filter { list[it].length == reading.length }
        if (whole.isNotEmpty()) picked = whole.firstOrNull { it > picked } ?: whole.first()
        return edit()
    }

    /** Takes candidate [i]; kana it doesn't cover stay to be converted next. */
    fun choose(i: Int): Edit {
        val list = candidates()
        if (i !in list.indices) return edit()
        picked = i
        return edit(take())
    }

    /** Takes [text] for everything typed so far (a predicted word). */
    fun replace(text: String): Edit { reset(); return Edit(text) }

    fun finish(): Edit = if (picked >= 0) { val t = take() + reading; reset(); Edit(t) } else { val t = reading; reset(); Edit(t) }

    fun reset() { reading = ""; picked = -1; cachedFor = null; cached = emptyList() }

    private fun take(): String {
        val c = cached[picked]
        reading = reading.drop(c.length); picked = -1
        return c.text
    }
}
