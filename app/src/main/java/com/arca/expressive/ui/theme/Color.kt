package com.arca.expressive.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils
import com.arca.expressive.data.ContrastLevel

val SeedTeal = 0xFF006A6AL
val SeedIndigo = 0xFF3F51B5L
val SeedTerracotta = 0xFFB3261EL
val SeedEmerald = 0xFF1B6D38L
val SeedAmber = 0xFF8C5000L
val SeedPlum = 0xFF7D4E9AL

val PresetSeeds = listOf(
    "Teal" to SeedTeal,
    "Indigo" to SeedIndigo,
    "Emerald" to SeedEmerald,
    "Amber" to SeedAmber,
    "Plum" to SeedPlum,
    "Crimson" to SeedTerracotta
)

fun buildSeedColorScheme(
    seedArgb: Long,
    darkTheme: Boolean,
    contrastLevel: ContrastLevel
): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb.toInt(), hsl)
    val hue = hsl[0]
    val sat = hsl[1].coerceIn(0.35f, 0.85f)

    fun tone(h: Float, s: Float, l: Float): Color =
        Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

    val secondaryHue = (hue + 32f) % 360f
    val tertiaryHue = (hue + 145f) % 360f

    val base = if (darkTheme) {
        darkColorScheme(
            primary = tone(hue, sat, 0.78f),
            onPrimary = tone(hue, sat, 0.16f),
            primaryContainer = tone(hue, sat * 0.85f, 0.28f),
            onPrimaryContainer = tone(hue, sat, 0.92f),
            secondary = tone(secondaryHue, sat * 0.65f, 0.78f),
            onSecondary = tone(secondaryHue, sat * 0.65f, 0.18f),
            secondaryContainer = tone(secondaryHue, sat * 0.55f, 0.28f),
            onSecondaryContainer = tone(secondaryHue, sat * 0.65f, 0.90f),
            tertiary = tone(tertiaryHue, sat * 0.75f, 0.78f),
            onTertiary = tone(tertiaryHue, sat * 0.75f, 0.18f),
            tertiaryContainer = tone(tertiaryHue, sat * 0.65f, 0.28f),
            onTertiaryContainer = tone(tertiaryHue, sat * 0.75f, 0.90f),
            background = tone(hue, 0.08f, 0.07f),
            onBackground = tone(hue, 0.06f, 0.91f),
            surface = tone(hue, 0.08f, 0.07f),
            onSurface = tone(hue, 0.06f, 0.91f),
            surfaceVariant = tone(hue, 0.12f, 0.22f),
            onSurfaceVariant = tone(hue, 0.10f, 0.76f),
            surfaceContainerLowest = tone(hue, 0.08f, 0.04f),
            surfaceContainerLow = tone(hue, 0.08f, 0.10f),
            surfaceContainer = tone(hue, 0.09f, 0.12f),
            surfaceContainerHigh = tone(hue, 0.10f, 0.16f),
            surfaceContainerHighest = tone(hue, 0.11f, 0.20f),
            outline = tone(hue, 0.10f, 0.55f),
            outlineVariant = tone(hue, 0.10f, 0.26f)
        )
    } else {
        expressiveLightColorScheme().copy(
            primary = tone(hue, sat, 0.38f),
            onPrimary = Color.White,
            primaryContainer = tone(hue, sat * 0.9f, 0.88f),
            onPrimaryContainer = tone(hue, sat, 0.18f),
            secondary = tone(secondaryHue, sat * 0.6f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = tone(secondaryHue, sat * 0.55f, 0.89f),
            onSecondaryContainer = tone(secondaryHue, sat * 0.6f, 0.18f),
            tertiary = tone(tertiaryHue, sat * 0.7f, 0.40f),
            onTertiary = Color.White,
            tertiaryContainer = tone(tertiaryHue, sat * 0.6f, 0.89f),
            onTertiaryContainer = tone(tertiaryHue, sat * 0.7f, 0.18f),
            background = tone(hue, 0.10f, 0.98f),
            onBackground = tone(hue, 0.10f, 0.11f),
            surface = tone(hue, 0.10f, 0.98f),
            onSurface = tone(hue, 0.10f, 0.11f),
            surfaceVariant = tone(hue, 0.14f, 0.90f),
            onSurfaceVariant = tone(hue, 0.12f, 0.32f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = tone(hue, 0.10f, 0.95f),
            surfaceContainer = tone(hue, 0.11f, 0.93f),
            surfaceContainerHigh = tone(hue, 0.12f, 0.91f),
            surfaceContainerHighest = tone(hue, 0.13f, 0.88f),
            outline = tone(hue, 0.10f, 0.48f),
            outlineVariant = tone(hue, 0.10f, 0.78f)
        )
    }

    return applyContrast(base, darkTheme, contrastLevel)
}

fun applyContrast(
    scheme: ColorScheme,
    darkTheme: Boolean,
    contrastLevel: ContrastLevel
): ColorScheme {
    val boost = when (contrastLevel) {
        ContrastLevel.STANDARD -> return scheme
        ContrastLevel.MEDIUM -> 0.25f
        ContrastLevel.HIGH -> 0.55f
    }
    val fgTarget = if (darkTheme) Color.White else Color.Black
    val bgTarget = if (darkTheme) Color.Black else Color.White
    return scheme.copy(
        onSurface = lerp(scheme.onSurface, fgTarget, boost),
        onSurfaceVariant = lerp(scheme.onSurfaceVariant, fgTarget, boost),
        onPrimaryContainer = lerp(scheme.onPrimaryContainer, fgTarget, boost * 0.8f),
        onSecondaryContainer = lerp(scheme.onSecondaryContainer, fgTarget, boost * 0.8f),
        outline = lerp(scheme.outline, fgTarget, boost * 0.7f),
        surface = lerp(scheme.surface, bgTarget, boost * 0.35f)
    )
}
