package com.example.m3etvlauncher.core

/**
 * Colors of an app for the generated backdrop and theme: seeds picked by [ColorEngine] from its
 * banner or icon, cached in memory and on disk (keyed by package + version so updates re-extract).
 */
object AppColors {
    /** Fallback when an image has no usable color (fully transparent, black, white or grey). */
    val FALLBACK = listOf(0xFF3D5AFE.toInt(), 0xFF7C4DFF.toInt(), 0xFF00897B.toInt())

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Int>>()
    @Volatile var disk: android.content.SharedPreferences? = null

    fun cached(key: String, version: Long = 0, pixels: () -> IntArray?): List<Int> = cache.getOrPut(key) {
        val tag = "$version:"
        disk?.getString(key, null)?.takeIf { it.startsWith(tag) }?.removePrefix(tag)
            ?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size >= 3 }
            ?: (pixels()?.let { extract(it) } ?: FALLBACK).also { r -> disk?.edit()?.putString(key, tag + r.joinToString(","))?.apply() }
    }

    fun forget(key: String) { cache.remove(key); disk?.edit()?.remove(key)?.apply() }

    /** Three colors: best seed, a second seed (or a harmonious neighbour) and a dark base of the first. */
    fun extract(pixels: IntArray, w: Int = 0, h: Int = 0): List<Int> {
        val seeds = ColorEngine.seeds(if (w > 0) ColorEngine.centerWeighted(pixels, w, h) else pixels) ?: return FALLBACK
        val first = seeds[0]
        val hct = com.materialkolor.hct.Hct.fromInt(first)
        val second = seeds.getOrNull(1) ?: com.materialkolor.hct.Hct.from((hct.hue + 40) % 360, hct.chroma, hct.tone).toInt()
        val base = com.materialkolor.hct.Hct.from(hct.hue, minOf(hct.chroma, 24.0), 12.0).toInt()
        return listOf(first, second, base)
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
}
