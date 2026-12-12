package com.example.m3etvlauncher.ui.home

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
import androidx.compose.material3.Text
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
import androidx.graphics.shapes.Morph
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.ui.components.MorphShape
import com.example.m3etvlauncher.ui.components.animateFocus
import com.example.m3etvlauncher.ui.components.focusScale
import androidx.compose.foundation.shape.RoundedCornerShape

private fun Modifier.menuKey(onMenu: () -> Unit) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyUp && it.key.nativeKeyCode == KeyEvent.KEYCODE_MENU) { onMenu(); true } else false
}

/** 16:9 banner card for TV apps. Corner radius tightens & card scales on focus. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BannerCard(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, onFocused: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    androidx.compose.runtime.LaunchedEffect(focused) { android.util.Log.d("M3E", "card ${app.packageName} focused=$focused"); if (focused) onFocused() }
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape((28 - 12 * p).dp)

    Column(Modifier.width(240.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .size(240.dp, 135.dp)
                .focusScale(p, 1.12f)
                .clip(shape)
                .background(lerp(colors.surfaceContainerHigh, colors.primaryContainer, p))
                .border((4 * p).dp, colors.primary.copy(alpha = p), shape)
                .menuKey(onLongClick)
                .combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            if (app.banner != null) {
                Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Image(app.icon, app.label, Modifier.size(72.dp))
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
fun IconCard(app: AppEntry, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, onFocused: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    androidx.compose.runtime.LaunchedEffect(focused) { android.util.Log.d("M3E", "card ${app.packageName} focused=$focused"); if (focused) onFocused() }
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

    Column(
        modifier
            .width(140.dp)
            .menuKey(onLongClick)
            .combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(112.dp)
                .focusScale(p, 1.15f)
                .clip(MorphShape(morph, p))
                .background(lerp(colors.surfaceContainerHigh, colors.tertiaryContainer, p)),
            contentAlignment = Alignment.Center,
        ) {
            Image(app.icon, app.label, Modifier.size(64.dp))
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
