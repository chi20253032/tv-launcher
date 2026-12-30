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
