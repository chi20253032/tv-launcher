package com.example.m3etvlauncher.service

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme

/**
 * D-pad keyboard: English, hiragana (no kanji conversion), numbers/symbols.
 *
 * IME windows never receive focus, so D-pad keys arrive in onKeyDown while the
 * input view is shown; we move our own selection cursor instead of relying on focus.
 */
class LauncherIme : InputMethodService() {
    private val owners = ComposeOwners()
    private var mode by mutableStateOf(KbMode.Abc)
    private var shift by mutableStateOf(false)
    private var small by mutableStateOf(false)
    private var row by mutableIntStateOf(0)
    private var col by mutableIntStateOf(0)
    /** Our own visibility flag: isInputViewShown can read false on some TVs while the keyboard is on screen. */
    @Volatile private var visible = false

    override fun onCreate() {
        super.onCreate()
        owners.create(); owners.resume()
    }

    override fun onCreateInputView(): View {
        window?.window?.decorView?.let(owners::attach)
        return ComposeView(this).apply {
            owners.attach(this)
            setContent {
                LauncherTheme(ThemeSeed.Dynamic) {
                    KeyboardView(layout(), row, col) { r, c -> row = r; col = c; press() }
                }
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) { row = 1; col = 0 }
        mode = when (info?.inputType?.and(EditorInfo.TYPE_MASK_CLASS)) {
            EditorInfo.TYPE_CLASS_NUMBER, EditorInfo.TYPE_CLASS_PHONE -> KbMode.Num
            else -> mode
        }
    }

    override fun onEvaluateFullscreenMode() = false

    // TV remotes register as hardware keyboards; the default would then hide the on-screen keyboard.
    override fun onEvaluateInputViewShown(): Boolean = true

    override fun onWindowShown() { super.onWindowShown(); visible = true }
    override fun onWindowHidden() { super.onWindowHidden(); visible = false }
    override fun onFinishInputView(finishingInput: Boolean) { super.onFinishInputView(finishingInput); visible = false }

    /** The current grid: character rows plus the special-key row. */
    private fun layout(): List<List<KbKey>> {
        val chars = when (mode) { KbMode.Abc -> abcRows; KbMode.Kana -> kanaRows; KbMode.Num -> numRows }.map { r ->
            r.map { k ->
                val label = when {
                    mode == KbMode.Abc && shift -> k.uppercase()
                    mode == KbMode.Kana && small -> smallKana[k[0]]?.toString() ?: k
                    else -> k
                }
                KbKey(label, KbAction.Text(if (label == "゛") "\u3099" else label))
            }
        }
        val special = buildList {
            KbMode.entries.filter { it != mode }.forEach { add(KbKey(it.label, KbAction.Mode(it), 1.4f)) }
            if (mode == KbMode.Abc) add(KbKey(if (shift) "abc" else "ABC⇧", KbAction.Shift, 1.4f))
            if (mode == KbMode.Kana) add(KbKey(if (small) "大" else "小", KbAction.Small, 1f))
            add(KbKey("空白", KbAction.Text(" "), 3f))
            add(KbKey("⌫", KbAction.Delete, 1.4f))
            add(KbKey("⏎", KbAction.Enter, 1.4f))
            add(KbKey("閉じる", KbAction.Close, 1.6f))
        }
        return chars + listOf(special)
    }

    private fun press() {
        val key = layout().getOrNull(row)?.getOrNull(col) ?: return
        val ic = currentInputConnection
        when (val a = key.action) {
            is KbAction.Text -> if (a.text == "\u3099") {
                // A mark joins the kana before the cursor (か + ゛ = が).
                val voiced = ic?.getTextBeforeCursor(1, 0)?.lastOrNull()?.let(com.example.m3etvlauncher.core.Kana::voice)
                if (voiced != null) { ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(voiced.toString(), 1); ic.endBatchEdit() }
            } else ic?.commitText(a.text, 1)
            KbAction.Delete -> ic?.deleteSurroundingText(1, 0)
            KbAction.Enter -> {
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: 0
                if (action != 0 && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) ic?.performEditorAction(action)
                else { ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)) }
            }
            KbAction.Close -> requestHideSelf(0)
            KbAction.Shift -> shift = !shift
            KbAction.Small -> small = !small
            is KbAction.Mode -> { mode = a.mode; row = 1.coerceAtMost(layout().lastIndex); col = 0 }
        }
    }

    /** Moves the cursor; when changing rows keeps the horizontal position proportional. */
    private fun move(dr: Int, dc: Int) {
        val grid = layout()
        if (dr != 0) {
            val from = grid[row]
            val to = (row + dr).coerceIn(0, grid.lastIndex)
            if (to != row) {
                val frac = (col + 0.5f) / from.size
                row = to
                col = (frac * grid[to].size).toInt().coerceIn(0, grid[to].lastIndex)
            }
        } else {
            col = (col + dc).coerceIn(0, grid[row].lastIndex)
        }
    }

    private fun handles(keyCode: Int) = (visible || isInputViewShown) && keyCode in setOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK,
    )

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!handles(keyCode)) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> move(-1, 0)
            KeyEvent.KEYCODE_DPAD_DOWN -> move(1, 0)
            KeyEvent.KEYCODE_DPAD_LEFT -> move(0, -1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> move(0, 1)
            KeyEvent.KEYCODE_BACK -> requestHideSelf(0)
            else -> if (event.repeatCount == 0) press()
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (handles(keyCode)) true else super.onKeyUp(keyCode, event)

    override fun onDestroy() { owners.destroy(); super.onDestroy() }
}

