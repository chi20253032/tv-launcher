package com.example.m3etvlauncher.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser

/** Icon packs in the common ADW/Nova format: an app with an "appfilter" mapping components to drawables. */
object IconPacks {
    private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")

    /** Installed icon packs: package -> label. */
    fun list(ctx: Context): List<Pair<String, String>> = ACTIONS.flatMap { a ->
        runCatching { ctx.packageManager.queryIntentActivities(Intent(a), 0) }.getOrDefault(emptyList())
    }.map { it.activityInfo.packageName to it.loadLabel(ctx.packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second }

    /** A loaded pack: component -> drawable lookup. */
    class Pack(private val ctx: Context, val pkg: String, private val map: Map<String, String>, private val extras: Extras = Extras()) {
        private val res = runCatching { ctx.packageManager.getResourcesForApplication(pkg) }.getOrNull()

        fun icon(component: ComponentName): Drawable? {
            val r = res ?: return null
            val name = map["ComponentInfo{${component.packageName}/${component.className}}"]
                ?: map.entries.firstOrNull { it.key.startsWith("ComponentInfo{${component.packageName}/") }?.value ?: return null
            @Suppress("DiscouragedApi")
            val id = r.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } ?: return null
            return runCatching { r.getDrawable(id, null) }.getOrNull()
        }
        val size get() = map.size

        private fun drawable(name: String?): Drawable? {
            val r = res ?: return null
            @Suppress("DiscouragedApi")
            val id = name?.let { r.getIdentifier(it, "drawable", pkg) }?.takeIf { it != 0 } ?: return null
            return runCatching { r.getDrawable(id, null) }.getOrNull()
        }

        /** For an app the pack has no icon for: the pack's back/mask/front images around the app's own icon. */
        fun fallback(icon: Drawable): android.graphics.Bitmap? {
            if (extras.back.isEmpty() && extras.mask == null && extras.upon == null) return null
            val back = extras.back.takeIf { it.isNotEmpty() }?.let { drawable(it[(icon.hashCode() and 0x7fffffff) % it.size]) }
            return IconShapes.compose(icon, back, drawable(extras.mask), drawable(extras.upon), extras.scale)
        }
    }

    /** iconback (one or more), iconmask, iconupon and scale from appfilter. */
    data class Extras(val back: List<String> = emptyList(), val mask: String? = null, val upon: String? = null, val scale: Float = 1f)

    fun load(ctx: Context, pkg: String): Pack? = runCatching {
        val r = ctx.packageManager.getResourcesForApplication(pkg)
        @Suppress("DiscouragedApi")
        val xmlId = r.getIdentifier("appfilter", "xml", pkg)
        val parser: XmlPullParser = if (xmlId != 0) r.getXml(xmlId) else {
            val f = org.xmlpull.v1.XmlPullParserFactory.newInstance().newPullParser()
            f.setInput(r.assets.open("appfilter.xml"), "UTF-8"); f
        }
        val (map, extras) = parseAll(parser)
        Pack(ctx, pkg, map, extras)
    }.getOrNull()

    /** Reads <item component="ComponentInfo{pkg/cls}" drawable="name"/> entries. */
    fun parse(p: XmlPullParser): Map<String, String> = parseAll(p).first

    /** Items plus the masking images: <iconback img1=".."/>, <iconmask img1=".."/>, <iconupon img1=".."/>, <scale factor=".."/>. */
    fun parseAll(p: XmlPullParser): Pair<Map<String, String>, Extras> {
        val m = HashMap<String, String>()
        var back = emptyList<String>(); var mask: String? = null; var upon: String? = null; var scale = 1f
        fun imgs() = (0 until p.attributeCount).filter { p.getAttributeName(it).startsWith("img") }.map { p.getAttributeValue(it) }.filter { it.isNotBlank() }
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) when (p.name) {
                "item" -> {
                    val c = p.getAttributeValue(null, "component"); val d = p.getAttributeValue(null, "drawable")
                    if (!c.isNullOrBlank() && !d.isNullOrBlank()) m[c.trim()] = d.trim()
                }
                "iconback" -> back = imgs()
                "iconmask" -> mask = imgs().firstOrNull()
                "iconupon" -> upon = imgs().firstOrNull()
                "scale" -> scale = p.getAttributeValue(null, "factor")?.toFloatOrNull()?.coerceIn(0.1f, 1f) ?: 1f
            }
            ev = p.next()
        }
        return m to Extras(back, mask, upon, scale)
    }
}
