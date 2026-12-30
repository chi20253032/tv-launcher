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
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.toPath
import com.example.m3etvlauncher.core.AppColors
import com.example.m3etvlauncher.core.ColorEngine
import com.example.m3etvlauncher.data.AppEntry
import com.example.m3etvlauncher.data.BackdropStyle

/** Colors for an app, from its banner (or icon); a color chosen by hand wins. Cached in memory and on disk. */
fun appColors(app: AppEntry?, manual: Int? = null): List<Int> {
    if (manual != null) return AppColors.extract(IntArray(16) { manual })
    if (app == null) return AppColors.FALLBACK
    val ver = runCatching {
        com.example.m3etvlauncher.core.App.instance.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)
    // Banner first (it is what the card shows); otherwise the icon's logo layer, then the whole icon.
    return AppColors.cached(app.packageName, ver) {
        app.banner?.let { sample(it) } ?: app.fg?.let { f -> sample(f)?.takeIf { ColorEngine.seeds(it) != null } } ?: sample(app.icon)
    }
}

private var sampleSize = 64

private fun sample(img: ImageBitmap): IntArray? = runCatching {
    val w = img.width.coerceAtMost(sampleSize); val h = img.height.coerceAtMost(sampleSize)
    val bmp = android.graphics.Bitmap.createScaledBitmap(img.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false), w, h, true)
    val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
    ColorEngine.centerWeighted(px, w, h)
}.getOrNull()

/** Seed candidates of an app (best first), for picking its color by hand. */
fun appSeedCandidates(app: AppEntry): List<Int> = sample(app.banner ?: app.icon)?.let { ColorEngine.seeds(it, 4) }.orEmpty()

/** Extract and cache every app's colors in the background so focusing a card never computes. */
fun prewarmColors(apps: List<AppEntry>) { apps.forEach { runCatching { appColors(it) } } }

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
private val shapes by lazy {
    listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf,
        MaterialShapes.Pill, MaterialShapes.Gem, MaterialShapes.SoftBurst, MaterialShapes.Cookie6Sided)
        .map { it.toPath().asComposePath() }
}

/**
 * Backdrop generated from the focused app's colors (no image shown). Colors come from a Material
 * scheme of the app's seed in the current theme, so they always sit well under the cards and text.
 */
