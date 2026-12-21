package com.example.m3etvlauncher.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/**
 * The built-in icon pack: every app icon redrawn in one M3E shape. Adaptive icons fill the shape with their own
 * layers; old square icons sit on a soft tone of their own colour.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object IconShapes {
    const val PREFIX = "builtin:"

    /** id -> (label, shape). */
    val all: List<Triple<String, String, RoundedPolygon>> by lazy {
        listOf(
            Triple("circle", "M3E 円", MaterialShapes.Circle),
            Triple("squircle", "M3E 角丸四角", MaterialShapes.Square),
            Triple("cookie", "M3E クッキー", MaterialShapes.Cookie9Sided),
            Triple("cookie4", "M3E クッキー（4）", MaterialShapes.Cookie4Sided),
            Triple("clover", "M3E クローバー", MaterialShapes.Clover4Leaf),
            Triple("sunny", "M3E サニー", MaterialShapes.Sunny),
            Triple("pill", "M3E ピル", MaterialShapes.Pill),
            Triple("gem", "M3E ジェム", MaterialShapes.Gem),
            Triple("arch", "M3E アーチ", MaterialShapes.Arch),
            Triple("flower", "M3E フラワー", MaterialShapes.Flower),
            Triple("burst", "M3E バースト（6.0 記念）", MaterialShapes.SoftBurst),
            Triple("heart", "M3E ハート（6.0 記念）", MaterialShapes.Heart),
            Triple("ghost", "M3E ゴースト（6.0 記念）", MaterialShapes.Ghostish),
        )
    }

    /** Entries for the icon pack list: "builtin:<id>" -> label. */
    fun entries(): List<Pair<String, String>> = all.map { PREFIX + it.first to it.second }
    val STYLES = listOf("app" to "アプリの色", "theme" to "テーマの色", "mono" to "モノクロ")
    fun label(id: String): String? = all.firstOrNull { PREFIX + it.first == id }?.second

    fun shapeOf(id: String): RoundedPolygon? = all.firstOrNull { PREFIX + it.first == id }?.third

    private val pathCache = HashMap<Pair<String, Int>, Path>()
    private fun path(id: String, poly: RoundedPolygon, size: Int): Path = synchronized(pathCache) {
        pathCache.getOrPut(id to size) {
            poly.normalized().toPath().apply { transform(Matrix().apply { setScale(size.toFloat(), size.toFloat()) }) }
        }
    }

    /** Draws [icon] inside the shape [id] at [size] px. */
    fun render(id: String, icon: Drawable, size: Int = 192, style: String = "app", themeColor: Int = 0xFF6750A4.toInt()): Bitmap? {
        if (style != "app") return renderTinted(id, icon, size, style, themeColor)
        val poly = shapeOf(id) ?: return null
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.save()
        c.clipPath(path(id, poly, size))
        if (icon is AdaptiveIconDrawable) {
            // Layers are 108dp with the middle 72dp shown: draw them 1.5x so the shape crops the same part.
            val pad = size / 4
            icon.background?.let { it.setBounds(-pad, -pad, size + pad, size + pad); it.draw(c) }
            icon.foreground?.let { it.setBounds(-pad, -pad, size + pad, size + pad); it.draw(c) }
        } else {
            c.drawColor(softTone(icon))
            val inset = (size * 0.18f).toInt()
            icon.setBounds(inset, inset, size - inset, size - inset); icon.draw(c)
        }
        c.restore()
        return out
    }

    /** "mono" and "theme": one light tone behind, one dark tone for the logo (the monochrome layer where there is one). */
    private fun renderTinted(id: String, icon: Drawable, size: Int, style: String, themeColor: Int): Bitmap? {
        val poly = shapeOf(id) ?: return null
        val hsv = FloatArray(3); Color.colorToHSV(themeColor, hsv)
        val bg = if (style == "mono") Color.rgb(232, 230, 234) else Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * 0.3f).coerceAtMost(0.28f), 0.95f))
        val fg = if (style == "mono") Color.rgb(48, 46, 52) else Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceAtLeast(0.5f), 0.35f))
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.clipPath(path(id, poly, size))
        c.drawColor(bg)
        val mono = if (android.os.Build.VERSION.SDK_INT >= 33) (icon as? AdaptiveIconDrawable)?.monochrome else null
        val logo = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val lc = Canvas(logo)
        if (mono != null) { val pad = size / 4; mono.setBounds(-pad, -pad, size + pad, size + pad); mono.draw(lc) }
        else if (icon is AdaptiveIconDrawable && icon.foreground != null) { val pad = size / 4; icon.foreground.setBounds(-pad, -pad, size + pad, size + pad); icon.foreground.draw(lc) }
        else { val inset = (size * 0.2f).toInt(); icon.setBounds(inset, inset, size - inset, size - inset); icon.draw(lc) }
        // Keep the logo's shape, paint it in one colour.
        c.drawBitmap(logo.extractAlpha(), 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg })
        return out
    }

    /** Calendar apps in the built-in pack: today's date in the shape, in the app's own colour. */
    fun renderCalendar(id: String, icon: Drawable, size: Int = 192, style: String = "app", themeColor: Int = 0xFF6750A4.toInt()): Bitmap? {
        val poly = shapeOf(id) ?: return null
        val tone = if (style == "theme") themeColor else if (style == "mono") Color.rgb(48, 46, 52) else averageColor(icon)
        val hsv = FloatArray(3); Color.colorToHSV(tone, hsv)
        val bg = Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * 0.3f).coerceAtMost(0.28f), 0.96f))
        val fg = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceAtLeast(0.45f), 0.38f))
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.clipPath(path(id, poly, size)); c.drawColor(bg)
        val cal = java.util.Calendar.getInstance()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }
        p.textSize = size * 0.14f
        c.drawText(java.text.SimpleDateFormat("E", java.util.Locale.JAPAN).format(cal.time), size / 2f, size * 0.36f, p)
        p.textSize = size * 0.42f
        c.drawText(cal.get(java.util.Calendar.DAY_OF_MONTH).toString(), size / 2f, size * 0.74f, p)
        return out
    }

    /** Clock apps in the built-in pack: an analogue face with the current time. */
    fun renderClock(id: String, icon: Drawable, size: Int = 192, style: String = "app", themeColor: Int = 0xFF6750A4.toInt()): Bitmap? {
        val poly = shapeOf(id) ?: return null
        val tone = if (style == "theme") themeColor else if (style == "mono") Color.rgb(48, 46, 52) else averageColor(icon)
        val hsv = FloatArray(3); Color.colorToHSV(tone, hsv)
        val bg = Color.HSVToColor(floatArrayOf(hsv[0], (hsv[1] * 0.3f).coerceAtMost(0.28f), 0.96f))
        val fg = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceAtLeast(0.45f), 0.38f))
        val accent = Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceAtLeast(0.6f), 0.7f))
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.clipPath(path(id, poly, size)); c.drawColor(bg)
        val cal = java.util.Calendar.getInstance()
        val cx = size / 2f; val r = size * 0.34f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; strokeCap = Paint.Cap.ROUND; this.style = Paint.Style.STROKE }
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            p.strokeWidth = size * 0.02f
            c.drawLine(cx + (r * 0.88f * Math.sin(a)).toFloat(), cx - (r * 0.88f * Math.cos(a)).toFloat(), cx + (r * Math.sin(a)).toFloat(), cx - (r * Math.cos(a)).toFloat(), p)
        }
        val m = cal.get(java.util.Calendar.MINUTE); val h = cal.get(java.util.Calendar.HOUR) + m / 60f
        fun hand(angle: Double, len: Float, w: Float, col: Int) { p.color = col; p.strokeWidth = w; c.drawLine(cx, cx, cx + (len * Math.sin(angle)).toFloat(), cx - (len * Math.cos(angle)).toFloat(), p) }
        hand(Math.toRadians(h * 30.0), r * 0.55f, size * 0.05f, fg)
        hand(Math.toRadians(m * 6.0), r * 0.8f, size * 0.035f, accent)
        p.style = Paint.Style.FILL; p.color = accent; c.drawCircle(cx, cx, size * 0.035f, p)
        return out
    }

    private fun averageColor(icon: Drawable): Int {
        val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 8, 8); icon.draw(Canvas(b))
        var r = 0; var g = 0; var bl = 0; var n = 0
        for (x in 0 until 8) for (y in 0 until 8) { val px = b.getPixel(x, y); if (Color.alpha(px) > 128) { r += Color.red(px); g += Color.green(px); bl += Color.blue(px); n++ } }
        return if (n == 0) Color.rgb(66, 133, 244) else Color.rgb(r / n, g / n, bl / n)
    }

    /** A light tone of the icon's average colour, for the space around an old square icon. */
    private fun softTone(icon: Drawable): Int {
        val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 8, 8); icon.draw(Canvas(b))
        var r = 0; var g = 0; var bl = 0; var n = 0
        for (x in 0 until 8) for (y in 0 until 8) { val p = b.getPixel(x, y); if (Color.alpha(p) > 128) { r += Color.red(p); g += Color.green(p); bl += Color.blue(p); n++ } }
        if (n == 0) return Color.rgb(236, 236, 240)
        val hsv = FloatArray(3); Color.RGBToHSV(r / n, g / n, bl / n, hsv)
        hsv[1] = (hsv[1] * 0.35f).coerceAtMost(0.3f); hsv[2] = 0.95f
        return Color.HSVToColor(hsv)
    }

    /** Icon pack "masking" for apps a pack doesn't cover: back image, scaled icon, mask cut out, front image. */
    fun compose(icon: Drawable, back: Drawable?, mask: Drawable?, upon: Drawable?, scale: Float, size: Int = 192): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        back?.let { it.setBounds(0, 0, size, size); it.draw(c) }
        val s = (size * scale).toInt().coerceIn(1, size); val o = (size - s) / 2
        val layer = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val lc = Canvas(layer)
        icon.setBounds(o, o, o + s, o + s); icon.draw(lc)
        mask?.let {
            val mb = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            it.setBounds(0, 0, size, size); it.draw(Canvas(mb))
            lc.drawBitmap(mb, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
        }
        c.drawBitmap(layer, 0f, 0f, null)
        upon?.let { it.setBounds(0, 0, size, size); it.draw(c) }
        return out
    }
}
