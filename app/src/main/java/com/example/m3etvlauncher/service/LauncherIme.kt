package com.example.m3etvlauncher.service

import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.example.m3etvlauncher.core.ClipHistory
import com.example.m3etvlauncher.core.Composer
import com.example.m3etvlauncher.core.DeviceKind
import com.example.m3etvlauncher.core.ImeDictionary
import com.example.m3etvlauncher.core.Kana
import com.example.m3etvlauncher.core.KanaKanji
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.ui.theme.LauncherTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import com.example.m3etvlauncher.core.remote.TvField
import com.example.m3etvlauncher.core.remote.TvNow
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The M3E keyboard: English, kana with kanji conversion, numbers and symbols.
 * A grid for the D-pad. (Phones had a flick version until 8.0.)
 *
 * IME windows never receive focus, so D-pad keys arrive in onKeyDown while the
 * input view is shown; we move our own selection cursor instead of relying on focus.
 */
class LauncherIme : InputMethodService() {
    private val owners = ComposeOwners()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mode by mutableStateOf(KbMode.Abc)
    private var shift by mutableStateOf(false)
    private var small by mutableStateOf(false)
    /** Row -1 is the candidate bar. */
    private var row by mutableIntStateOf(0)
    private var col by mutableIntStateOf(0)
    /** What the candidate bar shows: conversions, then predicted longer words. */
    private var bar by mutableStateOf<List<String>>(emptyList())
    private var barWords = 0
    private var composing by mutableStateOf(false)
    private var secret = false
    private var regionSeen = false
    private var lookup: Job? = null
    private val composer = Composer { r -> ImeDictionary.converter?.candidates(r, ImeDictionary.learned(this))?.let { ImeDictionary.mix(r, ImeDictionary.userWords(this), it) } ?: listOf(KanaKanji.Candidate(r, r.length), KanaKanji.Candidate(KanaKanji.katakana(r), r.length)) }
    /** Our own visibility flag: isInputViewShown can read false on some TVs while the keyboard is on screen. */
    @Volatile private var visible = false

    override fun onCreate() {
        super.onCreate()
        owners.create(); owners.resume(); current = this
        scope.launch(Dispatchers.IO) { ImeDictionary.load(this@LauncherIme) }
        getSystemService(android.content.ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipChanged)
    }

    override fun onCreateInputView(): View {
        window?.window?.decorView?.let(owners::attach)
        return ComposeView(this).apply {
            owners.attach(this)
            setContent {
                LauncherTheme(ThemeSeed.Dynamic) {
                    KeyboardView(layout(), row, col, bar, onCandidate = ::pickCandidate) { r, c -> row = r; col = c; press() }
                }
            }
        }
    }