@Composable
fun GeneratedBackdrop(
    app: AppEntry?, style: BackdropStyle, motion: Boolean, surface: Color, modifier: Modifier = Modifier,
    dark: Boolean = true, palette: com.example.m3etvlauncher.core.PaletteStyle = com.example.m3etvlauncher.core.PaletteStyle.TonalSpot,
    manual: Int? = null,
) {
    val roles = remember(app?.packageName, dark, palette, manual) {
        val seeds = appColors(app, manual)
        val r1 = ColorEngine.roles(seeds[0], dark, palette); val r2 = ColorEngine.roles(seeds[1], dark, palette)
        listOf(r1.getValue("primaryContainer"), r2.getValue("primaryContainer"), r1.getValue("tertiaryContainer"), r1.getValue("primary"))
    }
    val spec = tween<Color>(700)
    val c1 by animateColorAsState(Color(roles[0]), spec, label = "c1")
    val c2 by animateColorAsState(Color(roles[1]), spec, label = "c2")
    val c3 by animateColorAsState(Color(roles[2]), spec, label = "c3")
    val c4 by animateColorAsState(Color(roles[3]), spec, label = "c4")
    val t = if (motion) {
        val inf = rememberInfiniteTransition(label = "drift")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse), label = "t").value
    } else 0.5f
    val seed = app?.packageName?.hashCode() ?: 0
    val sky by produceState(Sky.at(0f), style, motion) {
        if (style != BackdropStyle.Sky) return@produceState
        val began = android.os.SystemClock.uptimeMillis()
        // Slow things need few pictures: about 15 a second, or one a minute when still.
        value = Sky.at(0f)
        // Waiting for a frame also stops it while another app covers the home.
        while (true) { kotlinx.coroutines.delay(if (motion) 66 else 60_000); androidx.compose.animation.core.withInfiniteAnimationFrameMillis { }; value = Sky.at((android.os.SystemClock.uptimeMillis() - began) / 1000f) }
    }
    val grain = remember { grainBrush() }
    val meshShader = remember { if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(MESH_AGSL) }.getOrNull() else null }
    Canvas(modifier.testTag("generated_backdrop")) {
        val w = size.width; val h = size.height
        drawRect(surface)
        fun blob(c: Color, x: Float, y: Float, r: Float, a: Float) =
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y))
        when (style) {
            BackdropStyle.Sky -> drawSky(sky, surface, dark)
            BackdropStyle.Solid -> drawRect(Brush.verticalGradient(listOf(c1.copy(alpha = 0.55f), surface)))
            BackdropStyle.Gradient -> {
                drawRect(Brush.linearGradient(listOf(c1.copy(alpha = 0.7f), surface), Offset.Zero, Offset(w, h)))
                blob(c2, w * (0.8f + 0.08f * t), h * (0.2f + 0.08f * t), w * 0.55f, 0.6f)
            }
            BackdropStyle.Mesh -> if (meshShader != null) {
                // GPU mesh gradient (Android 13+): four colors blended per pixel with fine noise.
                val sh = meshShader
                sh.setFloatUniform("size", w, h)
                sh.setFloatUniform("t", t)
                fun u(name: String, c: Color) = sh.setFloatUniform(name, c.red, c.green, c.blue, c.alpha)
                u("c1", c1); u("c2", c2); u("c3", c3); u("c4", c4); u("bg", surface)
                drawRect(androidx.compose.ui.graphics.ShaderBrush(sh))
            } else {
                // Four soft color fields drifting slowly: a mesh gradient.
                blob(c1, w * (0.15f + 0.1f * t), h * (0.2f + 0.05f * t), w * 0.6f, 0.85f)
                blob(c2, w * (0.85f - 0.1f * t), h * (0.25f + 0.1f * t), w * 0.55f, 0.8f)
                blob(c3, w * (0.3f + 0.15f * t), h * (0.95f - 0.1f * t), w * 0.6f, 0.7f)
                blob(c4, w * (0.75f - 0.05f * t), h * (0.85f - 0.05f * t), w * 0.35f, 0.35f)
            }
            BackdropStyle.Shapes -> {
                drawRect(c1.copy(alpha = 0.35f))
                val rnd = java.util.Random(seed.toLong())
                repeat(6) { i ->
                    val col = listOf(c1, c2, c3)[i % 3]
                    val path = shapes[(rnd.nextInt(shapes.size))]
                    val r = w * (0.12f + 0.16f * rnd.nextFloat())
                    val cx = w * rnd.nextFloat(); val cy = h * rnd.nextFloat()
                    val dx = (t - 0.5f) * w * 0.05f * (if (i % 2 == 0) 1 else -1)
                    translate(cx - r + dx, cy - r) { scale(r * 2, r * 2, Offset.Zero) { drawPath(path, col.copy(alpha = 0.55f)) } }
                }
            }
        }
        drawRect(grain, alpha = 0.06f)   // fine grain so large gradients don't band or look flat
    }
}

