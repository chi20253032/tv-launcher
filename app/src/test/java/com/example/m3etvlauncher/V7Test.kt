package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.Automation
import com.example.m3etvlauncher.core.ClipHistory
import com.example.m3etvlauncher.core.ImeDictionary
import com.example.m3etvlauncher.core.KanaKanji
import com.example.m3etvlauncher.core.Lang
import com.example.m3etvlauncher.core.Rule
import com.example.m3etvlauncher.core.TriggerKind
import com.example.m3etvlauncher.core.remote.PictureParts
import com.example.m3etvlauncher.core.remote.webLink
import com.example.m3etvlauncher.data.Guide
import com.example.m3etvlauncher.data.GuideProgram
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.layoutNow
import com.example.m3etvlauncher.data.withLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

class V7Test {
    private fun at(day: Int, h: Int, m: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.MARCH, day, h, m) }   // 1 March 2026 is a Sunday

    @Test fun timeRulesComeDueOnceOnTheirDays() {
        val night = Rule(minute = 22 * 60); val weekend = Rule(minute = 8 * 60, days = setOf(1, 7))
        assertEquals(at(2, 22, 0).timeInMillis, Automation.nextTime(listOf(night, weekend), at(2, 9, 0)))
        assertEquals(at(3, 22, 0).timeInMillis, Automation.nextTime(listOf(night), at(2, 22, 0)))
        assertEquals(at(7, 8, 0).timeInMillis, Automation.nextTime(listOf(weekend), at(2, 9, 0)))
        assertEquals(at(8, 8, 0).timeInMillis, Automation.nextTime(listOf(Rule(minute = 480, days = setOf(1))), at(1, 9, 0)))
        assertNull(Automation.nextTime(listOf(night.copy(enabled = false), night.copy(on = TriggerKind.App)), at(2, 9, 0)))
        fun due(a: Calendar, b: Calendar) = Automation.due(listOf(night), a.timeInMillis, b.timeInMillis).size
        assertEquals(1, due(at(2, 21, 59), at(2, 22, 0))); assertEquals(0, due(at(2, 22, 0), at(2, 22, 5))); assertEquals(0, due(at(2, 21, 0), at(2, 21, 59)))
    }

    @Test fun noRuleExistsUntilTheUserMakesOne() { assertTrue(Prefs().rules.isEmpty()); assertFalse(com.example.m3etvlauncher.core.remote.RemoteStore.Data().showNotes) }

    @Test fun guideRowsFillTheWindowWithoutOverlap() {
        fun p(t: String, a: Long, b: Long) = GuideProgram(t, "", a, b)
        val l = Guide.tidy(listOf(p("b", 50, 80), p("a", 0, 30), p("b2", 60, 90), p("old", -20, 0), p("late", 100, 120), p("bad", 20, 10)), 10, 100)
        assertEquals(listOf("a", "b", "b2"), l.map { it.title })
        val c = Guide.cells(l, 10, 100)
        assertEquals(listOf("a", null, "b", "b2", null), c.map { it.first?.title })
        assertEquals(10L, c.first().second); assertEquals(100L, c.last().third)
        c.zipWithNext().forEach { (x, y) -> assertEquals(x.third, y.second) }
    }

    @Test fun onlyWebLinksAreTaken() {
        assertEquals("https://youtu.be/abc?t=1", webLink("見て https://youtu.be/abc?t=1 すごい"))
        assertNull(webLink("file:///sdcard/x")); assertNull(webLink("intent://a#Intent;end")); assertNull(webLink("javascript:alert(1)"))
        assertEquals("https://a.example/x", webLink("https://a.example/x'; reboot"))
    }

    @Test fun picturePartsAreLimited() {
        val p = PictureParts(10)
        assertFalse(p.add(ByteArray(1))); p.begin(); assertTrue(p.add(ByteArray(6))); assertFalse(p.add(ByteArray(6))); assertNull(p.end())
        p.begin(); p.add(byteArrayOf(1, 2)); p.add(byteArrayOf(3)); assertEquals(listOf<Byte>(1, 2, 3), p.end()!!.toList())
    }

    @Test fun ownWordsComeFirst() {
        val own = listOf(ImeDictionary.UserWord("おとなし", "音無"))
        val dict = listOf(KanaKanji.Candidate("大人し", 4))
        assertEquals("音無", ImeDictionary.mix("おとなし", own, dict).first().text)
        assertEquals("音無は", ImeDictionary.mix("おとなしは", own, dict).first().text)
        assertEquals(dict, ImeDictionary.mix("あめ", own, dict))
        assertEquals("おとなし", ImeDictionary.hiragana("オトナシ"))
    }

    @Test fun copiedTextExpiresAndSecretsAreNeverKept() {
        var t = 0L; val h = ClipHistory { t }
        h.add("a", false); h.add("password", true); h.add("b", false); h.add("a", false)
        assertEquals(listOf("a", "b"), h.list())
        t = ClipHistory.KEEP_MS + 1; assertEquals(emptyList<String>(), h.list())
        repeat(50) { h.add("$it", false) }; assertEquals(ClipHistory.MAX, h.list().size)
        h.clear(); assertTrue(h.list().isEmpty())
    }

    /** Android 12 reports a change each time the clipboard is read: that must not lead to reading again. */
    @Test fun readingTheClipboardDoesNotLoop() {
        var t = 10_000L; val h = ClipHistory { t }
        assertTrue(h.changed(false)); assertTrue(h.isNew(5)); assertFalse(h.isNew(5)); assertTrue(h.isNew(6))
        var reads = 0
        // What the device does: every reading is answered by another report 5 ms later, for ten seconds.
        val f = ClipHistory::class.java.getDeclaredField("readAt").apply { isAccessible = true }
        repeat(2_000) { if (h.changed(false)) { reads++; f.setLong(h, t) }; t += 5 }
        assertTrue("read $reads times", reads <= 7)
    }

    @Test fun savedLayoutBringsTheHomeBack() {
        val a = Prefs().let { p -> p.copy(phoneDock = listOf("x"), profiles = p.profiles.map { it.copy(favorites = listOf("a", "b")) }) }
        val saved = a.layoutNow("仕事")
        val b = a.withLayout(com.example.m3etvlauncher.data.PhoneLayout(name = "空"))
        assertTrue(b.profile.favorites.isEmpty() && b.phoneDock.isEmpty())
        assertEquals(listOf("a", "b"), b.withLayout(saved).profile.favorites); assertEquals(listOf("x"), b.withLayout(saved).phoneDock)
    }

    private val table by lazy { Lang.Table(File("src/main/assets/en.txt").readLines()) }

    @Test fun englishIsPutTogether() {
        assertEquals("Settings", table["設定"]); assertEquals("5 min", table["5 分"]); assertEquals("Netflix", table["Netflix"])
        assertEquals("Delete \"Game \$1\"?", table["「Game \$1」を削除しますか？"])
        assertEquals("Mon, Tue", table["月・火"])
        assertEquals("Change the volume: 30%, Turn the screen off", table["音量を変える: 30%、画面を消す"])
        assertEquals("8:00 (Weekdays) → Change the volume: 60%", table["8:00（平日）→ 音量を変える: 60%"])
        assertEquals("知らない言葉", table["知らない言葉"])
    }

    /** Every Japanese text in the source has an English line, so a new one can't be forgotten. */
    @Test fun everyTextHasEnglish() {
        val keys = File("src/main/assets/en.txt").readLines().map { it.substringBefore('\t').replace("\\n", "\n") }.toSet()
        // Characters to type, words to listen for, and language names stay as they are.
        val skipFiles = setOf("Kana.kt", "KanaKanji.kt", "VoiceCommands.kt", "KeyboardViews.kt", "ImeDictionary.kt", "Composer.kt")
        val jp = Regex("[ぁ-んァ-ヶ一-龠]")
        val missing = File("src/main/java").walk().filter { it.extension == "kt" && it.name !in skipFiles }.flatMap { f -> SourceText.strings(f.readText()).map { f.name to it } }
            .filter { (_, s) -> jp.containsMatchIn(s) && s !in keys && s !in KEPT }.distinct().toList()
        assertTrue("no English for:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    private val KEPT = setOf("日本語", "简体中文", "繁體中文", "あかさたなはまやらわ", "いきしちにひみゆりを", "うくすつぬふむよるん", "えけせてねへめ、れー", "おこそとのほも。ろ゛",
        "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん", """^\s*(-?\d+(?:\.\d+)?)\s*([^\d\s]+?)\s*(?:to|in|→|->|は|を|から)?\s*([^\d\s]+?)\s*(?:に|で|へ)?\s*$""")
}