    private val clips = ClipHistory()
    private var clipList by mutableStateOf<List<String>>(emptyList())
    private val clipChanged = android.content.ClipboardManager.OnPrimaryClipChangedListener {
        if (!clips.reported()) stopClips()
        else if (keepClips()) { clips.take(this, secret); clipList = clips.list() }
    }
    private fun stopClips() {
        val cm = getSystemService(android.content.ClipboardManager::class.java) ?: return
        cm.removePrimaryClipChangedListener(clipChanged)
        // Says whether it was the emulator's shared clipboard; never what was copied.
        android.util.Log.w("M3E", "clipboard reports without end, not listening; emulator=${runCatching { cm.primaryClipDescription?.label == "host clipboard" }.getOrNull()}")
    }
    private fun keepClips() = getSharedPreferences("ime", MODE_PRIVATE).getBoolean("clips", true).also { if (!it) clips.clear() }
    /** Which page of emoji the TV grid shows. */
    private var emojiPage by mutableIntStateOf(0)

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        composer.reset(); refresh()
        val type = info?.inputType ?: 0
        val variation = type and InputType.TYPE_MASK_VARIATION
        secret = when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) { row = 1; col = 0 }
        tellPhone()
        mode = when (info?.inputType?.and(InputType.TYPE_MASK_CLASS)) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE -> KbMode.Num
            else -> if (secret || mode == KbMode.Emoji || mode == KbMode.Clip) KbMode.Abc else mode
        }
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        telling?.cancel(); telling = scope.launch { kotlinx.coroutines.delay(120); tellPhone() }
        if (!composer.active) return
        if (candidatesStart >= 0) regionSeen = true
        // The cursor was moved away, or the app dropped the underlined text: what was typed stays as it is.
        if ((candidatesStart >= 0 && (newSelStart < candidatesStart || newSelStart > candidatesEnd)) || (candidatesStart < 0 && regionSeen)) {
            currentInputConnection?.finishComposingText(); composer.reset(); refresh()
        }
    }

    override fun onEvaluateFullscreenMode() = false

    // TV remotes register as hardware keyboards; the default would then hide the on-screen keyboard.
    override fun onEvaluateInputViewShown(): Boolean = true

    override fun onWindowShown() { super.onWindowShown(); visible = true }
    override fun onWindowHidden() { super.onWindowHidden(); visible = false }
    override fun onFinishInputView(finishingInput: Boolean) {
        currentInputConnection?.finishComposingText(); composer.reset(); refresh()
        super.onFinishInputView(finishingInput); visible = false
        telling?.cancel(); TvNow.field(TvField())
    }

    /** The current grid: character rows plus the special-key row. */
    private fun layout(): List<List<KbKey>> {
        val chars = when (mode) { KbMode.Abc -> abcRows; KbMode.Kana -> kanaRows; KbMode.Num -> numRows
            KbMode.Emoji -> Emoji.all.chunked(40).let { it[emojiPage.coerceIn(0, it.lastIndex)] }.chunked(10)
            KbMode.Clip -> clipList.take(8).map { listOf(it) }.ifEmpty { listOf(listOf("")) }
        }.map { r ->
            r.map { k ->
                when {
                    k == "゛" -> KbKey(k, KbAction.Voice)
                    mode == KbMode.Clip -> KbKey(k.replace('\n', ' ').take(60).ifEmpty { "コピーしたものはありません" }, KbAction.Text(k))
                    mode == KbMode.Abc && shift -> KbKey(k.uppercase(), KbAction.Text(k.uppercase()))
                    mode == KbMode.Kana && small -> (smallKana[k[0]]?.toString() ?: k).let { KbKey(it, KbAction.Text(it)) }
                    else -> KbKey(k, KbAction.Text(k))
                }
            }
        }
        val special = buildList {
            KbMode.entries.filter { it != mode }.forEach { add(KbKey(it.label, KbAction.Mode(it), 1.4f)) }
            if (mode == KbMode.Abc) add(KbKey(if (shift) "abc" else "ABC⇧", KbAction.Shift, 1.4f))
            if (mode == KbMode.Emoji) add(KbKey("次の絵文字", KbAction.EmojiNext, 2f))
            if (mode == KbMode.Clip && clipList.isNotEmpty()) add(KbKey("履歴を消す", KbAction.ClipClear, 2f))
            if (mode == KbMode.Kana) add(KbKey(if (small) "大" else "小", KbAction.Small, 1f))
            add(KbKey(if (composing) "変換" else "空白", KbAction.Space, 3f))
            add(KbKey("⌫", KbAction.Delete, 1.4f))
            add(KbKey(if (composing) "確定" else "⏎", KbAction.Enter, 1.4f))
            add(KbKey("閉じる", KbAction.Close, 1.6f))
        }
        return chars + listOf(special)
    }

    private fun press() {
        if (row < 0) { pickCandidate(col); return }
        act(layout().getOrNull(row)?.getOrNull(col)?.action ?: return)
    }

    private fun apply(e: Composer.Edit) {
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        if (e.commit.isNotEmpty()) { ic.commitText(e.commit, 1); regionSeen = false }
        if (e.composing.isNotEmpty() || e.commit.isEmpty()) ic.setComposingText(e.composing, 1)
        ic.endBatchEdit()
        refresh()
    }

    /** Works the candidates out in the background; a newer keystroke replaces an older lookup. */
    private fun refresh() {
        composing = composer.active
        lookup?.cancel()
        if (!composer.active) { bar = emptyList(); barWords = 0; regionSeen = false; if (row < 0) { row = 0; col = 0 }; return }
        if (composer.picked >= 0) return   // 変換 walks along the bar that is already there
        val reading = composer.reading
        lookup = scope.launch {
            val (words, more) = withContext(Dispatchers.Default) {
                val c = ImeDictionary.load(this@LauncherIme) ?: return@withContext emptyList<KanaKanji.Candidate>() to emptyList<String>()
                ImeDictionary.mix(reading, ImeDictionary.userWords(this@LauncherIme), c.candidates(reading, ImeDictionary.learned(this@LauncherIme))) to
                    (ImeDictionary.userWords(this@LauncherIme).filter { it.reading.startsWith(reading) && it.reading != reading }.map { it.text } + c.predict(reading)).distinct()
            }
            if (composer.reading != reading) return@launch
            if (words.isNotEmpty()) composer.offer(reading, words)
            val list = composer.candidates().map { it.text }
            barWords = list.size; bar = list + more.filter { it !in list }
            if (row < 0) col = 0
        }
    }

    private fun pickCandidate(i: Int) {
        if (!composer.active) return
        val reading = composer.reading
        if (i < barWords) {
            val c = composer.candidates().getOrNull(i) ?: return
            learn(reading.take(c.length), c.text)
            apply(composer.choose(i))
        } else apply(composer.replace(bar.getOrNull(i) ?: return))
    }

    private fun learn(reading: String, text: String) {
        val noLearning = (currentInputEditorInfo?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        if (secret || noLearning || reading == text || text.isEmpty()) return
        scope.launch(Dispatchers.IO) { ImeDictionary.learn(this@LauncherIme, reading, text) }
    }

    private fun act(a: KbAction) {
        val ic = currentInputConnection
        when (a) {
            is KbAction.Text -> if (mode == KbMode.Kana && !secret) apply(composer.type(a.text)) else { finishTyping(); ic?.commitText(a.text, 1) }
            KbAction.EmojiNext -> { emojiPage = (emojiPage + 1) % ((Emoji.all.size + 39) / 40) }
            KbAction.ClipClear -> { clips.clear(); clipList = emptyList(); row = 0; col = 0 }
            KbAction.Voice -> mark(Kana::voice)
            KbAction.Space -> if (composer.active) apply(composer.next()) else ic?.commitText(if (mode == KbMode.Kana) "　" else " ", 1)
            KbAction.Delete -> composer.delete()?.let(::apply) ?: run {
                // A selection is removed whole; otherwise the character before the cursor (emoji are two units).
                if (!ic?.getSelectedText(0).isNullOrEmpty()) ic?.commitText("", 1) else ic?.deleteSurroundingTextInCodePoints(1, 0)
            }
            KbAction.Enter -> if (composer.active) finishTyping() else enter()
            KbAction.Close -> requestHideSelf(0)
            KbAction.Shift -> shift = !shift
            KbAction.Small -> small = !small
            is KbAction.Mode -> { finishTyping(); if (a.mode == KbMode.Clip) { if (keepClips()) clips.take(this, secret); clipList = clips.list() }; mode = a.mode; row = if (mode == KbMode.Clip) 0 else 1.coerceAtMost(layout().lastIndex); col = 0 }
        }
    }

    private fun mark(f: (Char) -> Char?) {
        composer.change(f)?.let { apply(it); return }
        val ic = currentInputConnection ?: return
        val c = ic.getTextBeforeCursor(1, 0)?.lastOrNull()?.let(f) ?: return
        ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(c.toString(), 1); ic.endBatchEdit()
    }

    private fun finishTyping() {
        if (!composer.active) return
        val reading = composer.reading; val picked = composer.candidates().getOrNull(composer.picked)
        if (picked != null) learn(reading.take(picked.length), picked.text)
        apply(composer.finish())
    }

    private fun enter() {
        val ic = currentInputConnection ?: return
        val options = currentInputEditorInfo?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0 && action != 0 && action != EditorInfo.IME_ACTION_NONE) ic.performEditorAction(action)
        else { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)) }
    }

    /** Moves the cursor; when changing rows keeps the horizontal position proportional. */
    private fun move(dr: Int, dc: Int) {
        val grid = layout()
        if (row < 0) {
            if (dr > 0) { row = 0; col = 0 } else col = (col + dc).coerceIn(0, bar.lastIndex.coerceAtLeast(0))
            return
        }
        if (dr != 0) {
            if (dr < 0 && row == 0 && bar.isNotEmpty()) { row = -1; col = 0; return }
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
            // Holding OK on ⌫ keeps deleting.
            else -> if (event.repeatCount == 0 || layout().getOrNull(row)?.getOrNull(col)?.action == KbAction.Delete) press()
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (handles(keyCode)) true else super.onKeyUp(keyCode, event)

    /** Text from the phone remote. False when no text field is open with this keyboard. */
    fun typeFromRemote(text: String): Boolean {
        if (!visible) return false
        val ic = currentInputConnection ?: return false
        finishTyping()
        return ic.commitText(text, 1)
    }

    private var telling: Job? = null
    /** Lets a connected phone open its own keyboard for this field. A password's text stays here. */
    private fun tellPhone() {
        val t = if (secret) "" else currentInputConnection?.getExtractedText(android.view.inputmethod.ExtractedTextRequest().apply { hintMaxChars = MAX_FIELD }, 0)?.text?.toString().orEmpty()
        TvNow.field(TvField(true, t.take(MAX_FIELD), currentInputEditorInfo?.hintText?.toString().orEmpty().take(100), secret))
    }

    /** Makes the field hold exactly [text], as edited on the phone. */
    fun setFromRemote(text: String): Boolean {
        if (!visible) return false
        val ic = currentInputConnection ?: return false
        finishTyping()
        ic.beginBatchEdit()
        // Selected text would stay behind, so the cursor goes to the end first.
        val old = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)?.text?.length ?: 0
        ic.setSelection(old, old); ic.deleteSurroundingText(old, 0)
        val ok = ic.commitText(text, 1); ic.endBatchEdit()
        return ok
    }
    fun doneFromRemote(): Boolean { if (!visible) return false; finishTyping(); enter(); return true }

    companion object { private const val MAX_FIELD = 5_000; @Volatile var current: LauncherIme? = null; private set }

    override fun onDestroy() { if (current === this) current = null; getSystemService(android.content.ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipChanged); scope.cancel(); owners.destroy(); super.onDestroy() }
}

