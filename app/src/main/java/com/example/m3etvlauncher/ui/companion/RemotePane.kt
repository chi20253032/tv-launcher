package com.example.m3etvlauncher.ui.companion

import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.m3etvlauncher.core.remote.Hand
import com.example.m3etvlauncher.core.remote.PadKey
import com.example.m3etvlauncher.core.remote.PadMode
import com.example.m3etvlauncher.core.remote.PhoneButton
import com.example.m3etvlauncher.core.remote.RemoteKey
import com.example.m3etvlauncher.core.remote.RemoteLayout
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.core.remote.TvInfo
import com.example.m3etvlauncher.core.tr
import com.example.m3etvlauncher.ui.components.ChoiceDialog
import com.example.m3etvlauncher.ui.components.Icon
import com.example.m3etvlauncher.ui.components.Text
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the remote can do; a preview or test gives its own. */
class RemoteActions(
    val send: (Request) -> Unit = {}, val move: (Float, Float) -> Unit = { _, _ -> }, val type: (String) -> Unit = {}, val edit: ((RemoteLayout) -> RemoteLayout) -> Unit = {},
    val voice: () -> Unit = {}, val frame: suspend (Int, Int) -> ByteArray? = { _, _ -> null },
) { fun key(k: RemoteKey) = send(Request("key", k.name)) }

internal fun PhoneButton.icon(): ImageVector? = when (this) {
    PhoneButton.Back -> Icons.AutoMirrored.Rounded.ArrowBack; PhoneButton.Home -> Icons.Rounded.Home; PhoneButton.Menu -> Icons.Rounded.Menu
    PhoneButton.VolumeDown -> Icons.AutoMirrored.Rounded.VolumeDown; PhoneButton.Mute -> Icons.AutoMirrored.Rounded.VolumeOff; PhoneButton.VolumeUp -> Icons.AutoMirrored.Rounded.VolumeUp
    PhoneButton.Rewind -> Icons.Rounded.FastRewind; PhoneButton.PlayPause -> Icons.Rounded.PlayArrow; PhoneButton.Forward -> Icons.Rounded.FastForward
    PhoneButton.Previous -> Icons.Rounded.SkipPrevious; PhoneButton.Next -> Icons.Rounded.SkipNext; PhoneButton.Captions -> Icons.Rounded.ClosedCaption
    PhoneButton.ChannelDown -> Icons.Rounded.KeyboardArrowDown; PhoneButton.ChannelUp -> Icons.Rounded.KeyboardArrowUp
    PhoneButton.Guide -> Icons.Rounded.CalendarViewDay; PhoneButton.Inputs -> Icons.Rounded.SettingsInputHdmi; PhoneButton.Search -> Icons.Rounded.Search; PhoneButton.Apps -> Icons.Rounded.Apps
    PhoneButton.Quick -> Icons.Rounded.Tune; PhoneButton.Panel -> Icons.Rounded.ViewSidebar; PhoneButton.Pip -> Icons.Rounded.PictureInPicture
    PhoneButton.Off -> Icons.Rounded.PowerSettingsNew; PhoneButton.On -> Icons.Rounded.Tv
    else -> null
}
private fun PhoneButton.dot(): Color? = when (this) { PhoneButton.Red -> Color(0xFFE53935); PhoneButton.Green -> Color(0xFF43A047); PhoneButton.Yellow -> Color(0xFFFDD835); PhoneButton.Blue -> Color(0xFF1E88E5); else -> null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun RemotePane(info: TvInfo?, layout: RemoteLayout, act: RemoteActions, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    val across = when (layout.hand) { Hand.Both -> Alignment.CenterHorizontally; Hand.Left -> Alignment.Start; Hand.Right -> Alignment.End }
    Column(modifier.fillMaxWidth().testTag("remote"), horizontalAlignment = across, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TypeBox(info, layout.autoType, act)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadMode.entries.forEach { m -> FilterChip(layout.mode == m, { act.edit { it.copy(mode = m) } }, { Text(m.label) }, Modifier.testTag("mode_${m.name}")) }
        }
        val narrow = Modifier.widthIn(max = if (layout.hand == Hand.Both) 300.dp else 240.dp)
        AnimatedContent(layout.mode, label = "pad") { m -> when (m) {
            PadMode.Arrows -> Box(narrow.fillMaxWidth().aspectRatio(1f).clip(MaterialShapes.Cookie12Sided.toShape()).background(c.surfaceContainerHigh)) {
                val s = if (layout.hand == Hand.Both) 76.dp else 62.dp
                Key(Icons.Rounded.KeyboardArrowUp, "上", Modifier.align(Alignment.TopCenter).padding(top = 10.dp), s, Color.Transparent, repeat = true) { act.key(RemoteKey.Up) }
                Key(Icons.Rounded.KeyboardArrowDown, "下", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), s, Color.Transparent, repeat = true) { act.key(RemoteKey.Down) }
                Key(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "左", Modifier.align(Alignment.CenterStart).padding(start = 10.dp), s, Color.Transparent, repeat = true) { act.key(RemoteKey.Left) }
                Key(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "右", Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), s, Color.Transparent, repeat = true) { act.key(RemoteKey.Right) }
                Key(null, "決定", Modifier.align(Alignment.Center), if (layout.hand == Hand.Both) 96.dp else 78.dp, c.primary, MaterialShapes.Cookie9Sided.toShape()) { act.key(RemoteKey.Ok) }
            }
            PadMode.Touch -> TouchPad { act.key(it) }
            PadMode.Pointer -> PointerPad(layout, act)
            PadMode.Game -> GamePad(act)
            PadMode.Screen -> TvScreen(act)
        } }
        val list = layout.buttonsIn(info?.app.orEmpty())
        if (editing) EditButtons(info, layout, act) { editing = false }
        else if (layout.mode != PadMode.Game) FlowRow(narrow.testTag("buttons"), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEach { b -> Key(b.icon(), b.label, size = if (layout.hand == Hand.Both) 68.dp else 60.dp, color = b.dot() ?: c.secondaryContainer, repeat = b.repeat) { act.send(b.request()) } }
        }
        Row { TextButton(onClick = act.voice) { Icon(Icons.Rounded.Mic, null); Text("声で操作") }
            TextButton(onClick = { editing = !editing }, Modifier.testTag("edit_buttons")) { Text(if (editing) "並べ替えを終わる" else "ボタンを並べ替え") } }
    }
}

