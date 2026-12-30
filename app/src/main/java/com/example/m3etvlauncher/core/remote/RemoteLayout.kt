package com.example.m3etvlauncher.core.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Buttons below the direction pad; the user picks which and in what order. */
enum class PhoneButton(val label: String, val key: RemoteKey? = null, val action: String = "", val repeat: Boolean = false) {
    Back("戻る", RemoteKey.Back), Home("ホーム", RemoteKey.Home), Menu("メニュー", RemoteKey.Menu),
    VolumeDown("音量を下げる", RemoteKey.VolumeDown, repeat = true), Mute("ミュート", RemoteKey.Mute), VolumeUp("音量を上げる", RemoteKey.VolumeUp, repeat = true),
    Rewind("巻き戻し", RemoteKey.Rewind), PlayPause("再生・一時停止", RemoteKey.PlayPause), Forward("早送り", RemoteKey.Forward),
    Previous("前へ", RemoteKey.Previous), Next("次へ", RemoteKey.Next), Captions("字幕", RemoteKey.Captions),
    ChannelDown("チャンネル－", RemoteKey.ChannelDown), ChannelUp("チャンネル＋", RemoteKey.ChannelUp), Guide("番組表", action = "Guide"), Inputs("入力切替", action = "Inputs"),
    Search("検索", action = "Search"), Apps("アプリ一覧", action = "AllApps"), Quick("クイック設定", action = "QuickSettings"), Panel("サイドパネル", action = "SidePanel"), Pip("小窓", action = "Pip"),
    Off("画面オフ", RemoteKey.Sleep), On("画面オン", RemoteKey.Wake),
    Red("赤ボタン", RemoteKey.Red), Green("緑ボタン", RemoteKey.Green), Yellow("黄ボタン", RemoteKey.Yellow), Blue("青ボタン", RemoteKey.Blue),
    N1("1", RemoteKey.N1), N2("2", RemoteKey.N2), N3("3", RemoteKey.N3), N4("4", RemoteKey.N4), N5("5", RemoteKey.N5), N6("6", RemoteKey.N6), N7("7", RemoteKey.N7), N8("8", RemoteKey.N8), N9("9", RemoteKey.N9), N0("0", RemoteKey.N0);

    /** What goes to a TV; one before 8.0 knows only some of the keys. */
    fun request() = if (key != null) Request("key", key.name) else Request("action", action)

    companion object { val DEFAULT = listOf(Back, Home, Menu, VolumeDown, Mute, VolumeUp, Rewind, PlayPause, Forward) }
}

enum class PadMode(val label: String) { Arrows("方向ボタン"), Touch("タッチパッド"), Pointer("ポインター"), Game("ゲームパッド"), Screen("テレビの画面") }
enum class Hand(val label: String) { Both("中央"), Left("左手"), Right("右手") }

@Serializable data class RemoteLayout(
    val buttons: List<PhoneButton> = PhoneButton.DEFAULT,
    /** Other buttons while this app (package) is on the TV. */
    val perApp: Map<String, List<PhoneButton>> = emptyMap(),
    val mode: PadMode = PadMode.Arrows, val hand: Hand = Hand.Both, val tilt: Boolean = false,
    /** Controls in the notification and on the lock screen. */
    val notification: Boolean = false, val keepOn: Boolean = false, val autoType: Boolean = true,
    /** Apps started from here last, newest first. */
    val recent: List<String> = emptyList(),
) { fun buttonsIn(app: String) = perApp[app] ?: buttons }

object RemoteLayoutStore {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val layout = MutableStateFlow<RemoteLayout?>(null)
    private fun file(ctx: Context) = File(ctx.filesDir, "remote_layout.json")
    @Synchronized fun get(ctx: Context): RemoteLayout = layout.value ?: (runCatching { json.decodeFromString(RemoteLayout.serializer(), file(ctx).readText()) }.getOrNull() ?: RemoteLayout()).also { layout.value = it }
    @Synchronized fun update(ctx: Context, f: (RemoteLayout) -> RemoteLayout) { val n = f(get(ctx)); runCatching { file(ctx).writeText(json.encodeToString(RemoteLayout.serializer(), n)) }; layout.value = n }
}
