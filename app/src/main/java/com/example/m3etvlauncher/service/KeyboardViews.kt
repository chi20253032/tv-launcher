package com.example.m3etvlauncher.service

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The conversions for what is being typed. Keeps its height while empty, so the keys don't jump. */
@Composable
private fun CandidateBar(items: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(selected, items) { state.scrollToItem(if (selected in items.indices) selected else 0) }
    LazyRow(Modifier.fillMaxWidth().height(44.dp).testTag("candidates"), state, contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(items) { i, t ->
            val on = i == selected
            Box(Modifier.height(38.dp).clip(RoundedCornerShape(12.dp))
                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable { onPick(i) }.padding(horizontal = 14.dp).testTag("candidate_$i"), contentAlignment = Alignment.Center) {
                Text(t, maxLines = 1, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Keys share the width of the window, so the keyboard fits a phone; on a wide screen they stop at the TV size. */
@Composable
internal fun KeyboardView(grid: List<List<KbKey>>, selRow: Int, selCol: Int, candidates: List<String> = emptyList(), onCandidate: (Int) -> Unit = {}, onTap: (Int, Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val narrow = maxWidth < 660.dp
            val gap = if (narrow) 3.dp else 6.dp
            Column(
                Modifier.padding(horizontal = if (narrow) 4.dp else 16.dp, vertical = if (narrow) 8.dp else 16.dp).widthIn(max = 640.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                CandidateBar(candidates, if (selRow < 0) selCol else -1, onCandidate)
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

// ---- phone ----

/** A flick key: tap for the first character, slide left / up / right / down for the others. */
internal data class Flick(val center: String, val left: String = "", val up: String = "", val right: String = "", val down: String = "")
private val flickRows = listOf(
    listOf(Flick("あ", "い", "う", "え", "お"), Flick("か", "き", "く", "け", "こ"), Flick("さ", "し", "す", "せ", "そ")),
    listOf(Flick("た", "ち", "つ", "て", "と"), Flick("な", "に", "ぬ", "ね", "の"), Flick("は", "ひ", "ふ", "へ", "ほ")),
    listOf(Flick("ま", "み", "む", "め", "も"), Flick("や", "「", "ゆ", "」", "よ"), Flick("ら", "り", "る", "れ", "ろ")),
    listOf(null, Flick("わ", "を", "ん", "ー", "〜"), Flick("、", "。", "？", "！", "…")),
)
private val phoneAbc = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private val phoneNum = listOf("1234567890", "@#%&*-+=()", "!?\"':;/,_")

/** Touch keyboard: kana by flicking, letters and symbols on rows that share the width. */
@Composable
internal fun PhoneKeyboard(mode: KbMode, shift: Boolean, composing: Boolean, candidates: List<String>, onCandidate: (Int) -> Unit, side: Int = 0, clips: List<String> = emptyList(), onAction: (KbAction) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = when { side < 0 -> Alignment.TopStart; side > 0 -> Alignment.TopEnd; else -> Alignment.TopCenter }) {
            // On a tablet or in landscape the keys stop growing instead of spreading across the screen.
            Column(Modifier.widthIn(max = if (side == 0) 640.dp else 400.dp).fillMaxWidth(if (side == 0) 1f else 0.8f).padding(4.dp).testTag("keys"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (candidates.isEmpty()) ToolBar(onAction) else CandidateBar(candidates, -1, onCandidate)
                when (mode) {
                    KbMode.Kana -> KanaPad(composing, onAction)
                    KbMode.Emoji -> EmojiPad(onAction)
                    KbMode.Clip -> ClipPad(clips, onAction)
                    else -> Letters(mode, shift, onAction)
                }
            }
        }
    }
}

@Composable
private fun KanaPad(composing: Boolean, onAction: (KbAction) -> Unit) {
    val left = listOf("123" to KbAction.Mode(KbMode.Num), "ABC" to KbAction.Mode(KbMode.Abc), "゛" to KbAction.Voice, "閉じる" to KbAction.Close)
    val right = listOf("⌫" to KbAction.Delete, (if (composing) "変換" else "空白") to KbAction.Space, (if (composing) "確定" else "⏎") to KbAction.Enter)
    val h = 50.dp; val gap = 5.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) { left.forEach { (t, a) -> SideKey(t, a, Modifier.fillMaxWidth().height(h), onAction) } }
        Column(Modifier.weight(3.6f), verticalArrangement = Arrangement.spacedBy(gap)) {
            flickRows.forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    r.forEach { f -> if (f == null) SideKey("小゛゜", KbAction.Cycle, Modifier.weight(1f).height(h), onAction) else FlickKey(f, Modifier.weight(1f).height(h)) { onAction(KbAction.Text(it)) } }
                }
            }
        }
        // Enter is two rows high.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            right.forEachIndexed { i, (t, a) -> SideKey(t, a, Modifier.fillMaxWidth().height(if (i == 2) h * 2 + gap else h), onAction, strong = i == 2) }
        }
    }
}

@Composable
private fun Letters(mode: KbMode, shift: Boolean, onAction: (KbAction) -> Unit) {
    val h = 50.dp; val gap = 4.dp
    val rows = if (mode == KbMode.Abc) phoneAbc else phoneNum
    rows.forEachIndexed { r, line ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            val last = r == rows.lastIndex
            if (last && mode == KbMode.Abc) SideKey("⇧", KbAction.Shift, Modifier.weight(1.5f).height(h), onAction, strong = shift)
            else if (line.length < 10 && !last) Spacer(Modifier.weight(0.5f))
            line.forEach { c ->
                val t = if (shift && mode == KbMode.Abc) c.uppercase() else c.toString()
                TouchKey(t, Modifier.weight(1f).height(h), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) { onAction(KbAction.Text(t)) }
            }
            if (last) SideKey("⌫", KbAction.Delete, Modifier.weight(1.5f).height(h), onAction)
            else if (line.length < 10) Spacer(Modifier.weight(0.5f))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        listOf(KbMode.Abc, KbMode.Kana, KbMode.Num).filter { it != mode }.forEach { SideKey(it.label, KbAction.Mode(it), Modifier.weight(1.5f).height(h), onAction) }
        TouchKey(".", Modifier.weight(1f).height(h), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) { onAction(KbAction.Text(".")) }
        SideKey("空白", KbAction.Space, Modifier.weight(3.5f).height(h), onAction)
        SideKey("⏎", KbAction.Enter, Modifier.weight(1.8f).height(h), onAction, strong = true)
    }
}

@Composable
private fun SideKey(label: String, action: KbAction, modifier: Modifier, onAction: (KbAction) -> Unit, strong: Boolean = false) {
    val c = MaterialTheme.colorScheme
    TouchKey(label, modifier, if (strong) c.primary else c.secondaryContainer, if (strong) c.onPrimary else c.onSecondaryContainer, repeat = action == KbAction.Delete) { onAction(action) }
}

/** Acts on touch down like a real key; with [repeat], keeps going while held. */
@Composable
private fun TouchKey(label: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, repeat: Boolean = false, onPress: () -> Unit) {
    val press by rememberUpdatedState(onPress)
    var down by remember { mutableStateOf(false) }
    Box(
        modifier.clip(RoundedCornerShape(if (down) 18.dp else 10.dp)).background(if (down) MaterialTheme.colorScheme.primaryContainer else color)
            .semantics { contentDescription = label; onClick { press(); true } }
            .testTag("key_$label")
            .pointerInput(repeat) {
                coroutineScope {
                    val outer = this
                    detectTapGestures(onPress = {
                        down = true; press()
                        val job = if (repeat) outer.launch { delay(400); while (true) { press(); delay(55) } } else null
                        try { tryAwaitRelease() } finally { job?.cancel(); down = false }
                    })
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = content, maxLines = 1, softWrap = false, style = if (label.length > 1) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleLarge) }
}

@Composable
private fun FlickKey(f: Flick, modifier: Modifier, onText: (String) -> Unit) {
    val send by rememberUpdatedState(onText)
    var showing by remember { mutableStateOf<String?>(null) }
    val c = MaterialTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(if (showing != null) 18.dp else 10.dp)).background(if (showing != null) c.primary else c.surfaceContainerHighest)
            .semantics { contentDescription = f.center; onClick { send(f.center); true } }
            .testTag("flick_${f.center}")
            .pointerInput(f) {
                val slop = 18.dp.toPx()
                fun at(d: Offset): String = when {
                    d.getDistance() < slop -> f.center
                    kotlin.math.abs(d.x) > kotlin.math.abs(d.y) -> if (d.x < 0) f.left else f.right
                    else -> if (d.y < 0) f.up else f.down
                }.ifEmpty { f.center }
                awaitEachGesture {
                    val first = awaitFirstDown(); first.consume()
                    var text = f.center; showing = text
                    try {
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            text = at(ch.position - first.position); showing = text
                            ch.consume()
                            if (!ch.pressed) { send(text); break }
                        }
                    } finally { showing = null }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val s = showing
        if (s != null) Text(s, color = c.onPrimary, style = MaterialTheme.typography.headlineSmall)
        else {
            Text(f.center, color = c.onSurface, style = MaterialTheme.typography.titleLarge)
            // Hints for the four directions.
            val hint = MaterialTheme.typography.labelSmall; val hc = c.onSurfaceVariant.copy(alpha = 0.6f)
            if (f.center.length == 1) {
                Text(f.left, Modifier.align(Alignment.CenterStart).padding(start = 5.dp), hc, style = hint)
                Text(f.right, Modifier.align(Alignment.CenterEnd).padding(end = 5.dp), hc, style = hint)
            }
        }
    }
}

/** Shown in place of the candidates while nothing is being converted. */
@Composable
private fun ToolBar(onAction: (KbAction) -> Unit) = Row(Modifier.fillMaxWidth().height(44.dp).testTag("tools"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    listOf(Triple("😀", "絵文字", KbAction.Mode(KbMode.Emoji)), Triple("📋", "コピー履歴", KbAction.Mode(KbMode.Clip)), Triple("⇆", "片手用に寄せる", KbAction.Side)).forEach { (t, d, a) ->
        Box(Modifier.height(38.dp).clip(RoundedCornerShape(12.dp)).clickable { onAction(a) }.semantics { contentDescription = com.example.m3etvlauncher.core.tr(d) }.testTag("tool_$t").padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(t, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PadFooter(onAction: (KbAction) -> Unit, extra: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    listOf(KbMode.Abc, KbMode.Kana).forEach { SideKey(it.label, KbAction.Mode(it), Modifier.weight(1f).height(50.dp), onAction) }
    extra()
    SideKey("⌫", KbAction.Delete, Modifier.weight(1f).height(50.dp), onAction)
}

@Composable
private fun EmojiPad(onAction: (KbAction) -> Unit) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().height(160.dp).testTag("emoji")) {
        items(Emoji.all.size) { i -> val e = Emoji.all[i]
            Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onAction(KbAction.Text(e)) }, contentAlignment = Alignment.Center) { Text(e, style = MaterialTheme.typography.headlineSmall) } }
    }
    PadFooter(onAction)
}

@Composable
private fun ClipPad(clips: List<String>, onAction: (KbAction) -> Unit) {
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().height(160.dp).testTag("clips"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (clips.isEmpty()) item { Text(com.example.m3etvlauncher.core.tr("コピーしたものはありません。コピーから 1 時間だけここに残り、保存はしません"), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(clips.size) { i ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { onAction(KbAction.Text(clips[i])) }.padding(12.dp)) {
                Text(clips[i], maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    PadFooter(onAction) { if (clips.isNotEmpty()) SideKey("履歴を消す", KbAction.ClipClear, Modifier.height(50.dp).widthIn(min = 96.dp), onAction) }
}

/** Emoji every supported Android version can draw. */
internal object Emoji {
    val all: List<String> = ("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 😘 😗 😙 😚 😋 😜 😝 😛 🤑 🤗 🤓 😎 🤡 🤠 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 " +
        "😤 😠 😡 😶 😐 😑 😯 😦 😧 😮 😲 😵 😳 😱 😨 😰 😢 😥 🤤 😭 😓 😪 😴 🙄 🤔 🤥 😬 🤐 🤢 🤧 😷 🤒 🤕 😈 👿 👻 💀 👽 🤖 🎃 " +
        "👍 👎 👌 ✌ 🤞 🤘 🤙 👈 👉 👆 👇 ☝ ✋ 👋 👏 🙌 👐 🙏 🤝 💪 ❤ 💛 💚 💙 💜 🖤 💔 💕 💞 💓 💗 💖 💘 💝 ✨ ⭐ 🌟 💫 🔥 💯 " +
        "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🐤 🦆 🌸 🌹 🌻 🌷 🍀 🍁 🍂 🌲 🌈 ☀ ⛅ ☁ ☔ ❄ ⛄ ⚡ 🌙 🌊 🍎 🍊 " +
        "🍋 🍌 🍉 🍇 🍓 🍑 🍅 🌽 🍞 🧀 🍔 🍟 🍕 🍝 🍜 🍣 🍙 🍚 🍛 🍢 🍡 🍦 🍰 🎂 🍫 🍬 🍩 🍪 ☕ 🍵 🍺 🍻 🥂 🍷 ⚽ ⚾ 🏀 🎾 🎮 🎲 " +
        "🎵 🎶 🎤 🎧 🎸 🎹 🎬 📷 📺 📱 💻 ⌚ ⏰ 💡 🔋 🔍 🔑 🔒 📌 ✂ 📖 📝 ✏ 📅 ✉ 📦 🎁 🎉 🎊 🎈 🚗 🚌 🚃 🚄 ✈ 🚢 🚲 🏠 🏢 🏥 " +
        "⭕ ❌ ❗ ❓ ⚠ 🚫 ✅ ➡ ⬅ ⬆ ⬇ 🔁 🆗 🆕 🆓 🔴 🔵 ⚪ ⚫ 🏁 🎌 🇯🇵 💤 💢 💦 💨 💬 💭 👀 👑 👓 👕 👗 👟 🎩 💄 💍 💎 💰 💴").split(" ")
}