/** Opens by itself when a text field opens on the TV and shows what is in it. */
@Composable
private fun TypeBox(info: TvInfo?, auto: Boolean, act: RemoteActions) {
    val f = info?.field; val open = f?.open == true; val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf("") }; var mine by remember { mutableStateOf(0L) }
    // The TV's text counts, except just after typing here: an older answer must not undo a letter.
    LaunchedEffect(f?.text, open) { if (open && f?.secret == false && f.text != text) { val wait = 800 - (System.currentTimeMillis() - mine); if (wait > 0) delay(wait); text = f.text } }
    LaunchedEffect(open) { if (!open || f?.secret == true) text = ""; if (open && auto) { delay(150); runCatching { focus.requestFocus() } } }
    fun send() { if (open) { act.send(Request("field_done")) } else if (text.isNotEmpty()) { act.send(Request("text", text)); text = "" } }
    OutlinedTextField(text, { text = it; mine = System.currentTimeMillis(); if (open) act.type(it) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("remote_text"), shape = RoundedCornerShape(28.dp),
        label = { Text(if (open) f?.hint?.ifBlank { null } ?: "テレビの入力欄（そのまま映ります）" else "テレビの入力欄に送る文字") },
        visualTransformation = if (f?.secret == true) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = { IconButton(onClick = { send() }) { Icon(if (open) Icons.AutoMirrored.Rounded.KeyboardReturn else Icons.AutoMirrored.Rounded.Send, if (open) "確定" else "送る") } },
        keyboardOptions = KeyboardOptions(imeAction = if (open) ImeAction.Done else ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }, onDone = { send() }))
}

