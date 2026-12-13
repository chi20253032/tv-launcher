package com.example.m3etvlauncher.core

/**
 * Picks a few representative colors from an app's banner or icon so the home backdrop can be
 * generated from them instead of showing the (blurred) image itself. Pure Kotlin, ARGB ints.
 */
object AppColors {
    /** Fallback when an image has no usable color (fully transparent, black, white or grey). */
    val FALLBACK = listOf(0xFF3D5AFE.toInt(), 0xFF7C4DFF.toInt(), 0xFF00897B.toInt())

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Int>>()

    fun cached(key: String, pixels: () -> IntArray?): List<Int> =
        cache.getOrPut(key) { pixels()?.let { extract(it) } ?: FALLBACK }

    /**
     * Returns three colors: two vivid accents (different hues when the image has them) and a dark base.
     * Hue is bucketed into 24 slots weighted by saturation, so a logo's brand color wins over its
     * white or black background.
     */
    fun extract(pixels: IntArray): List<Int> {
        val weight = DoubleArray(24); val sumR = DoubleArray(24); val sumG = DoubleArray(24); val sumB = DoubleArray(24)
        val hsv = FloatArray(3)
        for (p in pixels) {
            val a = p ushr 24 and 0xFF
            if (a < 128) continue
            val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
            rgbToHsv(r, g, b, hsv)
            if (hsv[1] < 0.2f || hsv[2] < 0.15f) continue      // grey, white, black: not a brand color
            val slot = ((hsv[0] / 15f).toInt()).coerceIn(0, 23)
            val w = (hsv[1] * hsv[2]).toDouble()
            weight[slot] += w; sumR[slot] += r * w; sumG[slot] += g * w; sumB[slot] += b * w
        }
        val order = (0 until 24).filter { weight[it] > 0 }.sortedByDescending { weight[it] }
        if (order.isEmpty()) return FALLBACK
        fun color(s: Int) = argb((sumR[s] / weight[s]).toInt(), (sumG[s] / weight[s]).toInt(), (sumB[s] / weight[s]).toInt())
        val first = order[0]
        // Second accent: the strongest slot at least 3 slots (45°) away; otherwise a shifted shade of the first.
        val second = order.firstOrNull { s -> minOf((s - first + 24) % 24, (first - s + 24) % 24) >= 3 && weight[s] > weight[first] * 0.08 }
        val c1 = color(first)
        val c2 = second?.let { color(it) } ?: shiftHue(c1, 40f)
        return listOf(c1, c2, darken(c1, 0.25f))
    }

    fun rgbToHsv(r: Int, g: Int, b: Int, out: FloatArray) {
        val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
        val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf); val d = max - min
        val h = when {
            d == 0f -> 0f
            max == rf -> 60f * (((gf - bf) / d) % 6f)
            max == gf -> 60f * ((bf - rf) / d + 2f)
            else -> 60f * ((rf - gf) / d + 4f)
        }
        out[0] = if (h < 0) h + 360f else h; out[1] = if (max == 0f) 0f else d / max; out[2] = max
    }

    fun hsvToArgb(h: Float, s: Float, v: Float): Int {
        val c = v * s; val x = c * (1 - kotlin.math.abs((h / 60f) % 2 - 1)); val m = v - c
        val (r, g, b) = when ((h / 60f).toInt() % 6) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        return argb(((r + m) * 255).toInt(), ((g + m) * 255).toInt(), ((b + m) * 255).toInt())
    }

    fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun shiftHue(c: Int, deg: Float): Int {
        val hsv = FloatArray(3); rgbToHsv(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF, hsv)
        return hsvToArgb((hsv[0] + deg) % 360f, hsv[1], hsv[2])
    }

    fun darken(c: Int, factor: Float): Int =
        argb(((c shr 16 and 0xFF) * factor).toInt(), ((c shr 8 and 0xFF) * factor).toInt(), ((c and 0xFF) * factor).toInt())
}
