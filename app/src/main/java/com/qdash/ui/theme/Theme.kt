package com.qdash.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.qdash.core.preferences.AppearanceConfig

/**
 * Reliable dark-theme indicator for design-system components, replacing brittle
 * color-equality checks against BackgroundLight.
 */
val LocalIsDarkTheme = compositionLocalOf { false }

@Composable
fun KdachTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set false to ensure premium branding colors are consistent
    appearanceConfig: AppearanceConfig = AppearanceConfig(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> remember(appearanceConfig, darkTheme) {
            buildQdashColorScheme(appearanceConfig, darkTheme)
        }
    }

    val semanticColors = remember(appearanceConfig.semanticPalette, darkTheme) {
        buildSemanticColors(appearanceConfig.semanticPalette, darkTheme)
    }
    val shapes = remember(appearanceConfig.cornerStyle) {
        buildQdashShapes(appearanceConfig.cornerStyle)
    }
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, appearanceConfig.fontScalePreset) {
        if (appearanceConfig.fontScalePreset.scale == 1.0f) {
            baseDensity
        } else {
            Density(
                density = baseDensity.density,
                fontScale = (baseDensity.fontScale * appearanceConfig.fontScalePreset.scale).coerceIn(0.75f, 1.8f)
            )
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAppearanceConfig provides appearanceConfig,
        LocalSemanticColors provides semanticColors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = Typography,
            content = content
        )
    }
}
