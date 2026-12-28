package com.arca.expressive.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils
import com.arca.expressive.data.ContrastLevel

// Signature Arca Lime Palette
val SeedLime = 0xFFB8F229L
val SeedTeal = 0xFF006A6AL
val SeedIndigo = 0xFF3F51B5L
val SeedTerracotta = 0xFFB3261EL
val SeedEmerald = 0xFF1B6D38L
val SeedAmber = 0xFF8C5000L
val SeedPlum = 0xFF7D4E9AL

val PresetSeeds = listOf(
    "Lime" to SeedLime,
    "Emerald" to SeedEmerald,
    "Teal" to SeedTeal,
    "Indigo" to SeedIndigo,
    "Amber" to SeedAmber,
    "Plum" to SeedPlum,
    "Crimson" to SeedTerracotta
)

// Semantic status tokens matching Arca's signature palette
object ArcaSemanticColors {
    val LightSuccess = Color(0xFF1E7E34)
    val LightWarning = Color(0xFFB45309)
    val LightDanger = Color(0xFFC62828)

    val DarkSuccess = Color(0xFF5CE07B)
    val DarkWarning = Color(0xFFFBBF24)
    val DarkDanger = Color(0xFFFF6B6B)

    val LightLimeAccent = Color(0xFFB8F229)
    val LightLimeHover = Color(0xFFA3E018)
    val LightLimeText = Color(0xFF3B6300)
    val LightLimeSoft = Color(0xFFE9F9C6)
    val LightOnLime = Color(0xFF141F0D)

    val DarkLimeAccent = Color(0xFFC3FF38)
    val DarkLimeHover = Color(0xFFD2FF66)
    val DarkLimeSoft = Color(0xFF253614)
    val DarkOnLime = Color(0xFF0D110A)

    val BlackLimeSoft = Color(0xFF1A240E)
    val BlackOnLime = Color(0xFF000000)
}

/**
 * Hand-tuned signature Arca Lime light scheme.
 * Uses #3B6300 for text/icon primary roles (>= 6:1 contrast on light canvas)
 * and #B8F229 for high-impact primary containers with #141F0D ink.
 */
private val ArcaLimeLightScheme: ColorScheme = expressiveLightColorScheme().copy(
    primary = ArcaSemanticColors.LightLimeText,            // #3B6300
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = ArcaSemanticColors.LightLimeAccent, // #B8F229
    onPrimaryContainer = ArcaSemanticColors.LightOnLime,   // #141F0D
    secondary = Color(0xFF4A5A3E),                         // --text-secondary
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = ArcaSemanticColors.LightLimeSoft, // #E9F9C6
    onSecondaryContainer = Color(0xFF141F0D),              // --text-primary
    tertiary = ArcaSemanticColors.LightSuccess,            // #1E7E34
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDDF3E1),
    onTertiaryContainer = Color(0xFF0C3B17),
    background = Color(0xFFF7F9F4),                        // --bg-canvas
    onBackground = Color(0xFF141F0D),                      // --text-primary
    surface = Color(0xFFF7F9F4),                           // --bg-canvas
    onSurface = Color(0xFF141F0D),                         // --text-primary
    surfaceVariant = Color(0xFFEFF4E8),                    // --bg-elevated
    onSurfaceVariant = Color(0xFF4A5A3E),                  // --text-secondary
    surfaceContainerLowest = Color(0xFFFFFFFF),            // --bg-surface
    surfaceContainerLow = Color(0xFFFFFFFF),               // --bg-surface
    surfaceContainer = Color(0xFFEFF4E8),                  // --bg-elevated
    surfaceContainerHigh = Color(0xFFE7EFE0),
    surfaceContainerHighest = Color(0xFFDDE7D3),
    outline = Color(0xFF7D8C6D),
    outlineVariant = Color(0xFFD8E2CA),                    // --border
    error = ArcaSemanticColors.LightDanger,                // #C62828
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE4E4),
    onErrorContainer = Color(0xFF690D0D)
)

/**
 * Hand-tuned signature Arca Lime botanical dark scheme (#0D110A canvas).
 */
private val ArcaLimeDarkScheme: ColorScheme = darkColorScheme(
    primary = ArcaSemanticColors.DarkLimeAccent,           // #C3FF38
    onPrimary = ArcaSemanticColors.DarkOnLime,             // #0D110A
    primaryContainer = ArcaSemanticColors.DarkLimeSoft,    // #253614
    onPrimaryContainer = ArcaSemanticColors.DarkLimeAccent,// #C3FF38
    secondary = Color(0xFF9DB08E),                         // --text-secondary
    onSecondary = Color(0xFF0D110A),
    secondaryContainer = Color(0xFF1F2918),                // --bg-elevated
    onSecondaryContainer = Color(0xFFF1F6EA),              // --text-primary
    tertiary = ArcaSemanticColors.DarkSuccess,             // #5CE07B
    onTertiary = Color(0xFF07210D),
    tertiaryContainer = Color(0xFF15301C),
    onTertiaryContainer = Color(0xFF9DF0B1),
    background = Color(0xFF0D110A),                        // --bg-canvas
    onBackground = Color(0xFFF1F6EA),                      // --text-primary
    surface = Color(0xFF0D110A),                           // --bg-canvas
    onSurface = Color(0xFFF1F6EA),                         // --text-primary
    surfaceVariant = Color(0xFF1F2918),                    // --bg-elevated
    onSurfaceVariant = Color(0xFF9DB08E),                  // --text-secondary
    surfaceContainerLowest = Color(0xFF090C07),
    surfaceContainerLow = Color(0xFF151C10),               // --bg-surface
    surfaceContainer = Color(0xFF151C10),                  // --bg-surface
    surfaceContainerHigh = Color(0xFF1F2918),              // --bg-elevated
    surfaceContainerHighest = Color(0xFF283520),
    outline = Color(0xFF566B46),
    outlineVariant = Color(0xFF2C3B22),                    // --border
    error = ArcaSemanticColors.DarkDanger,                 // #FF6B6B
    onError = Color(0xFF2D0404),
    errorContainer = Color(0xFF4B1616),
    onErrorContainer = Color(0xFFFFC5C5)
)