/** What the sky looks like now: hour, month and the weather last heard of. */
class Sky(val sec: Float, val hour: Float, val month: Int, val code: Int) {
    companion object {
        /** WMO weather code of the home's town; 1 until it is known. */
        @Volatile var weather = 1
        fun at(sec: Float): Sky { val c = java.util.Calendar.getInstance(); return Sky(sec, c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60f, c.get(java.util.Calendar.MONTH) + 1, weather) }
        /** 0 at night, 1 by day, in between at dawn and dusk. */
        fun light(hour: Float) = when { hour < 5f || hour >= 19f -> 0f; hour < 7f -> (hour - 5f) / 2; hour >= 17f -> (19f - hour) / 2; else -> 1f }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSky(s: Sky, surface: Color, dark: Boolean) {
    val w = size.width; val h = size.height; val l = Sky.light(s.hour); val rnd = java.util.Random(11)
    val glow = if (l > 0f && l < 1f) 1f - kotlin.math.abs(l - 0.5f) * 2 else 0f
    val rain = s.code in 51..67 || s.code in 80..82 || s.code in 95..99; val snow = s.code in 71..77 || s.code in 85..86; val grey = rain || snow || s.code == 3 || s.code == 45 || s.code == 48
    fun mix(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
    // Text sits on it, so even noon stays muted in the dark theme.
    val top = mix(Color(0xFF070B22), if (grey) Color(0xFF52606E) else Color(0xFF2F78C4), l); val low = mix(mix(Color(0xFF1B2350), if (grey) Color(0xFF8593A0) else Color(0xFF8CC6EE), l), Color(0xFFE88B5A), glow * 0.7f)
    drawRect(Brush.verticalGradient(listOf(mix(top, surface, if (dark) 0.45f else 0.55f), mix(low, surface, if (dark) 0.55f else 0.6f))))
    if (l < 0.6f && !grey) repeat(70) { i -> val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h * 0.7f; drawCircle(Color.White, 1.2f + rnd.nextFloat() * 2f, Offset(x, y), alpha = (1f - l) * (0.35f + 0.3f * kotlin.math.sin(s.sec * 0.8f + i))) }
    if (s.code >= 2) repeat(5) { i -> val y = h * (0.12f + 0.11f * i); val x = ((rnd.nextFloat() + s.sec * (0.004f + 0.002f * i)) % 1.3f - 0.15f) * w; val r = w * (0.14f + 0.05f * rnd.nextFloat())
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (grey) 0.16f else 0.1f), Color.Transparent), Offset(x, y), r), r, Offset(x, y)) }
    when {
        rain -> repeat(80) { val x = rnd.nextFloat() * w; val v = 0.9f + rnd.nextFloat() * 0.5f; val y = ((rnd.nextFloat() + s.sec * v) % 1.1f) * h; drawLine(Color(0xFFB9D6F2).copy(alpha = 0.3f), Offset(x, y), Offset(x - 5f, y + h * 0.035f), 2f) }
        snow -> repeat(70) { i -> val v = 0.04f + rnd.nextFloat() * 0.05f; val y = ((rnd.nextFloat() + s.sec * v) % 1.05f) * h; val x = rnd.nextFloat() * w + kotlin.math.sin(s.sec * 0.6f + i) * 24f; drawCircle(Color.White.copy(alpha = 0.55f), 2f + rnd.nextFloat() * 4f, Offset(x, y)) }
        // Fine days have the season instead: petals, fireflies, leaves, a few flakes.
        else -> { val col = when (s.month) { 3, 4 -> Color(0xFFFFC1D5); in 5..8 -> if (l < 0.5f) Color(0xFFD8F28A) else null; in 9..11 -> Color(0xFFE08A3C); else -> Color.White }
            if (col != null) repeat(26) { i -> val v = 0.02f + rnd.nextFloat() * 0.03f; val y = ((rnd.nextFloat() + s.sec * v) % 1.05f) * h; val x = ((rnd.nextFloat() + s.sec * 0.008f) % 1f) * w + kotlin.math.sin(s.sec * 0.7f + i) * 40f; val r = 4f + rnd.nextFloat() * 5f
                rotate(s.sec * 40f + i * 50f, Offset(x, y)) { drawOval(col.copy(alpha = 0.5f), Offset(x - r, y - r / 2), androidx.compose.ui.geometry.Size(r * 2, r)) } } }
    }
}

private fun grainBrush(): Brush {
    val n = 128
    val rnd = java.util.Random(7)
    val px = IntArray(n * n) { val v = rnd.nextInt(256); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
    val bmp = android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888)
    return androidx.compose.ui.graphics.ShaderBrush(
        androidx.compose.ui.graphics.ImageShader(bmp.asImageBitmap(), androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
}


/** AGSL mesh gradient: four drifting color points with smooth inverse-distance weights over the background. */
private const val MESH_AGSL = """
uniform float2 size;
uniform float t;
uniform half4 c1; uniform half4 c2; uniform half4 c3; uniform half4 c4; uniform half4 bg;
float hash(float2 p) { return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453); }
half4 main(float2 xy) {
    float2 uv = xy / size;
    float2 p1 = float2(0.15 + 0.10 * t, 0.20 + 0.05 * t);
    float2 p2 = float2(0.85 - 0.10 * t, 0.25 + 0.10 * t);
    float2 p3 = float2(0.30 + 0.15 * t, 0.95 - 0.10 * t);
    float2 p4 = float2(0.75 - 0.05 * t, 0.85 - 0.05 * t);
    float w1 = exp(-6.0 * dot(uv - p1, uv - p1));
    float w2 = exp(-6.0 * dot(uv - p2, uv - p2));
    float w3 = exp(-6.0 * dot(uv - p3, uv - p3));
    float w4 = exp(-10.0 * dot(uv - p4, uv - p4)) * 0.6;
    float sum = w1 + w2 + w3 + w4;
    half3 mixc = (c1.rgb * w1 + c2.rgb * w2 + c3.rgb * w3 + c4.rgb * w4) / max(sum, 0.0001);
    float a = clamp(sum, 0.0, 0.9);
    half3 col = mix(bg.rgb, mixc, a);
    col += (hash(xy) - 0.5) * 0.025;
    return half4(col, 1.0);
}
"""