/** Reads the string literals of Kotlin source; "{}" stands for each value put in. */
object SourceText {
    fun strings(s: String): List<String> {
        val out = mutableListOf<String>(); var i = 0
        fun string(): String {
            val raw = s.startsWith("\"\"\"", i); i += if (raw) 3 else 1
            val b = StringBuilder()
            while (i < s.length) {
                if (raw && s.startsWith("\"\"\"", i)) { i += 3; return b.toString() }
                if (!raw && s[i] == '"') { i++; return b.toString() }
                if (!raw && s[i] == '\\') {
                    val c = s[i + 1]
                    if (c == 'u') { b.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 6 } else { b.append(when (c) { 'n' -> '\n'; 't' -> '\t'; else -> c }); i += 2 }
                } else if (s[i] == '$' && s.getOrNull(i + 1) == '{') {
                    var d = 1; i += 2
                    while (d > 0) when (s[i]) { '"' -> out += string(); '{' -> { d++; i++ }; '}' -> { d--; i++ }; else -> i++ }
                    b.append("{}")
                } else if (s[i] == '$' && s.getOrNull(i + 1)?.let { it.isLetter() || it == '_' } == true) {
                    i++; while (i < s.length && (s[i].isLetterOrDigit() && s[i] < '\u0080' || s[i] == '_')) i++
                    b.append("{}")
                } else { b.append(s[i]); i++ }
            }
            return b.toString()
        }
        while (i < s.length) when {
            s.startsWith("//", i) -> i = s.indexOf('\n', i).let { if (it < 0) s.length else it }
            s.startsWith("/*", i) -> i = s.indexOf("*/", i) + 2
            s[i] == '\'' -> i = if (s[i + 1] == '\\') s.indexOf('\'', i + 3) + 1 else i + 3
            s[i] == '"' -> out += string()
            else -> i++
        }
        return out
    }
}
