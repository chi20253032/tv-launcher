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
import androidx.core.graphics.ColorUtils
import com.example.m3etvlauncher.data.ThemeSeed

/** Tiny HCT-ish tonal generator so we don't need material-color-utilities. */
private fun tone(seed: Color, lightness: Float, satScale: Float = 1f): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    hsl[1] = (hsl[1] * satScale).coerceIn(0f, 1f)
    hsl[2] = lightness
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun schemeFromSeed(seed: Color, mode: com.example.m3etvlauncher.data.ThemeMode = com.example.m3etvlauncher.data.ThemeMode.Dark): ColorScheme {
    if (mode == com.example.m3etvlauncher.data.ThemeMode.Light) return lightSchemeFromSeed(seed)
    val dark = darkSchemeFromSeed(seed)
    return if (mode == com.example.m3etvlauncher.data.ThemeMode.Black) dark.copy(
        background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
        surfaceContainerLow = tone(seed, 0.05f, 0.2f), surfaceContainer = tone(seed, 0.08f, 0.2f),
    ) else dark
}

private fun lightSchemeFromSeed(seed: Color): ColorScheme {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(seed.toArgb(), it) }
    val tertiary = Color(ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 60f) % 360f, hsl[1], 0.5f)))
    return androidx.compose.material3.lightColorScheme(
        primary = tone(seed, 0.38f), onPrimary = Color.White,
        primaryContainer = tone(seed, 0.86f), onPrimaryContainer = tone(seed, 0.12f),
        secondary = tone(seed, 0.38f, 0.4f), onSecondary = Color.White,
        secondaryContainer = tone(seed, 0.86f, 0.4f), onSecondaryContainer = tone(seed, 0.12f, 0.4f),
        tertiary = tone(tertiary, 0.38f), onTertiary = Color.White,
        tertiaryContainer = tone(tertiary, 0.86f), onTertiaryContainer = tone(tertiary, 0.12f),
        background = tone(seed, 0.97f, 0.2f), onBackground = tone(seed, 0.10f, 0.1f),
        surface = tone(seed, 0.97f, 0.2f), onSurface = tone(seed, 0.10f, 0.1f),
        surfaceVariant = tone(seed, 0.88f, 0.2f), onSurfaceVariant = tone(seed, 0.30f, 0.2f),
        surfaceContainerLowest = tone(seed, 0.99f, 0.2f),
        surfaceContainerLow = tone(seed, 0.95f, 0.2f),
        surfaceContainer = tone(seed, 0.92f, 0.2f),
        surfaceContainerHigh = tone(seed, 0.89f, 0.2f),
        surfaceContainerHighest = tone(seed, 0.86f, 0.2f),
        outline = tone(seed, 0.45f, 0.15f), outlineVariant = tone(seed, 0.78f, 0.15f),
    )
}

private fun darkSchemeFromSeed(seed: Color): ColorScheme {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(seed.toArgb(), it) }
    val tertiary = Color(ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 60f) % 360f, hsl[1], 0.5f)))
    return darkColorScheme(
        primary = tone(seed, 0.80f), onPrimary = tone(seed, 0.20f),
        primaryContainer = tone(seed, 0.30f), onPrimaryContainer = tone(seed, 0.90f),
        secondary = tone(seed, 0.78f, 0.4f), onSecondary = tone(seed, 0.20f, 0.4f),
        secondaryContainer = tone(seed, 0.28f, 0.4f), onSecondaryContainer = tone(seed, 0.90f, 0.4f),
        tertiary = tone(tertiary, 0.80f), onTertiary = tone(tertiary, 0.20f),
        tertiaryContainer = tone(tertiary, 0.30f), onTertiaryContainer = tone(tertiary, 0.90f),
        background = tone(seed, 0.06f, 0.2f), onBackground = tone(seed, 0.90f, 0.1f),
        surface = tone(seed, 0.06f, 0.2f), onSurface = tone(seed, 0.90f, 0.1f),
        surfaceVariant = tone(seed, 0.25f, 0.2f), onSurfaceVariant = tone(seed, 0.80f, 0.2f),
        surfaceContainerLowest = tone(seed, 0.04f, 0.2f),
        surfaceContainerLow = tone(seed, 0.09f, 0.2f),
        surfaceContainer = tone(seed, 0.12f, 0.2f),
        surfaceContainerHigh = tone(seed, 0.16f, 0.2f),
        surfaceContainerHighest = tone(seed, 0.21f, 0.2f),
        outline = tone(seed, 0.55f, 0.15f), outlineVariant = tone(seed, 0.30f, 0.15f),
    )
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
fun LauncherTheme(seed: ThemeSeed, bannerSeed: Color? = null, mode: com.example.m3etvlauncher.data.ThemeMode = com.example.m3etvlauncher.data.ThemeMode.Dark, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = when {
        seed == ThemeSeed.Banner && bannerSeed != null -> schemeFromSeed(bannerSeed, mode)
        (seed == ThemeSeed.Dynamic || seed == ThemeSeed.Banner) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (mode == com.example.m3etvlauncher.data.ThemeMode.Light) androidx.compose.material3.dynamicLightColorScheme(context)
            else dynamicDarkColorScheme(context).let { if (mode == com.example.m3etvlauncher.data.ThemeMode.Black) it.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else it }
        seed == ThemeSeed.Dynamic || seed == ThemeSeed.Banner -> schemeFromSeed(Color(ThemeSeed.Violet.argb), mode)
        else -> schemeFromSeed(Color(seed.argb), mode)
    }.animated()
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = TvShapes,
        typography = TvTypography,
        content = content,
    )
}
