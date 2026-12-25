package com.example.m3etvlauncher.ui.home

import com.example.m3etvlauncher.ui.components.launchBounds
import com.example.m3etvlauncher.ui.components.pressAndReturn
import com.example.m3etvlauncher.ui.components.focusSheen
import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.graphics.shapes.Morph
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.ui.components.MorphShape
import com.example.m3etvlauncher.ui.components.animateFocus
import com.example.m3etvlauncher.ui.components.focusScale
import androidx.compose.foundation.shape.RoundedCornerShape

/** Card size multiplier chosen in settings (Prefs.cardSize). */
val LocalCardScale = androidx.compose.runtime.compositionLocalOf { 1f }

private fun Modifier.menuKey(onMenu: () -> Unit) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyUp && it.key.nativeKeyCode == KeyEvent.KEYCODE_MENU) { onMenu(); true } else false
}

/** 16:9 banner card for TV apps. Corner radius tightens & card scales on focus. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BannerCard(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, modifier0: Modifier = Modifier, onFocused: () -> Unit = {}) {
    val modifier = modifier0.then(Modifier.launchBounds(app.packageName))
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    androidx.compose.runtime.LaunchedEffect(focused) { if (focused) onFocused() }
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape((28 - 12 * p).dp)
    // One sheen sweep each time the card gains focus (skipped with calm motion).
    val sheen = remember { androidx.compose.animation.core.Animatable(0f) }
    val calm = com.example.m3etvlauncher.ui.components.LocalCalmMotion.current
    androidx.compose.runtime.LaunchedEffect(focused) { if (focused && !calm) { sheen.snapTo(0f); sheen.animateTo(1f, androidx.compose.animation.core.tween(900)) } }

    val k = LocalCardScale.current
    Column(Modifier.width(240.dp * k), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(240.dp * k, 135.dp * k)
                .pressAndReturn(app.packageName, source)
                .focusScale(p, 1.12f, shape, glow = colors.primary)
                .clip(shape)
                .focusSheen(p, sheen.value)
                .background(lerp(colors.surfaceContainerHigh, colors.primaryContainer, p))
                .border((4 * p).dp, colors.primary.copy(alpha = p), shape)
                .testTag("icon_${app.packageName}")
                .menuKey(onLongClick)
                .combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            if (app.banner != null) {
                Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Image(app.icon, app.label, Modifier.size(72.dp * k))
            }
        }
        Text(
            app.label,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface.copy(alpha = 0.6f + 0.4f * p),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Icon card for phone apps: the backdrop morphs Circle → Cookie9 on focus (M3E MaterialShapes). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IconCard(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, modifier0: Modifier = Modifier, onFocused: () -> Unit = {}) {
    val modifier = modifier0.then(Modifier.launchBounds(app.packageName))
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    androidx.compose.runtime.LaunchedEffect(focused) { if (focused) onFocused() }
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val k = LocalCardScale.current

    Column(
        modifier
            .width(140.dp * k)
            .testTag("icon_${app.packageName}")
            .menuKey(onLongClick)
            .combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(112.dp * k)
                .pressAndReturn(app.packageName, source)
                .focusScale(p, 1.15f, MorphShape(morph, p))
                .clip(MorphShape(morph, p))
                .background(lerp(colors.surfaceContainerHigh, colors.tertiaryContainer, p)),
            contentAlignment = Alignment.Center,
        ) {
            Image(app.icon, app.label, Modifier.size(64.dp * k))
        }
        Text(
            app.label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface.copy(alpha = 0.6f + 0.4f * p),
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Folder tile: up to four app icons in a 2x2 grid with the folder name below. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolderCard(name: String, apps: List<AppEntry>, modifier: Modifier = Modifier, onFocused: () -> Unit = {}, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    androidx.compose.runtime.LaunchedEffect(focused) { if (focused) onFocused() }
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val k = LocalCardScale.current
    val shape = RoundedCornerShape((28 - 12 * p).dp)
    Column(Modifier.width(240.dp * k), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(240.dp * k, 135.dp * k)
                .focusScale(p, 1.12f, shape)
                .clip(shape)
                .background(lerp(colors.surfaceContainerHigh, colors.secondaryContainer, p))
                .border((4 * p).dp, colors.primary.copy(alpha = p), shape)
                .combinedClickable(interactionSource = source, indication = null, onClick = onClick)
                .semantics { contentDescription = com.example.m3etvlauncher.core.tr("フォルダ $name") }
                .testTag("folder_$name"),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp * k)) {
                apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(44.dp * k)) }
                if (apps.isEmpty()) Text("空", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            }
        }
        Text(
            "$name（${apps.size}）", style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface.copy(alpha = 0.6f + 0.4f * p),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
        )
    }
}
