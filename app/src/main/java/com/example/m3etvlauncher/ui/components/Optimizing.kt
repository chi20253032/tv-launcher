package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.m3etvlauncher.core.FullCompile

/** Covers the screen while the app is compiled to machine code after an update. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OptimizingOverlay() {
    val p by FullCompile.progress.collectAsStateWithLifecycle()
    val v = p ?: return
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Column(
        Modifier.fillMaxSize().zIndex(100f).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .focusRequester(fr).focusable().onPreviewKeyEvent { true }.testTag("optimizing"),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("アップデート後の最適化中", style = MaterialTheme.typography.headlineMedium)
        Text("${(v * 100).toInt()} %", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        LinearWavyProgressIndicator(progress = { v }, modifier = Modifier.width(360.dp))
        Text("アプリ全体を機械語にしています。終わると自動で再起動します。", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
