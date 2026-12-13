package com.example.m3etvlauncher.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import com.example.m3etvlauncher.core.AppColors
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.BackdropStyle

/** Colors for an app, from its banner (or icon), cached by package. Small sample for speed. */
fun appColors(app: AppEntry?): List<Int> {
    if (app == null) return AppColors.FALLBACK
    return AppColors.cached(app.packageName) { sample(app.banner ?: app.icon) }
}

private fun sample(img: ImageBitmap): IntArray? = runCatching {
    val w = img.width.coerceAtMost(48); val h = img.height.coerceAtMost(48)
    val bmp = android.graphics.Bitmap.createScaledBitmap(
        img.asAndroid().copy(android.graphics.Bitmap.Config.ARGB_8888, false), w, h, true)
    IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
}.getOrNull()

private fun ImageBitmap.asAndroid(): android.graphics.Bitmap = asAndroidBitmap()

/** A backdrop generated from the focused app's colors (no image is shown). */
@Composable
fun GeneratedBackdrop(app: AppEntry?, style: BackdropStyle, motion: Boolean, surface: Color, modifier: Modifier = Modifier) {
    val cs = remember(app?.packageName) { appColors(app) }
    val spec = tween<Color>(700)
    val c1 by animateColorAsState(Color(cs[0]), spec, label = "c1")
    val c2 by animateColorAsState(Color(cs[1]), spec, label = "c2")
    val c3 by animateColorAsState(Color(cs[2]), spec, label = "c3")
    val t = if (motion) {
        val inf = rememberInfiniteTransition(label = "drift")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "t").value
    } else 0.5f
    val seed = (app?.packageName?.hashCode() ?: 0)
    Canvas(modifier.testTag("generated_backdrop")) {
        val w = size.width; val h = size.height
        drawRect(surface)
        when (style) {
            BackdropStyle.Solid -> drawRect(Brush.verticalGradient(listOf(c1.copy(alpha = 0.45f), c3.copy(alpha = 0.3f))))
            BackdropStyle.Gradient -> {
                drawRect(Brush.linearGradient(listOf(c3.copy(alpha = 0.6f), surface), Offset(0f, 0f), Offset(w, h)))
                drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.55f), Color.Transparent), Offset(w * (0.75f + 0.1f * t), h * (0.2f + 0.1f * t)), w * 0.55f),
                    w * 0.55f, Offset(w * (0.75f + 0.1f * t), h * (0.2f + 0.1f * t)))
                drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = 0.45f), Color.Transparent), Offset(w * (0.2f - 0.1f * t), h * (0.8f - 0.1f * t)), w * 0.5f),
                    w * 0.5f, Offset(w * (0.2f - 0.1f * t), h * (0.8f - 0.1f * t)))
            }
            BackdropStyle.Shapes -> {
                drawRect(c3.copy(alpha = 0.35f))
                val rnd = java.util.Random(seed.toLong())
                repeat(5) { i ->
                    val col = if (i % 2 == 0) c1 else c2
                    val cx = w * rnd.nextFloat(); val cy = h * rnd.nextFloat()
                    val r = w * (0.12f + 0.18f * rnd.nextFloat())
                    val dx = (t - 0.5f) * w * 0.04f * (if (i % 2 == 0) 1 else -1)
                    if (i % 2 == 0) drawCircle(col.copy(alpha = 0.35f), r, Offset(cx + dx, cy))
                    else drawRoundRect(col.copy(alpha = 0.3f), Offset(cx - r + dx, cy - r), androidx.compose.ui.geometry.Size(r * 2, r * 2),
                        androidx.compose.ui.geometry.CornerRadius(r * 0.6f))
                }
            }
        }
    }
}

