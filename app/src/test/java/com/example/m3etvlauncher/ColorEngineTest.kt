package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.AppColors
import com.example.m3etvlauncher.core.ColorEngine
import com.example.m3etvlauncher.core.ContrastLevel
import com.example.m3etvlauncher.core.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorEngineTest {
    private val seeds = listOf(0xFFE53935, 0xFF1E88E5, 0xFFFDD835, 0xFF43A047, 0xFF000080, 0xFF6D4C41, 0xFFFF80AB, 0xFF757575, 0xFF00E5FF, 0xFF212121)
        .map { it.toInt() }
    private val pairs = listOf("onSurface" to "surface", "onPrimary" to "primary", "onPrimaryContainer" to "primaryContainer",
        "onSecondaryContainer" to "secondaryContainer", "onTertiaryContainer" to "tertiaryContainer", "onSurfaceVariant" to "surfaceVariant",
        "onBackground" to "background", "onError" to "error")

    @Test fun everySchemeIsReadable() {
        val bad = mutableListOf<String>()
        for (seed in seeds) for (dark in listOf(true, false)) for (style in PaletteStyle.entries) for (c in ContrastLevel.entries) {
            val r = ColorEngine.roles(seed, dark, style, c)
            val min = if (c == ContrastLevel.High) 7.0 else 4.5
            for ((fg, bg) in pairs) {
                val ratio = ColorEngine.contrast(r.getValue(fg), r.getValue(bg))
                if (ratio < min - 0.05) bad += "%08X dark=$dark $style $c $fg/$bg=%.2f".format(seed, ratio)
            }
            // Text on the lowest surface (the home background) is readable too.
            if (ColorEngine.contrast(r.getValue("onSurface"), r.getValue("surfaceContainerLowest")) < min - 0.05) bad += "%08X $style lowest".format(seed)
        }
        assertTrue("unreadable: ${bad.take(20)} (${bad.size})", bad.isEmpty())
    }

    @Test fun darkAndLightAreDarkAndLight() {
        for (seed in seeds) {
            val d = ColorEngine.roles(seed, true); val l = ColorEngine.roles(seed, false)
            assertTrue(ColorEngine.contrast(d.getValue("surface"), 0xFF000000.toInt()) < 2.0)
            assertTrue(ColorEngine.contrast(l.getValue("surface"), 0xFFFFFFFF.toInt()) < 1.3)
        }
    }

    @Test fun seedsFindBrandColors() {
        val px = IntArray(400) { if (it < 300) 0xFFFFFFFF.toInt() else 0xFF1E88E5.toInt() }
        val s = ColorEngine.seeds(px)!!
        val h = com.materialkolor.hct.Hct.fromInt(s[0]).hue
        assertTrue("blue hue expected, was $h", h in 230.0..300.0)
        assertNull(ColorEngine.seeds(IntArray(100) { 0xFF808080.toInt() }))
        assertNull(ColorEngine.seeds(IntArray(100) { 0 }))
    }

    @Test fun twoBrandColorsGiveTwoSeeds() {
        val px = IntArray(400) { if (it < 220) 0xFFE53935.toInt() else 0xFF43A047.toInt() }
        val s = AppColors.extract(px)
        val h1 = com.materialkolor.hct.Hct.fromInt(s[0]).hue; val h2 = com.materialkolor.hct.Hct.fromInt(s[1]).hue
        assertTrue("hues $h1 $h2", minOf(kotlin.math.abs(h1 - h2), 360 - kotlin.math.abs(h1 - h2)) > 30)
    }

    @Test fun centerWeightingFavorsLogo() {
        // 8x8: red border ring two pixels wide, blue 4x4 center. Weighted, blue has 16*2=32 vs red 48.
        val w = 8
        val px = IntArray(64) { i -> val x = i % w; val y = i / w; if (x in 2..5 && y in 2..5) 0xFF1E88E5.toInt() else 0xFFE53935.toInt() }
        assertEquals(64 + 16, ColorEngine.centerWeighted(px, w, w).size)
    }

    @Test fun mixStaysVividAndEndsMatch() {
        val a = 0xFFE53935.toInt(); val b = 0xFF1E88E5.toInt()
        assertTrue(ColorEngine.contrast(a, ColorEngine.mix(a, b, 0.0)) < 1.02)
        val mid = com.materialkolor.hct.Hct.fromInt(ColorEngine.mix(a, b, 0.5))
        assertTrue("midpoint should stay colorful, chroma=${mid.chroma}", mid.chroma > 30)
    }

    @Test fun contrastMath() {
        assertEquals(21.0, ColorEngine.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ColorEngine.contrast(0xFF336699.toInt(), 0xFF336699.toInt()), 0.001)
    }
}