@Composable
internal fun Key(icon: ImageVector?, label: String, modifier: Modifier = Modifier, size: Dp = 60.dp, color: Color = MaterialTheme.colorScheme.secondaryContainer, shape: Shape = CircleShape, repeat: Boolean = false, onPress: () -> Unit) {
    val press by rememberUpdatedState(onPress); val haptic = LocalHapticFeedback.current; var down by remember { mutableStateOf(false) }; val c = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (down) size / 4 else size / 2, label = "corner")
    Box(modifier.size(size).clip(if (shape == CircleShape) RoundedCornerShape(corner) else shape).background(if (down) c.tertiaryContainer else color)
        .semantics { contentDescription = tr(label); onClick { press(); true } }
        .pointerInput(repeat) { coroutineScope { val outer = this
            detectTapGestures(onPress = {
                down = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); press()
                val job = if (repeat) outer.launch { delay(450); while (true) { press(); delay(140) } } else null
                try { tryAwaitRelease() } finally { job?.cancel(); down = false }
            }) } }, contentAlignment = Alignment.Center) {
        val on = androidx.compose.material3.contentColorFor(if (down) c.tertiaryContainer else color).takeIf { it != Color.Unspecified } ?: if (color == Color.Transparent) c.onSurface else if (color.luminance() > 0.4f) Color.Black else Color.White
        if (icon != null) Icon(icon, null, Modifier.size(size * 0.45f), tint = on) else Text(label, color = on, style = if (label.length <= 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelSmall)
    }
}

