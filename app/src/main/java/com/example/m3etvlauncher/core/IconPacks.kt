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
    class Pack(private val ctx: Context, val pkg: String, private val map: Map<String, String>) {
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
    }

    fun load(ctx: Context, pkg: String): Pack? = runCatching {
        val r = ctx.packageManager.getResourcesForApplication(pkg)
        @Suppress("DiscouragedApi")
        val xmlId = r.getIdentifier("appfilter", "xml", pkg)
        val parser: XmlPullParser = if (xmlId != 0) r.getXml(xmlId) else {
            val f = org.xmlpull.v1.XmlPullParserFactory.newInstance().newPullParser()
            f.setInput(r.assets.open("appfilter.xml"), "UTF-8"); f
        }
        Pack(ctx, pkg, parse(parser))
    }.getOrNull()

    /** Reads <item component="ComponentInfo{pkg/cls}" drawable="name"/> entries. */
    fun parse(p: XmlPullParser): Map<String, String> {
        val m = HashMap<String, String>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "item") {
                val c = p.getAttributeValue(null, "component"); val d = p.getAttributeValue(null, "drawable")
                if (!c.isNullOrBlank() && !d.isNullOrBlank()) m[c.trim()] = d.trim()
            }
            ev = p.next()
        }
        return m
    }
}
