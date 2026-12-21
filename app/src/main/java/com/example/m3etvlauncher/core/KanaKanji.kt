package com.example.m3etvlauncher.core

import java.nio.ByteBuffer

/**
 * Kana to kanji conversion on the device: the cheapest path through the IPADIC words that spell the reading.
 * Nothing that is typed leaves the device. The dictionary files are made by tools/build_kana_dict.py.
 */
class KanaKanji(private val words: ByteBuffer, private val matrix: ByteBuffer) {
    /** [text] replaces the first [length] kana of the reading. */
    data class Candidate(val text: String, val length: Int)

    private class Node(val start: Int, val end: Int, val entry: Int, val left: Int, val right: Int, val cost: Int, val kana: Boolean) {
        var total = Int.MAX_VALUE
        var prev: Node? = null
    }

    private val readings = words.getInt(0)
    private val entries = words.getInt(4)
    private val readingChars = words.getInt(8)
    private val offReading = 16
    private val offFirst = offReading + 4 * (readings + 1)
    private val offSurface = offFirst + 4 * (readings + 1)
    private val offLeft = offSurface + 4 * (entries + 1)
    private val offRight = offLeft + 2 * entries
    private val offCost = offRight + 2 * entries
    private val offReadingText = offCost + 2 * entries
    private val offSurfaceText = offReadingText + 2 * readingChars
    private val size = matrix.getShort(0).toInt()

    private fun link(right: Int, left: Int) = matrix.getShort(2 + 2 * (right * size + left)).toInt()
    private fun first(r: Int) = words.getInt(offFirst + 4 * r)
    private fun left(e: Int) = words.getShort(offLeft + 2 * e).toInt()
    private fun right(e: Int) = words.getShort(offRight + 2 * e).toInt()
    private fun cost(e: Int) = words.getShort(offCost + 2 * e).toInt()
    private fun surface(e: Int): String {
        val a = words.getInt(offSurface + 4 * e); val b = words.getInt(offSurface + 4 * e + 4)
        return String(CharArray(b - a) { words.getChar(offSurfaceText + 2 * (a + it)) })
    }

    /** Compares stored reading [r] with s[from, to). With [prefix], a reading that starts with it counts as equal. */
    private fun compare(r: Int, s: String, from: Int, to: Int, prefix: Boolean = false): Int {
        val a = words.getInt(offReading + 4 * r); val n = words.getInt(offReading + 4 * r + 4) - a; val m = to - from
        for (i in 0 until minOf(n, m)) {
            val d = words.getChar(offReadingText + 2 * (a + i)).code - s[from + i].code
            if (d != 0) return d
        }
        return if (prefix && n >= m) 0 else n - m
    }

