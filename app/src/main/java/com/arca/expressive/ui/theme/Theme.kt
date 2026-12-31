package com.arca.expressive.ui.theme

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.BackgroundStyle
import com.arca.expressive.data.FontScaleOption
import java.util.Locale

val LocalArcaLocaleResources = staticCompositionLocalOf<Resources?> { null }

/**
 * Reads a localized string using the active in-app language without overriding
 * `LocalContext` (which would break Hilt ViewModel & Activity lookups).
 */
@Composable
fun arcaString(@StringRes id: Int): String {
    val localized = LocalArcaLocaleResources.current
    return remember(localized, id) {
        localized?.let { runCatching { it.getString(id) }.getOrNull() }
    } ?: stringResource(id)
}

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val SnappyMotionScheme = object : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@Composable
fun ArcaTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val blackTheme = settings.darkModeOverride == 3
    val darkTheme = when (settings.darkModeOverride) {
        1 -> false
        2 -> true
        3 -> true
        else -> systemDark
    }
    val context = LocalContext.current

    val rawScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (blackTheme) applyBlackSurface(dynamic) else dynamic
        }
        else -> buildSeedColorScheme(
            seedArgb = settings.seedColorArgb,
            darkTheme = darkTheme,
            blackTheme = blackTheme,
            contrastLevel = settings.contrastLevel
        )
    }

    val baseScheme = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        applyContrast(rawScheme, darkTheme, settings.contrastLevel)
    } else {
        rawScheme
    }

    val colorScheme = when (settings.backgroundStyle) {
        BackgroundStyle.ELEVATED -> baseScheme.copy(background = baseScheme.surfaceContainerLow)
        BackgroundStyle.PURE_SURFACE -> baseScheme.copy(background = baseScheme.surface)
        else -> baseScheme
    }

    val fontScaleMultiplier = when (settings.fontScale) {
        FontScaleOption.SMALL -> 0.88f
        FontScaleOption.NORMAL -> 1.0f
        FontScaleOption.LARGE -> 1.14f
    }
    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * fontScaleMultiplier
    )

    val baseConfig = LocalConfiguration.current
    val localizedResources = remember(settings.appLanguage, baseConfig, context) {
        if (settings.appLanguage == "SYSTEM") {
            null
        } else {
            runCatching {
                val locale = Locale.forLanguageTag(settings.appLanguage)
                val config = Configuration(baseConfig).apply {
                    setLocale(locale)
                }
                context.createConfigurationContext(config).resources
            }.getOrNull()
        }
    }

    CompositionLocalProvider(
        LocalArcaLocaleResources provides localizedResources,
        LocalDensity provides scaledDensity
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (settings.animationsEnabled) MotionScheme.expressive() else SnappyMotionScheme,
            shapes = ExpressiveShapes,
            typography = ExpressiveTypography,
            content = content
        )
    }
}
