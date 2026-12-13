package com.example.m3etvlauncher.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.m3etvlauncher.data.ThemeSeed

/** Full Material scheme from a seed (HCT, contrast-checked roles); Black turns the surfaces pure black. */
fun schemeFromSeed(
    seed: Color, mode: com.example.m3etvlauncher.data.ThemeMode = com.example.m3etvlauncher.data.ThemeMode.Dark,
    style: com.example.m3etvlauncher.core.PaletteStyle = com.example.m3etvlauncher.core.PaletteStyle.TonalSpot,
    contrast: com.example.m3etvlauncher.core.ContrastLevel = com.example.m3etvlauncher.core.ContrastLevel.Standard,
): ColorScheme {
    val dark = mode != com.example.m3etvlauncher.data.ThemeMode.Light
    val r = com.example.m3etvlauncher.core.ColorEngine.roles(seed.toArgb(), dark, style, contrast).mapValues { Color(it.value) }
    fun c(k: String) = r.getValue(k)
    val base = if (dark) darkColorScheme() else androidx.compose.material3.lightColorScheme()
    val s = base.copy(
        primary = c("primary"), onPrimary = c("onPrimary"), primaryContainer = c("primaryContainer"), onPrimaryContainer = c("onPrimaryContainer"),
        inversePrimary = c("inversePrimary"),
        secondary = c("secondary"), onSecondary = c("onSecondary"), secondaryContainer = c("secondaryContainer"), onSecondaryContainer = c("onSecondaryContainer"),
        tertiary = c("tertiary"), onTertiary = c("onTertiary"), tertiaryContainer = c("tertiaryContainer"), onTertiaryContainer = c("onTertiaryContainer"),
        background = c("background"), onBackground = c("onBackground"), surface = c("surface"), onSurface = c("onSurface"),
        surfaceVariant = c("surfaceVariant"), onSurfaceVariant = c("onSurfaceVariant"), surfaceTint = c("surfaceTint"),
        inverseSurface = c("inverseSurface"), inverseOnSurface = c("inverseOnSurface"),
        error = c("error"), onError = c("onError"), errorContainer = c("errorContainer"), onErrorContainer = c("onErrorContainer"),
        outline = c("outline"), outlineVariant = c("outlineVariant"), scrim = c("scrim"),
        surfaceBright = c("surfaceBright"), surfaceDim = c("surfaceDim"),
        surfaceContainerLowest = c("surfaceContainerLowest"), surfaceContainerLow = c("surfaceContainerLow"),
        surfaceContainer = c("surfaceContainer"), surfaceContainerHigh = c("surfaceContainerHigh"), surfaceContainerHighest = c("surfaceContainerHighest"),
    )
    return if (mode == com.example.m3etvlauncher.data.ThemeMode.Black)
        s.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black, surfaceDim = Color.Black) else s
}

// TV is viewed from ~3m: bump the scale up a notch and use emphasized weights.
private val TvTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontSize = 18.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 18.sp),
        labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    )
}

private val TvShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
private fun ColorScheme.animated(): ColorScheme {
    val spec = androidx.compose.animation.core.tween<Color>(600)
    @Composable fun a(c: Color) = androidx.compose.animation.animateColorAsState(c, spec, label = "scheme").value
    return copy(
        primary = a(primary), onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        secondaryContainer = a(secondaryContainer), tertiaryContainer = a(tertiaryContainer),
        surface = a(surface), background = a(background),
        surfaceContainerLowest = a(surfaceContainerLowest), surfaceContainerLow = a(surfaceContainerLow),
        surfaceContainer = a(surfaceContainer), surfaceContainerHigh = a(surfaceContainerHigh),
        surfaceContainerHighest = a(surfaceContainerHighest),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LauncherTheme(
    seed: ThemeSeed, bannerSeed: Color? = null, mode: com.example.m3etvlauncher.data.ThemeMode = com.example.m3etvlauncher.data.ThemeMode.Dark,
    style: com.example.m3etvlauncher.core.PaletteStyle = com.example.m3etvlauncher.core.PaletteStyle.TonalSpot,
    contrast: com.example.m3etvlauncher.core.ContrastLevel = com.example.m3etvlauncher.core.ContrastLevel.Standard,
    customSeed: Int = 0xFF6750A4.toInt(),
    tint: com.example.m3etvlauncher.data.TintScope = com.example.m3etvlauncher.data.TintScope.All,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    fun sch(c: Color, m: com.example.m3etvlauncher.data.ThemeMode) = schemeFromSeed(c, m, style, contrast)
    val scheme = androidx.compose.runtime.remember(seed, bannerSeed, mode, style, contrast, customSeed, tint) { when {
        seed == ThemeSeed.Custom -> sch(Color(customSeed), mode)
        seed == ThemeSeed.Wallpaper -> sch(Color(wallpaperSeed(context)), mode)
        seed == ThemeSeed.Banner && bannerSeed != null && tint == com.example.m3etvlauncher.data.TintScope.All -> sch(bannerSeed, mode)
        seed == ThemeSeed.Banner && bannerSeed != null && tint == com.example.m3etvlauncher.data.TintScope.Accent -> {
            // Surfaces stay neutral (base violet scheme); only accents follow the app.
            val app = sch(bannerSeed, mode); val base = sch(Color(ThemeSeed.Violet.argb), mode)
            base.copy(primary = app.primary, onPrimary = app.onPrimary, primaryContainer = app.primaryContainer, onPrimaryContainer = app.onPrimaryContainer,
                secondaryContainer = app.secondaryContainer, onSecondaryContainer = app.onSecondaryContainer,
                tertiary = app.tertiary, onTertiary = app.onTertiary, tertiaryContainer = app.tertiaryContainer, onTertiaryContainer = app.onTertiaryContainer)
        }
        seed == ThemeSeed.Banner && tint == com.example.m3etvlauncher.data.TintScope.Backdrop -> sch(Color(ThemeSeed.Violet.argb), mode)
        (seed == ThemeSeed.Dynamic || seed == ThemeSeed.Banner) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (mode == com.example.m3etvlauncher.data.ThemeMode.Light) androidx.compose.material3.dynamicLightColorScheme(context)
            else dynamicDarkColorScheme(context).let { if (mode == com.example.m3etvlauncher.data.ThemeMode.Black) it.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else it }
        seed == ThemeSeed.Dynamic || seed == ThemeSeed.Banner -> sch(Color(ThemeSeed.Violet.argb), mode)
        else -> sch(Color(seed.argb), mode)
    } }.animated()
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = TvShapes,
        typography = TvTypography,
        content = content,
    )
}

/** Main color of the system wallpaper (Android 8.1+), or violet when it can't be read. */
fun wallpaperSeed(ctx: android.content.Context): Int = runCatching {
    if (Build.VERSION.SDK_INT >= 27) android.app.WallpaperManager.getInstance(ctx).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb() else null
}.getOrNull() ?: ThemeSeed.Violet.argb.toInt()