    /** First reading that is not before s[from, to). */
    private fun lowerBound(s: String, from: Int, to: Int): Int {
        var lo = 0; var hi = readings
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (compare(mid, s, from, to) < 0) lo = mid + 1 else hi = mid }
        return lo
    }

    private fun lattice(s: String): Array<MutableList<Node>> {
        val ends = Array(s.length + 1) { mutableListOf<Node>() }
        ends[0] += Node(0, 0, -1, 0, 0, 0, true).also { it.total = 0 }
        for (i in s.indices) {
            if (ends[i].isEmpty()) continue
            for (j in i + 1..minOf(s.length, i + MAX_WORD)) {
                val r = lowerBound(s, i, j)
                val found = r < readings && compare(r, s, i, j) == 0
                val nodes = if (found) (first(r) until first(r + 1)).map { Node(i, j, it, left(it), right(it), cost(it), false) } else emptyList()
                // Kana that no word covers stay as they are, at a price.
                val all = if (j == i + 1) nodes + Node(i, j, -1, UNKNOWN_ID, UNKNOWN_ID, UNKNOWN_COST, true) else nodes
                for (n in all) {
                    for (p in ends[i]) {
                        val t = p.total + link(p.right, n.left) + n.cost
                        if (t < n.total) { n.total = t; n.prev = p }
                    }
                    ends[j] += n
                }
            }
        }
        return ends
    }

    private fun text(n: Node, s: String) = if (n.entry < 0) s.substring(n.start, n.end) else surface(n.entry)

    private class Tail(val node: Node, val rest: Int, val next: Tail?, val estimate: Int)

    /** The [n] cheapest different spellings of all of [s]: searched backwards, with the exact forward costs as the guide. */
    private fun best(ends: Array<MutableList<Node>>, s: String, n: Int): List<List<Node>> {
        val queue = java.util.PriorityQueue<Tail>(compareBy { it.estimate })
        for (l in ends[s.length]) if (l.total < Int.MAX_VALUE) link(l.right, 0).let { queue += Tail(l, it, null, l.total + it) }
        val seen = HashSet<String>(); val out = ArrayList<List<Node>>(); var steps = 0
        while (queue.isNotEmpty() && out.size < n && steps++ < 3000) {
            val t = queue.poll()!!
            if (t.node.end == 0) {
                val nodes = generateSequence(t.next) { it.next }.map { it.node }.toList()
                if (seen.add(nodes.joinToString("") { text(it, s) })) out += nodes
                continue
            }
            for (p in ends[t.node.start]) if (p.total < Int.MAX_VALUE) {
                val rest = t.rest + t.node.cost + link(p.right, t.node.left)
                queue += Tail(p, rest, t, p.total + rest)
            }
        }
        return out
    }

    /**
     * What the candidate bar shows for [reading], best first: whole conversions, then words for its first part.
     * [learned] maps readings to what the user chose before.
     */
    fun candidates(reading: String, learned: Map<String, String> = emptyMap(), limit: Int = 40): List<Candidate> {
        val s = reading.take(MAX_READING)
        if (s.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, Candidate>()
        fun add(t: String, len: Int) { if (out.size < limit) out.putIfAbsent(t, Candidate(t, len)) }
        learned[s]?.let { add(it, s.length) }
        val ends = lattice(s)
        val paths = best(ends, s, 6)
        val best = paths.firstOrNull().orEmpty()
        paths.forEach { add(it.joinToString("") { n -> text(n, s) }, s.length) }
        val r = lowerBound(s, 0, s.length)
        if (r < readings && compare(r, s, 0, s.length) == 0) (first(r) until first(r + 1)).take(20).forEach { add(surface(it), s.length) }
        add(s, s.length); add(katakana(s), s.length)
        // Words for the first part only: a content word with the particles after it, then the word by itself.
        best.firstOrNull()?.let { head ->
            if (best.size > 1) add(text(head, s) + text(best[1], s), best[1].end)
            val h = lowerBound(s, 0, head.end)
            if (head.end < s.length && h < readings && compare(h, s, 0, head.end) == 0) (first(h) until first(h + 1)).take(12).forEach { add(surface(it), head.end) }
        }
        return out.values.toList()
    }

    /** Longer words that begin with [reading], most common first. */
    fun predict(reading: String, limit: Int = 8): List<String> {
        if (reading.length < 2 || reading.length > MAX_WORD) return emptyList()
        var r = lowerBound(reading, 0, reading.length)
        val hits = ArrayList<Int>()
        while (r < readings && hits.size < 4000 && compare(r, reading, 0, reading.length, prefix = true) == 0) {
            if (compare(r, reading, 0, reading.length) != 0) hits += first(r)
            r++
        }
        return hits.sortedBy(::cost).asSequence().map(::surface).distinct().take(limit).toList()
    }

    companion object {
        const val MAX_READING = 48
        private const val MAX_WORD = 16
        private const val UNKNOWN_ID = 1285   // a common noun
        private const val UNKNOWN_COST = 14000
        fun katakana(s: String) = s.map { if (it in 'ぁ'..'ゖ') it + 0x60 else it }.joinToString("")
    }
}
