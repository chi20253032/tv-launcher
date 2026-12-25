package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import com.example.m3etvlauncher.ui.components.Icon
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

data class MenuAction(val label: String, val icon: ImageVector, val keepOpen: Boolean = false, val onClick: () -> Unit)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContextMenuDialog(title: String, actions: List<MenuAction>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    com.example.m3etvlauncher.ui.components.M3EDialog(
        modifier = Modifier.swallowHeldCenter(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                actions.forEachIndexed { i, a ->
                    val mod = Modifier.fillMaxWidth().let { if (i == 0) it.focusRequester(first) else it }
                    val content: @Composable () -> Unit = {
                        Icon(a.icon, null)
                        Text(a.label, Modifier.padding(start = 12.dp))
                    }
                    if (i == 0) {
                        Button(onClick = { a.onClick(); if (!a.keepOpen) onDismiss() }, modifier = mod, shapes = ButtonDefaults.shapes()) { content() }
                    } else {
                        FilledTonalButton(onClick = { a.onClick(); if (!a.keepOpen) onDismiss() }, modifier = mod, shapes = ButtonDefaults.shapes()) { content() }
                    }
                }
            }
        },
        confirmButton = {},
    )
    LaunchedEffect(Unit) { first.requestWhenReady() }
}