/**
 * Hand-tuned signature Arca Lime AMOLED true-black scheme (#000000 canvas).
 */
private val ArcaLimeBlackScheme: ColorScheme = darkColorScheme(
    primary = ArcaSemanticColors.DarkLimeAccent,           // #C3FF38
    onPrimary = ArcaSemanticColors.BlackOnLime,            // #000000
    primaryContainer = ArcaSemanticColors.BlackLimeSoft,   // #1A240E
    onPrimaryContainer = ArcaSemanticColors.DarkLimeAccent,// #C3FF38
    secondary = Color(0xFFA3A3A3),                         // --text-secondary
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF141414),                // --bg-elevated
    onSecondaryContainer = Color(0xFFF5F5F5),              // --text-primary
    tertiary = ArcaSemanticColors.DarkSuccess,             // #5CE07B
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF0F2415),
    onTertiaryContainer = Color(0xFF9DF0B1),
    background = Color(0xFF000000),                        // --bg-canvas
    onBackground = Color(0xFFF5F5F5),                      // --text-primary
    surface = Color(0xFF000000),                           // --bg-canvas
    onSurface = Color(0xFFF5F5F5),                         // --text-primary
    surfaceVariant = Color(0xFF141414),                    // --bg-elevated
    onSurfaceVariant = Color(0xFFA3A3A3),                  // --text-secondary
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0A),               // --bg-surface
    surfaceContainer = Color(0xFF0A0A0A),                  // --bg-surface
    surfaceContainerHigh = Color(0xFF141414),              // --bg-elevated
    surfaceContainerHighest = Color(0xFF1F1F1F),
    outline = Color(0xFF525252),
    outlineVariant = Color(0xFF262626),                    // --border
    error = ArcaSemanticColors.DarkDanger,                 // #FF6B6B
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3E1212),
    onErrorContainer = Color(0xFFFFC5C5)
)

fun buildSeedColorScheme(
    seedArgb: Long,
    darkTheme: Boolean,
    blackTheme: Boolean = false,
    contrastLevel: ContrastLevel
): ColorScheme {
    val base = if (seedArgb == SeedLime) {
        when {
            blackTheme -> ArcaLimeBlackScheme
            darkTheme -> ArcaLimeDarkScheme
            else -> ArcaLimeLightScheme
        }
    } else {
        buildGeneratedSeedScheme(seedArgb, darkTheme, blackTheme)
    }
    return applyContrast(base, darkTheme || blackTheme, contrastLevel)
}

private fun buildGeneratedSeedScheme(
    seedArgb: Long,
    darkTheme: Boolean,
    blackTheme: Boolean
): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seedArgb.toInt(), hsl)
    val hue = hsl[0]
    val sat = hsl[1].coerceIn(0.35f, 0.85f)

    fun tone(h: Float, s: Float, l: Float): Color =
        Color(ColorUtils.HSLToColor(floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

    val secondaryHue = (hue + 32f) % 360f
    val tertiaryHue = (hue + 145f) % 360f

    return if (darkTheme || blackTheme) {
        val bg = if (blackTheme) Color.Black else tone(hue, 0.08f, 0.07f)
        val low = if (blackTheme) Color(0xFF0A0A0A) else tone(hue, 0.08f, 0.10f)
        val med = if (blackTheme) Color(0xFF0E0E0E) else tone(hue, 0.09f, 0.12f)
        val high = if (blackTheme) Color(0xFF141414) else tone(hue, 0.10f, 0.16f)
        val highest = if (blackTheme) Color(0xFF1F1F1F) else tone(hue, 0.11f, 0.20f)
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
            background = bg,
            onBackground = tone(hue, 0.06f, 0.91f),
            surface = bg,
            onSurface = tone(hue, 0.06f, 0.91f),
            surfaceVariant = high,
            onSurfaceVariant = tone(hue, 0.10f, 0.76f),
            surfaceContainerLowest = bg,
            surfaceContainerLow = low,
            surfaceContainer = med,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
            outline = tone(hue, 0.10f, 0.55f),
            outlineVariant = if (blackTheme) Color(0xFF262626) else tone(hue, 0.10f, 0.26f)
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
}

fun applyBlackSurface(scheme: ColorScheme): ColorScheme = scheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF141414),
    surfaceContainerHighest = Color(0xFF1F1F1F),
    outlineVariant = Color(0xFF262626)
)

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
