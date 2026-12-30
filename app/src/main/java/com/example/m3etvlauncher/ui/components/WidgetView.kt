package com.example.m3etvlauncher.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** A hosted app widget. Long press (the host view eats touches, so we watch them first) opens its menu. */
@Composable
internal fun WidgetView(w: com.example.m3etvlauncher.data.PhoneWidget, modifier: Modifier = Modifier.fillMaxWidth().height((100 * w.rows).dp), onLongPress: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val info = com.example.m3etvlauncher.core.Widgets.info(ctx, w.id) ?: return
    val longPress = androidx.compose.runtime.rememberUpdatedState(onLongPress)
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { c ->
            val hostView = com.example.m3etvlauncher.core.Widgets.host(c).createView(c, w.id, info)
            val detector = android.view.GestureDetector(c, object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(e: android.view.MotionEvent) { longPress.value() }
            })
            // Watch touches before the widget's own views get them, without taking them away.
            object : android.widget.FrameLayout(c) {
                override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean { detector.onTouchEvent(ev); return false }
                override fun onSizeChanged(w2: Int, h2: Int, ow: Int, oh: Int) {
                    super.onSizeChanged(w2, h2, ow, oh)
                    val d = resources.displayMetrics.density
                    val wDp = (w2 / d).toInt(); val hDp = (h2 / d).toInt()
                    @Suppress("DEPRECATION")
                    if (wDp > 0 && hDp > 0) runCatching { hostView.updateAppWidgetSize(null, wDp, hDp, wDp, hDp) }
                }
            }.apply { addView(hostView, android.widget.FrameLayout.LayoutParams(-1, -1)) }
        },
        modifier = modifier.padding(4.dp).testTag("widget_${w.id}"),
    )
}
