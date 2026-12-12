package com.example.m3etvlauncher.service

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme

/**
 * Simple D-pad keyboard: English, hiragana (no kanji conversion), numbers/symbols.
 */
class LauncherIme : InputMethodService() {
    private val owners = ComposeOwners()

    override fun onCreate() {
        super.onCreate()
        owners.create(); owners.resume()
    }

    override fun onCreateInputView(): View {
        window?.window?.decorView?.let(owners::attach)
        return ComposeView(this).apply {
            owners.attach(this)
            setContent { LauncherTheme(ThemeSeed.Dynamic) { Keyboard(::onKey) } }
        }
    }

    override fun onEvaluateFullscreenMode() = false

    private fun onKey(k: String) {
        val ic = currentInputConnection ?: return
        when (k) {
            DEL -> ic.deleteSurroundingText(1, 0)
            ENTER -> {
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: 0
                if (action != 0 && action != EditorInfo.IME_ACTION_NONE) ic.performEditorAction(action)
                else ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            }
            SPACE -> ic.commitText(" ", 1)
            CLOSE -> requestHideSelf(0)
            else -> ic.commitText(k, 1)
        }
    }

    override fun onDestroy() { owners.destroy(); super.onDestroy() }

    companion object {
        const val DEL = "⌫"; const val ENTER = "⏎"; const val SPACE = "空白"; const val CLOSE = "閉じる"
    }
}

private enum class Mode(val label: String) { Abc("ABC"), Kana("かな"), Num("123") }

private val abcRows = listOf("1234567890", "qwertyuiop", "asdfghjkl-", "zxcvbnm.@_").map { it.map(Char::toString) }
private val numRows = listOf("1234567890", "!?#$%&*()/", "+-=:;'\"<>~", ".,@_^[]{}|").map { it.map(Char::toString) }
private val kanaRows = listOf(
    "あかさたなはまやらわ", "いきしちにひみゆりを", "うくすつぬふむよるん",
    "えけせてねへめ、れー", "おこそとのほも。ろ゛",
).map { it.map(Char::toString) }
private val smallKana = mapOf('あ' to 'ぁ', 'い' to 'ぃ', 'う' to 'ぅ', 'え' to 'ぇ', 'お' to 'ぉ', 'つ' to 'っ', 'や' to 'ゃ', 'ゆ' to 'ゅ', 'よ' to 'ょ')

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Keyboard(onKey: (String) -> Unit) {
    var mode by remember { mutableStateOf(Mode.Abc) }
    var shift by remember { mutableStateOf(false) }
    var small by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val rows = when (mode) { Mode.Abc -> abcRows; Mode.Kana -> kanaRows; Mode.Num -> numRows }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { c, key ->
                        val label = when {
                            mode == Mode.Abc && shift -> key.uppercase()
                            mode == Mode.Kana && small -> smallKana[key[0]]?.toString() ?: key
                            else -> key
                        }
                        Key(label, Modifier.let { if (r == 0 && c == 0) it.focusRequester(first) else it }) {
                            if (label == "゛") onKey("゙") else onKey(label)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mode.entries.filter { it != mode }.forEach { m -> Key(m.label, wide = 1.4f) { mode = m } }
                if (mode == Mode.Abc) Key(if (shift) "abc" else "ABC⇧", wide = 1.4f) { shift = !shift }
                if (mode == Mode.Kana) Key(if (small) "大" else "小", wide = 1f) { small = !small }
                Key(LauncherIme.SPACE, wide = 3f) { onKey(LauncherIme.SPACE) }
                Key(LauncherIme.DEL, wide = 1.4f) { onKey(LauncherIme.DEL) }
                Key(LauncherIme.ENTER, wide = 1.4f) { onKey(LauncherIme.ENTER) }
                Key(LauncherIme.CLOSE, wide = 1.6f) { onKey(LauncherIme.CLOSE) }
            }
        }
    }
    LaunchedEffect(mode) { runCatching { first.requestFocus() } }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Key(label: String, modifier: Modifier = Modifier, wide: Float = 1f, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        contentPadding = ButtonDefaults.ContentPadding,
        modifier = modifier.width((56 * wide).dp).height(52.dp),
    ) { Text(label, maxLines = 1) }
}
