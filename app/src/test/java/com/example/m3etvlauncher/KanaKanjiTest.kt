package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.Composer
import com.example.m3etvlauncher.core.Kana
import com.example.m3etvlauncher.core.KanaKanji
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream

class KanaKanjiTest {
    companion object {
        private fun read(n: String) = ByteBuffer.wrap(GZIPInputStream(File("src/main/assets/ime/$n.bin.gz").inputStream()).readBytes())
        val k by lazy { KanaKanji(read("words"), read("matrix")) }
    }

    @Test fun everydaySentencesConvertAtOnce() {
        for ((kana, text) in listOf("きょうはいいてんきです" to "今日はいい天気です", "わたしはがくせいです" to "私は学生です", "とうきょうえき" to "東京駅",
            "えいががみたい" to "映画が見たい", "おんがくをきく" to "音楽を聞く", "かんじへんかん" to "漢字変換", "ごはんをたべました" to "ご飯を食べました",
            "ありがとうございます" to "ありがとうございます", "らいしゅうのにちようびにともだちとあう" to "来週の日曜日に友達と会う"))
            assertEquals(text, k.candidates(kana).first().text)
    }

    @Test fun kanaIsAlwaysOfferedAndNothingCrashes() {
        for (s in listOf("ぬるぽ", "ー", "んんん", "ゔぁゔぁ", "、。", "あ".repeat(200))) {
            val c = k.candidates(s)
            assertTrue(s, c.any { it.text == s.take(KanaKanji.MAX_READING) })
            assertTrue(c.all { it.length in 1..s.length })
        }
        assertTrue(k.candidates("").isEmpty())
    }

    @Test fun learnedChoiceComesFirst() = assertEquals("端", k.candidates("はし", mapOf("はし" to "端")).first().text)

    @Test fun composing() {
        val c = Composer { k.candidates(it) }
        "にほんごを".forEach { c.type(it.toString()) }
        assertEquals(Composer.Edit("", "日本語を"), c.next())
        // Typing on keeps the conversion.
        assertEquals(Composer.Edit("日本語を", "か"), c.type("か"))
        assertEquals("が", c.change(Kana::voice)!!.composing)
        assertEquals("", c.delete()!!.composing)
        assertNull(c.delete())
    }

    @Test fun partOfTheReadingCanBeTaken() {
        val c = Composer { r -> listOf(KanaKanji.Candidate("全部", 3), KanaKanji.Candidate(r, r.length)) }
        "ぜんぶやる".forEach { c.type(it.toString()) }
        assertEquals(Composer.Edit("全部", "やる"), c.choose(0))
        assertEquals("やる", c.finish().commit)
    }

    @Test fun veryLongInputIsNeverLost() {
        val c = Composer { k.candidates(it) }; val out = StringBuilder()
        repeat(120) { out.append(c.type("あ").commit) }
        assertEquals(120, out.length + c.reading.length)
    }
}
