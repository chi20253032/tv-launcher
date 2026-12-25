package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** Two-pane-ish settings page: title on the left, scrolling list on the right. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    busy: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxSize()) {
      androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < 720.dp) {
            // Phones and narrow screens: title on top, list below, clear of the system bars.
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    if (busy) LoadingIndicator(Modifier.size(40.dp))
                }
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().focusRequester(firstFocus).focusRestorer(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        } else
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            Column(Modifier.width(320.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                }
                Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (busy) LoadingIndicator(Modifier.size(64.dp))
            }
            Spacer(Modifier.width(48.dp))
            LazyColumn(
                Modifier.weight(1f).widthIn(max = 900.dp).focusRequester(firstFocus).focusRestorer(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
      }
    }
    LaunchedEffect(Unit) { firstFocus.requestWhenReady() }
}

fun LazyListScope.header(text: String) = item(key = "h_$text") {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** Focusable row; corner radius tightens and colour shifts on focus (M3E motion). */
@Composable
fun SettingRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    onLongClick: (() -> Unit)? = null,
    /** For switches: read out as on or off. */
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    var longFired by remember { androidx.compose.runtime.mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val p by animateFocus(focused)
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (focused) colors.primaryContainer else colors.surfaceContainer, label = "bg")
    val fg = if (focused) colors.onPrimaryContainer else colors.onSurface
    val rowShape = RoundedCornerShape((28 - 12 * p).dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = rowShape,
        color = bg,
        contentColor = fg,
        modifier = Modifier.fillMaxWidth().then(if (checked == null) Modifier else Modifier.semantics { role = Role.Switch; toggleableState = ToggleableState(checked) }).focusScale(p, 1.02f, rowShape).let { m ->
            if (onLongClick == null) m else m.onPreviewKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                val center = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER
                when {
                    code == android.view.KeyEvent.KEYCODE_MENU && e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp -> { onLongClick(); true }
                    center && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 -> {
                        if (!longFired) { longFired = true; onLongClick() }; true
                    }
                    center && e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp && longFired -> { longFired = false; true }
                    else -> false
                }
            }
        },
    ) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, Modifier.size(28.dp)); Spacer(Modifier.width(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                summary?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = 0.75f))
                }
            }
            trailing?.let { Box(Modifier.padding(start = 16.dp)) { it() } }
        }
    }
}

@Composable
fun SwitchRow(title: String, summary: String? = null, checked: Boolean, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    SettingRow(title, summary, icon, enabled, trailing = { Switch(checked = checked, onCheckedChange = null) }, checked = checked) { onChange(!checked) }

/** Slider row adjustable with D-pad left/right once focused. */
@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, format: (Float) -> String, onChange: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer, label = "sbg")
    Surface(shape = RoundedCornerShape(28.dp), color = bg, modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 14.dp)) {
            Row {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(format(v), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(value = v, onValueChange = { v = it }, onValueChangeFinished = { onChange(v) }, valueRange = range, steps = steps, modifier = Modifier.semantics { contentDescription = com.example.m3etvlauncher.core.tr(title) })
        }
    }
}

@Composable
fun <T> ChoiceDialog(title: String, options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    com.example.m3etvlauncher.ui.components.M3EDialog(
        modifier = Modifier.swallowHeldCenter(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(options.size) { i ->
                    val o = options[i]
                    Box(if (o == selected || (selected == null && i == 0)) Modifier.focusRequester(first) else Modifier) {
                        SettingRow(label(o), trailing = if (o == selected) ({ Icon(Icons.Rounded.Check, null) }) else null) {
                            onSelect(o); onDismiss()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
    LaunchedEffect(Unit) { first.requestWhenReady() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TextInputDialog(
    title: String, initial: String = "", label: String = "", password: Boolean = false, number: Boolean = false,
    onConfirm: (String) -> Unit, onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    com.example.m3etvlauncher.ui.components.M3EDialog(
        modifier = Modifier.swallowHeldCenter(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true,
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = when {
                    number -> KeyboardType.NumberPassword; password -> KeyboardType.Password; else -> KeyboardType.Text
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { Button(onClick = { onConfirm(text); onDismiss() }, shapes = ButtonDefaults.shapes()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
    LaunchedEffect(Unit) { focus.requestWhenReady() }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "実行", onConfirm: () -> Unit, onDismiss: () -> Unit) =
    com.example.m3etvlauncher.ui.components.M3EDialog(
        modifier = Modifier.swallowHeldCenter(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { Button(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