enum class KbMode(val label: String) { Abc("ABC"), Kana("かな"), Num("123") }

sealed interface KbAction {
    data class Text(val text: String) : KbAction
    data class Mode(val mode: KbMode) : KbAction
    data object Delete : KbAction
    data object Enter : KbAction
    data object Close : KbAction
    data object Shift : KbAction
    data object Small : KbAction
}

data class KbKey(val label: String, val action: KbAction, val weight: Float = 1f)

private val abcRows = listOf("1234567890", "qwertyuiop", "asdfghjkl-", "zxcvbnm.@_").map { it.map(Char::toString) }
private val numRows = listOf("1234567890", "!?#$%&*()/", "+-=:;'\"<>~", ".,@_^[]{}|").map { it.map(Char::toString) }
private val kanaRows = listOf(
    "あかさたなはまやらわ", "いきしちにひみゆりを", "うくすつぬふむよるん",
    "えけせてねへめ、れー", "おこそとのほも。ろ゛",
).map { it.map(Char::toString) }
private val smallKana = mapOf('あ' to 'ぁ', 'い' to 'ぃ', 'う' to 'ぅ', 'え' to 'ぇ', 'お' to 'ぉ', 'つ' to 'っ', 'や' to 'ゃ', 'ゆ' to 'ゅ', 'よ' to 'ょ')

/** Keys share the width of the window, so the keyboard fits a phone; on a wide screen they stop at the TV size. */
@Composable
internal fun KeyboardView(grid: List<List<KbKey>>, selRow: Int, selCol: Int, onTap: (Int, Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val narrow = maxWidth < 660.dp
            val gap = if (narrow) 3.dp else 6.dp
            Column(
                Modifier.padding(horizontal = if (narrow) 4.dp else 16.dp, vertical = if (narrow) 8.dp else 16.dp).widthIn(max = 640.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                grid.forEachIndexed { r, keys ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        keys.forEachIndexed { c, k -> KeyCap(k, r == selRow && c == selCol, narrow, Modifier.weight(k.weight)) { onTap(r, c) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCap(key: KbKey, selected: Boolean, narrow: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) colors.primary else colors.secondaryContainer, label = "key")
    val fg = if (selected) colors.onPrimary else colors.onSecondaryContainer
    val height = if (narrow) 48.dp else 52.dp
    val shape = RoundedCornerShape(if (selected || narrow) 12.dp else 26.dp)
    Box(
        modifier.height(height).clip(shape).background(bg).clickable(onClick = onClick).testTag("key_${key.label}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(key.label, color = fg, maxLines = 1, softWrap = false,
            style = if (narrow && key.label.length > 1) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium)
    }
}