enum class KbMode(val label: String) { Abc("ABC"), Kana("かな"), Num("123"), Emoji("😀"), Clip("📋") }

sealed interface KbAction {
    data class Text(val text: String) : KbAction
    data class Mode(val mode: KbMode) : KbAction
    data object Delete : KbAction
    data object Space : KbAction
    /** ゛: か → が → か. */
    data object Voice : KbAction
    data object Enter : KbAction
    data object Close : KbAction
    data object Shift : KbAction
    data object Small : KbAction
    data object EmojiNext : KbAction
    data object ClipClear : KbAction
}

data class KbKey(val label: String, val action: KbAction, val weight: Float = 1f)

private val abcRows = listOf("1234567890", "qwertyuiop", "asdfghjkl-", "zxcvbnm.@_").map { it.map(Char::toString) }
private val numRows = listOf("1234567890", "!?#$%&*()/", "+-=:;'\"<>~", ".,@_^[]{}|").map { it.map(Char::toString) }
private val kanaRows = listOf(
    "あかさたなはまやらわ", "いきしちにひみゆりを", "うくすつぬふむよるん",
    "えけせてねへめ、れー", "おこそとのほも。ろ゛",
).map { it.map(Char::toString) }
private val smallKana = mapOf('あ' to 'ぁ', 'い' to 'ぃ', 'う' to 'ぅ', 'え' to 'ぇ', 'お' to 'ぉ', 'つ' to 'っ', 'や' to 'ゃ', 'ゆ' to 'ゅ', 'よ' to 'ょ')
