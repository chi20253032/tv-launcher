package com.example.m3etvlauncher.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.ImeDictionary
import com.example.m3etvlauncher.ui.components.ConfirmDialog
import com.example.m3etvlauncher.ui.components.SettingRow
import com.example.m3etvlauncher.ui.components.SettingsPage
import com.example.m3etvlauncher.ui.components.TextInputDialog
import com.example.m3etvlauncher.ui.components.header

/** Words added by hand; the keyboard offers them first for their reading. */
@Composable
fun UserWordsScreen(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    var words by remember { mutableStateOf(ImeDictionary.userWords(ctx)) }
    var word by remember { mutableStateOf<String?>(null) }
    var step by remember { mutableStateOf(0) }
    var drop by remember { mutableStateOf<ImeDictionary.UserWord?>(null) }
    SettingsPage("単語の登録", onBack = { vm.back() }, subtitle = "読みを打つと最初の候補に出ます。この端末の中だけに保存します") {
        item { SettingRow("単語を追加", icon = Icons.Rounded.Add, trailing = null) { step = 1 } }
        if (words.isNotEmpty()) header("登録した単語")
        words.forEach { w -> item(key = w.reading + "/" + w.text) { SettingRow(w.text, w.reading + " ・ 押すと削除", Icons.Rounded.Delete, trailing = null) { drop = w } } }
    }
    if (step == 1) TextInputDialog("単語", label = "変換後の文字（例: 音無）", onConfirm = { word = it.trim(); step = 2 }, onDismiss = { if (step == 1) step = 0 })
    if (step == 2) TextInputDialog("「$word」の読み", label = "ひらがなで（例: おとなし）", onConfirm = { r ->
        if (!ImeDictionary.addWord(ctx, r, word.orEmpty())) vm.runShell { "登録できませんでした。読みはひらがな 20 文字までです" }
        words = ImeDictionary.userWords(ctx)
    }, onDismiss = { step = 0; word = null })
    drop?.let { w -> ConfirmDialog("この単語を削除しますか？", w.text, "削除", onConfirm = { ImeDictionary.removeWord(ctx, w); words = ImeDictionary.userWords(ctx) }, onDismiss = { drop = null }) }
}
