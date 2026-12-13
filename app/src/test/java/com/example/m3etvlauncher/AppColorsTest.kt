package com.example.m3etvlauncher

import com.example.m3etvlauncher.core.AppColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColorsTest {
    private fun hue(c: Int): Float { val h = FloatArray(3); AppColors.rgbToHsv(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF, h); return h[0] }

    @Test fun brandColorWinsOverWhiteBackground() {
        // 80% white, 20% red logo.
        val px = IntArray(100) { if (it < 80) 0xFFFFFFFF.toInt() else 0xFFE53935.toInt() }
        val c = AppColors.extract(px)
        assertEquals(3, c.size)
        assertTrue("red expected, hue=${hue(c[0])}", hue(c[0]) < 15f || hue(c[0]) > 345f)
    }

    @Test fun twoHuesGiveTwoAccents() {
        val px = IntArray(100) { if (it < 60) 0xFF1E88E5.toInt() else 0xFFFDD835.toInt() }
        val c = AppColors.extract(px)
        assertTrue(hue(c[0]) in 195f..225f)
        assertTrue(hue(c[1]) in 40f..70f)
    }

    @Test fun blackWhiteTransparentFallBack() {
        assertEquals(AppColors.FALLBACK, AppColors.extract(IntArray(50) { 0xFF000000.toInt() }))
        assertEquals(AppColors.FALLBACK, AppColors.extract(IntArray(50) { 0xFFFFFFFF.toInt() }))
        assertEquals(AppColors.FALLBACK, AppColors.extract(IntArray(50) { 0 }))
        assertEquals(AppColors.FALLBACK, AppColors.extract(IntArray(0)))
    }

    @Test fun baseIsDarkAndOpaque() {
        val c = AppColors.extract(IntArray(10) { 0xFF43A047.toInt() })
        val hsv = FloatArray(3); AppColors.rgbToHsv(c[2] shr 16 and 0xFF, c[2] shr 8 and 0xFF, c[2] and 0xFF, hsv)
        assertTrue(hsv[2] < 0.35f)
        assertTrue(c.all { it ushr 24 == 0xFF })
    }

    @Test fun singleHueGetsShiftedSecondAccent() {
        val c = AppColors.extract(IntArray(10) { 0xFF43A047.toInt() })
        assertTrue(kotlin.math.abs(hue(c[0]) - hue(c[1])) > 20f)
    }
}
