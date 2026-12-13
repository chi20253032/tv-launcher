package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.VoiceCommands
import com.example.m3etvlauncher.core.VoiceCommands.Command
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandsTest {
    private val apps = listOf("com.google.android.youtube.tv" to "YouTube", "com.netflix.ninja" to "Netflix", "jp.nhk.plus" to "NHKプラス", "com.amazon.amazonvideo.livingroom" to "Prime Video")

    @Test fun openApps() {
        assertEquals(Command.Open("com.google.android.youtube.tv"), VoiceCommands.parse("YouTubeを開いて", apps))
        assertEquals(Command.Open("jp.nhk.plus"), VoiceCommands.parse("NHKプラスを起動", apps))
        assertEquals(Command.Open("com.amazon.amazonvideo.livingroom"), VoiceCommands.parse("prime video 開いて", apps))
        assertEquals(Command.Open("com.google.android.youtube.tv"), VoiceCommands.parse("ｙｏｕｔｕｂｅをつけて", apps))
    }

    @Test fun searchInApp() {
        assertEquals(Command.SearchIn("com.netflix.ninja", "鬼滅の刃"), VoiceCommands.parse("Netflixで鬼滅の刃を検索", apps))
        assertEquals(Command.SearchIn("com.google.android.youtube.tv", "猫"), VoiceCommands.parse("YouTubeで猫を探して", apps))
    }

    @Test fun plainSearchOtherwise() {
        assertEquals(Command.Search("天気"), VoiceCommands.parse("天気", apps))
        assertEquals(Command.Search("知らないアプリを開いて"), VoiceCommands.parse("知らないアプリを開いて", apps))
    }
}
