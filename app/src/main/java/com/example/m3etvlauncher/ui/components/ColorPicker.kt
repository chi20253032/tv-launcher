package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.core.ColorEngine

/** Named preset seeds for the color pickers. */
val PRESET_COLORS = listOf(
    "レッド" to 0xFFE53935.toInt(), "ピンク" to 0xFFD81B60.toInt(), "パープル" to 0xFF8E24AA.toInt(), "インディゴ" to 0xFF3949AB.toInt(),
    "ブルー" to 0xFF1E88E5.toInt(), "シアン" to 0xFF00ACC1.toInt(), "ティール" to 0xFF00897B.toInt(), "グリーン" to 0xFF43A047.toInt(),
    "ライム" to 0xFFC0CA33.toInt(), "イエロー" to 0xFFFDD835.toInt(), "オレンジ" to 0xFFFB8C00.toInt(), "ブラウン" to 0xFF6D4C41.toInt(),
    "グレー" to 0xFF757575.toInt(),
)

/**
 * Pick a seed color; each row previews the scheme the seed gives (primary, container, tertiary).
 * [options] are (label, seed); a null seed means "automatic".
 */
@Composable
fun ColorPickerDialog(title: String, options: List<Pair<String, Int?>>, selected: Int?, dark: Boolean, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    com.example.m3etvlauncher.ui.components.M3EDialog(
        modifier = Modifier.swallowHeldCenter(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(options.size) { i ->
                    val (label, seed) = options[i]
                    val preview = remember(seed, dark) {
                        seed?.let { ColorEngine.roles(it, dark) }?.let { r -> listOf(r.getValue("primary"), r.getValue("primaryContainer"), r.getValue("tertiary")) }
                    }
                    val isSel = seed == selected
                    Surface(
                        onClick = { onSelect(seed); onDismiss() },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().testTag("color_$label").let { if (isSel || (selected == null && i == 0)) it.focusRequester(first) else it },
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (preview != null) preview.forEach { c ->
                                Box(Modifier.size(28.dp).background(Color(c), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                            } else Box(Modifier.size(28.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
    LaunchedEffect(Unit) { first.requestWhenReady() }
}
