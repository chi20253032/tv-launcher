package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.data.BackgroundMode
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.ThemeMode
import com.example.m3etvlauncher.data.ThemeSeed
import com.example.m3etvlauncher.data.TintScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A theme as text: colours, palette, background and the built-in icon pack, to copy to another device. */
object ThemeShare {
    @Serializable
    data class Theme(
        val m3eTheme: Int = 1,
        val themeSeed: ThemeSeed = ThemeSeed.Banner,
        val themeMode: ThemeMode = ThemeMode.Dark,
        val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
        val contrastLevel: ContrastLevel = ContrastLevel.Standard,
        val customSeed: Int = 0xFF6750A4.toInt(),
        val tintScope: TintScope = TintScope.All,
        val backgroundMode: BackgroundMode = BackgroundMode.Generated,
        val backgroundUrl: String = "",
        val iconPack: String = "",
        val iconStyle: String = "app",
        val appIcons: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun export(p: Prefs): String = json.encodeToString(Theme.serializer(), Theme(
        themeSeed = p.themeSeed, themeMode = p.themeMode, paletteStyle = p.paletteStyle, contrastLevel = p.contrastLevel,
        customSeed = p.customSeed, tintScope = p.tintScope, backgroundMode = p.backgroundMode, backgroundUrl = p.backgroundUrl,
        // Other icon packs are apps that may not be on the other device; the built-in one always is.
        iconPack = p.iconPack.takeIf { it.isBlank() || it.startsWith(IconShapes.PREFIX) } ?: "",
        iconStyle = p.iconStyle, appIcons = p.appIcons.filterValues { it.startsWith(IconShapes.PREFIX) || it == "original" },
    ))

    /** Applies a copied theme, or returns null when [text] isn't one. */
    fun apply(p: Prefs, text: String): Prefs? {
        val t = runCatching { json.decodeFromString(Theme.serializer(), text.trim().substringAfter("M3E-THEME ").trim()) }.getOrNull() ?: return null
        if (t.m3eTheme != 1) return null
        return p.copy(themeSeed = t.themeSeed, themeMode = t.themeMode, paletteStyle = t.paletteStyle, contrastLevel = t.contrastLevel,
            customSeed = t.customSeed, tintScope = t.tintScope, backgroundMode = t.backgroundMode, backgroundUrl = t.backgroundUrl,
            iconPack = t.iconPack, iconStyle = t.iconStyle, appIcons = p.appIcons.filterValues { it.startsWith("file:") } + t.appIcons)
    }
}
