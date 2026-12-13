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
    val grain = remember { grainBrush() }
    val meshShader = remember { if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(MESH_AGSL) }.getOrNull() else null }
    Canvas(modifier.testTag("generated_backdrop")) {
        val w = size.width; val h = size.height
        drawRect(surface)
        fun blob(c: Color, x: Float, y: Float, r: Float, a: Float) =
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y))
        when (style) {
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
