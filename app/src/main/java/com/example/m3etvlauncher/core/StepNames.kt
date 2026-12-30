package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.MacroStep
import com.example.m3etvlauncher.data.StepKind

/** Names people know for remote buttons. */
object StepNames {
    val KEYS: List<Pair<Int, String>> = listOf(19 to "上", 20 to "下", 21 to "左", 22 to "右", 23 to "決定", 4 to "戻る", 3 to "ホーム", 82 to "メニュー", 24 to "音量を上げる", 25 to "音量を下げる", 164 to "ミュート",
        85 to "再生・一時停止", 89 to "巻き戻し", 90 to "早送り", 87 to "次へ", 88 to "前へ", 172 to "番組表", 175 to "字幕", 176 to "設定", 178 to "入力切替", 84 to "検索", 166 to "チャンネル＋", 167 to "チャンネル－",
        183 to "赤ボタン", 184 to "緑ボタン", 185 to "黄ボタン", 186 to "青ボタン", 165 to "番組情報", 170 to "テレビ", 126 to "再生", 127 to "一時停止", 86 to "停止", 130 to "録画", 222 to "音声切替", 219 to "アシスタント", 231 to "音声") + (0..9).map { (7 + it) to "数字 $it" }

    fun key(code: Int, id: String): String = KEYS.firstOrNull { it.first == code }?.second ?: "ボタン ${id.drop(1)}"

    fun step(s: MacroStep, apps: Map<String, String>): String = when (s.kind) {
        StepKind.Key -> "「${s.value.toIntOrNull()?.let { key(it, "k$it") } ?: s.value}」を押す"
        StepKind.Wait -> "${(s.value.toLongOrNull() ?: 0) / 100 / 10f} 秒待つ"
        StepKind.Action -> KeyAction.entries.firstOrNull { it.name == s.value }?.label ?: s.value
        StepKind.App -> "「${apps[s.value] ?: s.value}」を開く"
        StepKind.Smart -> "機器: ${SmartHome.entities.value.firstOrNull { it.id == s.value }?.name ?: s.value}"
    }
}
