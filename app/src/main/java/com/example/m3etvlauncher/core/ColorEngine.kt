package com.example.m3etvlauncher.core

import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import com.materialkolor.score.Score

/** How a seed color is turned into a full scheme (the Material "scheme variants"). */
enum class PaletteStyle(val label: String) {
    TonalSpot("落ち着いた色"), Vibrant("鮮やかな色"), Expressive("にぎやか"), Fidelity("元の色そのまま"),
    Content("元の色に近い"), Neutral("控えめ"), Monochrome("白黒"), FruitSalad("フルーツ"), Rainbow("レインボー"),
}

/** Contrast levels of the Material scheme (-1..1); High meets WCAG AAA for body text. */
enum class ContrastLevel(val value: Double, val label: String) { Standard(0.0, "標準"), Medium(0.5, "中"), High(1.0, "高") }

/**
 * Material color engine (HCT): picks seed colors from an image like Android's wallpaper colors do,
 * and builds every color role of a scheme from a seed with guaranteed contrast. Pure Kotlin.
 */
object ColorEngine {
    const val FALLBACK_SEED = 0xFF4285F4.toInt()

    /**
     * Up to [count] seed colors from ARGB pixels, best first (Celebi quantizer + Material scoring:
     * favors common, colorful, non-disliked colors and keeps hues apart). Null when the image has
     * no usable color (transparent, black, white or grey only).
     */
    fun seeds(pixels: IntArray, count: Int = 4): List<Int>? {
        val opaque = pixels.filter { it ushr 24 >= 128 }.toIntArray()
        if (opaque.isEmpty()) return null
        val quantized = QuantizerCelebi.quantize(opaque, 128)
        val scored = Score.score(quantized, count, FALLBACK_SEED, true)
        if (scored.size == 1 && scored[0] == FALLBACK_SEED && quantized.keys.none { it == FALLBACK_SEED }) return null
        return scored
    }

    /** Pixels of the center weighted twice as much as the edges (logos sit in the middle, borders and padding at the edge). */
    fun centerWeighted(pixels: IntArray, w: Int, h: Int): IntArray {
        if (w <= 0 || h <= 0 || pixels.size < w * h) return pixels
        val out = ArrayList<Int>(pixels.size * 2)
        for (y in 0 until h) for (x in 0 until w) {
            val p = pixels[y * w + x]
            out += p
            if (x in w / 4 until w * 3 / 4 && y in h / 4 until h * 3 / 4) out += p
        }
        return out.toIntArray()
    }

    fun scheme(seed: Int, dark: Boolean, style: PaletteStyle = PaletteStyle.TonalSpot, contrast: ContrastLevel = ContrastLevel.Standard): DynamicScheme {
        val hct = Hct.fromInt(seed); val c = contrast.value
        return when (style) {
            PaletteStyle.TonalSpot -> SchemeTonalSpot(hct, dark, c)
            PaletteStyle.Vibrant -> SchemeVibrant(hct, dark, c)
            PaletteStyle.Expressive -> SchemeExpressive(hct, dark, c)
            PaletteStyle.Fidelity -> SchemeFidelity(hct, dark, c)
            PaletteStyle.Content -> SchemeContent(hct, dark, c)
            PaletteStyle.Neutral -> SchemeNeutral(hct, dark, c)
            PaletteStyle.Monochrome -> SchemeMonochrome(hct, dark, c)
            PaletteStyle.FruitSalad -> SchemeFruitSalad(hct, dark, c)
            PaletteStyle.Rainbow -> SchemeRainbow(hct, dark, c)
        }
    }

    /** Every color role of the scheme as ARGB, keyed by Compose ColorScheme names. */
    fun roles(seed: Int, dark: Boolean, style: PaletteStyle = PaletteStyle.TonalSpot, contrast: ContrastLevel = ContrastLevel.Standard): Map<String, Int> {
        val s = scheme(seed, dark, style, contrast)
        val m = MaterialDynamicColors()
        return mapOf(
            "primary" to m.primary, "onPrimary" to m.onPrimary, "primaryContainer" to m.primaryContainer, "onPrimaryContainer" to m.onPrimaryContainer,
            "inversePrimary" to m.inversePrimary,
            "secondary" to m.secondary, "onSecondary" to m.onSecondary, "secondaryContainer" to m.secondaryContainer, "onSecondaryContainer" to m.onSecondaryContainer,
            "tertiary" to m.tertiary, "onTertiary" to m.onTertiary, "tertiaryContainer" to m.tertiaryContainer, "onTertiaryContainer" to m.onTertiaryContainer,
            "background" to m.background, "onBackground" to m.onBackground, "surface" to m.surface, "onSurface" to m.onSurface,
            "surfaceVariant" to m.surfaceVariant, "onSurfaceVariant" to m.onSurfaceVariant, "surfaceTint" to m.surfaceTint,
            "inverseSurface" to m.inverseSurface, "inverseOnSurface" to m.inverseOnSurface,
            "error" to m.error, "onError" to m.onError, "errorContainer" to m.errorContainer, "onErrorContainer" to m.onErrorContainer,
            "outline" to m.outline, "outlineVariant" to m.outlineVariant, "scrim" to m.scrim,
            "surfaceBright" to m.surfaceBright, "surfaceDim" to m.surfaceDim,
            "surfaceContainerLowest" to m.surfaceContainerLowest, "surfaceContainerLow" to m.surfaceContainerLow,
            "surfaceContainer" to m.surfaceContainer, "surfaceContainerHigh" to m.surfaceContainerHigh, "surfaceContainerHighest" to m.surfaceContainerHighest,
        ).mapValues { it.value.getArgb(s) }
    }

    /** WCAG contrast ratio of two opaque colors. */
    fun contrast(a: Int, b: Int): Double {
        fun lum(c: Int): Double {
            fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(c shr 16 and 0xFF) + 0.7152 * ch(c shr 8 and 0xFF) + 0.0722 * ch(c and 0xFF)
        }
        val l1 = lum(a); val l2 = lum(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    /** Smooth color mix in HCT (no muddy grey midpoints like plain RGB mixing). */
    fun mix(a: Int, b: Int, t: Double): Int {
        val x = Hct.fromInt(a); val y = Hct.fromInt(b)
        var dh = y.hue - x.hue
        if (dh > 180) dh -= 360; if (dh < -180) dh += 360
        val h = (x.hue + dh * t + 360) % 360
        return Hct.from(h, x.chroma + (y.chroma - x.chroma) * t, x.tone + (y.tone - x.tone) * t).toInt()
    }
}