/** Slide to move, tap for OK. Each step of the finger is one press of an arrow. */
@Composable
internal fun TouchPad(onKey: (RemoteKey) -> Unit) {
    val send by rememberUpdatedState(onKey); val haptic = LocalHapticFeedback.current; val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(32.dp)).background(c.surfaceContainerHigh).testTag("touch_pad").semantics { contentDescription = tr("タッチパッド") }
        .pointerInput(Unit) { detectTapGestures { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(RemoteKey.Ok) } }
        .pointerInput(Unit) {
            val step = 44.dp.toPx(); var x = 0f; var y = 0f
            detectDragGestures(onDragStart = { x = 0f; y = 0f }) { ch, d ->
                ch.consume(); x += d.x; y += d.y
                fun go(k: RemoteKey) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); send(k) }
                // The stronger direction wins, and the other starts over, so a slanted slide goes straight.
                while (kotlin.math.abs(x) >= step || kotlin.math.abs(y) >= step) {
                    if (kotlin.math.abs(x) >= kotlin.math.abs(y)) { go(if (x > 0) RemoteKey.Right else RemoteKey.Left); x -= step * kotlin.math.sign(x); y = 0f }
                    else { go(if (y > 0) RemoteKey.Down else RemoteKey.Up); y -= step * kotlin.math.sign(y); x = 0f }
                }
            }
        }, contentAlignment = Alignment.Center) { Text("すべらせて移動 ・ 軽く押して決定", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
}

/** Moves a mouse-like pointer on the TV by sliding, or by tilting the phone while the pad is held. */
@Composable
private fun PointerPad(layout: RemoteLayout, act: RemoteActions) {
    val c = MaterialTheme.colorScheme; val ctx = LocalContext.current; val a by rememberUpdatedState(act)
    var held by remember { mutableStateOf(false) }
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }; val gyro = remember { sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }
    if (layout.tilt && held && gyro != null) DisposableEffect(Unit) {
        val l = object : SensorEventListener { var t = 0L
            override fun onAccuracyChanged(s: Sensor?, x: Int) = Unit
            override fun onSensorChanged(e: SensorEvent) { val dt = if (t == 0L) 0f else (e.timestamp - t) / 1e9f; t = e.timestamp
                // A trembling hand turns slowly: that is left out.
                val x = -e.values[2]; val y = -e.values[0]; if (dt in 0.0001f..0.2f && x * x + y * y > 0.0016f) a.move(x * dt * 1.4f, y * dt * 1.4f) } }
        sm.registerListener(l, gyro, SensorManager.SENSOR_DELAY_GAME); onDispose { sm.unregisterListener(l) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).aspectRatio(1.2f).clip(RoundedCornerShape(32.dp)).background(if (held) c.secondaryContainer else c.surfaceContainerHigh).testTag("pointer_pad").semantics { contentDescription = tr("ポインター") }
                .pointerInput(layout.tilt) { awaitEachGesture {
                    awaitFirstDown(); held = true; var far = 0f; val t0 = System.currentTimeMillis()
                    try { while (true) { val e = awaitPointerEvent(); val ch = e.changes.first(); if (!ch.pressed) break
                        val d = ch.position - ch.previousPosition; far += d.getDistance(); ch.consume()
                        if (!layout.tilt && d.getDistance() > 0f) a.move(d.x / size.width * 0.9f, d.y / size.width * 0.9f) } } finally { held = false }
                    if (far < 12.dp.toPx() && System.currentTimeMillis() - t0 < 250) a.send(Request("pointer", "click"))
                } }, contentAlignment = Alignment.Center) { Text(if (layout.tilt) "押さえたままスマホを傾けて動かす ・ 軽く押してクリック" else "すべらせて動かす ・ 軽く押してクリック", Modifier.padding(20.dp), color = c.onSurfaceVariant) }
            Column(Modifier.padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(Icons.Rounded.KeyboardArrowUp, "上へスクロール", repeat = true) { act.send(Request("pointer", "scroll 0.35")) }
                Key(Icons.Rounded.AdsClick, "クリック", color = c.primary) { act.send(Request("pointer", "click")) }
                Key(Icons.Rounded.KeyboardArrowDown, "下へスクロール", repeat = true) { act.send(Request("pointer", "scroll -0.35")) }
            }
        }
        if (gyro != null) FilterChip(layout.tilt, { act.edit { it.copy(tilt = !it.tilt) } }, { Text("傾けて動かす") })
        Text("タッチ操作を受け付けないテレビアプリでは、クリックが効かないことがあります", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

@Composable
private fun GamePad(act: RemoteActions) {
    val c = MaterialTheme.colorScheme
    @Composable fun P(k: PadKey, label: String, color: Color = c.secondaryContainer, size: Dp = 58.dp) {
        val a by rememberUpdatedState(act); var down by remember { mutableStateOf(false) }; val haptic = LocalHapticFeedback.current
        // Gone while held (another mode, or the app closed): the TV must not think it is still pressed.
        DisposableEffect(k) { onDispose { if (down) a.send(Request("pad", "${k.name} 0")) } }
        Box(Modifier.size(size).clip(CircleShape).background(if (down) c.tertiaryContainer else color).semantics { contentDescription = label }.testTag("pad_${k.name}").pointerInput(k) { awaitEachGesture {
            awaitFirstDown(); down = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); a.send(Request("pad", "${k.name} 1"))
            waitForUpOrCancellation(); down = false; a.send(Request("pad", "${k.name} 0")) } }, contentAlignment = Alignment.Center) { androidx.compose.material3.Text(label, color = androidx.compose.material3.contentColorFor(if (down) c.tertiaryContainer else color), style = MaterialTheme.typography.titleMedium) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { P(PadKey.L2, "L2", size = 52.dp); P(PadKey.L1, "L1", size = 52.dp) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { P(PadKey.R1, "R1", size = 52.dp); P(PadKey.R2, "R2", size = 52.dp) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(154.dp)) { Box(Modifier.align(Alignment.TopCenter)) { P(PadKey.Up, "▲", size = 52.dp) }; Box(Modifier.align(Alignment.BottomCenter)) { P(PadKey.Down, "▼", size = 52.dp) }; Box(Modifier.align(Alignment.CenterStart)) { P(PadKey.Left, "◀", size = 52.dp) }; Box(Modifier.align(Alignment.CenterEnd)) { P(PadKey.Right, "▶", size = 52.dp) } }
            Box(Modifier.size(154.dp)) { Box(Modifier.align(Alignment.TopCenter)) { P(PadKey.Y, "Y", size = 52.dp) }; Box(Modifier.align(Alignment.BottomCenter)) { P(PadKey.A, "A", c.primaryContainer, 52.dp) }; Box(Modifier.align(Alignment.CenterStart)) { P(PadKey.X, "X", size = 52.dp) }; Box(Modifier.align(Alignment.CenterEnd)) { P(PadKey.B, "B", size = 52.dp) } }
        }
        Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(16.dp)) { P(PadKey.Select, "SEL", size = 52.dp); P(PadKey.Start, "START", size = 60.dp) }
        Text("ボタンで遊ぶゲーム用です。スティックには対応していません", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
    }
}

/** The TV's screen, a few pictures a second; touching it touches the TV. */
@Composable
private fun TvScreen(act: RemoteActions) {
    val a by rememberUpdatedState(act); var img by remember { mutableStateOf<ImageBitmap?>(null) }; var none by remember { mutableStateOf(false) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(Unit) { while (true) {
        if (owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            val b = a.frame(960, 55); none = b == null
            if (b != null) img = BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() else delay(3_000)
        }
        delay(80)
    } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(Color.Black).testTag("tv_screen").semantics { contentDescription = tr("テレビの画面") }
            .pointerInput(Unit) { detectTapGestures { o -> a.send(Request("pointer", "tap ${o.x / size.width} ${o.y / size.height}")) } }
            .pointerInput(Unit) { var x0 = 0f; var y0 = 0f; var x1 = 0f; var y1 = 0f
                detectDragGestures(onDragStart = { x0 = it.x; y0 = it.y; x1 = x0; y1 = y0 }, onDragEnd = { a.send(Request("pointer", "swipe ${x0 / size.width} ${y0 / size.height} ${x1 / size.width} ${y1 / size.height}")) }) { ch, _ -> ch.consume(); x1 = ch.position.x; y1 = ch.position.y } }, contentAlignment = Alignment.Center) {
            val i = img; if (i != null) Image(i, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) else Text(if (none) "画面を受け取れません" else "読み込み中…", color = Color.White)
        }
        Text("コピー防止のかかった動画は黒く映ります。動きは 1 秒に数回です", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tap a button to pick it up, tap another place to put it there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditButtons(info: TvInfo?, layout: RemoteLayout, act: RemoteActions, onDone: () -> Unit) {
    val app = info?.app.orEmpty(); val own = app.isNotBlank() && app in layout.perApp; val list = layout.buttonsIn(app); val c = MaterialTheme.colorScheme
    var held by remember { mutableStateOf<PhoneButton?>(null) }; var add by remember { mutableStateOf(false) }
    fun save(l: List<PhoneButton>) = act.edit { if (own) it.copy(perApp = it.perApp + (app to l)) else it.copy(buttons = l) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (held == null) "動かすボタンを押してください" else "「${held!!.label}」を置く場所のボタンを押してください", color = c.primary, style = MaterialTheme.typography.titleSmall)
        if (app.isNotBlank()) FilterChip(own, { act.edit { if (own) it.copy(perApp = it.perApp - app) else it.copy(perApp = it.perApp + (app to list)) } }, { androidx.compose.material3.Text(tr("「${info?.appName}」の間だけの配置")) })
        FlowRow(Modifier.widthIn(max = 300.dp), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEach { b -> Key(b.icon(), b.label, size = 68.dp, color = if (held == b) c.primary else b.dot() ?: c.secondaryContainer) {
                val h = held; if (h == null) held = b else { if (h != b) { val at = list.indexOf(b); save(list.toMutableList().apply { remove(h); add(at.coerceAtMost(size), h) }) }; held = null } } }
        }
        Row { TextButton(onClick = { add = true }) { Text("ボタンを足す") }
            held?.let { h -> TextButton(onClick = { save(list - h); held = null }) { Text("「${h.label}」を外す") } }
            TextButton(onClick = { save(PhoneButton.DEFAULT); held = null }) { Text("初期状態に戻す") } }
        Text("置く位置", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Hand.entries.forEach { h -> FilterChip(layout.hand == h, { act.edit { it.copy(hand = h) } }, { Text(h.label) }) } }
        TextButton(onClick = onDone) { Text("終わる") }
        Spacer(Modifier.height(4.dp))
    }
    if (add) ChoiceDialog("ボタンを足す", PhoneButton.entries.filter { it !in list }, null, { it.label }, onSelect = { save(list + it) }, onDismiss = { add = false })
}
