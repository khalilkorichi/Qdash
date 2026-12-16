package com.qdash.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.qdash.ui.designsystem.tokens.ColorTokens

/**
 * Reliable dark-theme indicator for design-system components, replacing brittle
 * color-equality checks against BackgroundLight.
 */
val LocalIsDarkTheme = compositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF818CF8), // Vibrant Indigo-400 for dark mode buttons/actions
    onPrimary = Color(0xFF09090B), // Slate-950 for contrast on primary buttons
    primaryContainer = Color(0xFF312E81), // Deep Indigo-900 container
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF38BDF8), // Pastel Info/Secondary Blue
    onSecondary = Color(0xFF09090B),
    secondaryContainer = Color(0xFF232329), // Neutral zinc container (prevents default M3 purple chips)
    onSecondaryContainer = Color(0xFFF4F4F5),
    tertiary = Color(0xFFFBBF24), // Pastel Warning/Savings Amber
    onTertiary = Color(0xFF09090B),
    tertiaryContainer = Color(0xFF2D2512),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceVariant = CardDark,
    surfaceContainerLowest = Color(0xFF09090B),
    surfaceContainerLow = Color(0xFF121214),
    surfaceContainer = Color(0xFF18181B),
    surfaceContainerHigh = Color(0xFF1C1C1F),
    surfaceContainerHighest = ColorTokens.ElevatedSurfaceDark,
    onBackground = Color(0xFFF4F4F5), // Off-white Zinc-50
    onSurface = Color(0xFFF4F4F5), // Off-white Zinc-50
    onSurfaceVariant = Color(0xFFA1A1AA), // Zinc-400 secondary text
    outline = ColorTokens.BorderDark,
    outlineVariant = ColorTokens.DividerDark,
    error = Color(0xFFF87171), // Pastel Danger/Error Red
    onError = Color(0xFF09090B)
)

private val LightColorScheme = lightColorScheme(
    primary = Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF1F1EE),
    onPrimaryContainer = PrimaryDark,
    secondary = TransferBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEEEEC), // Neutral Notion stone container (prevents default M3 purple chips/pills)
    onSecondaryContainer = Color(0xFF191919),
    tertiary = SavingsAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = BackgroundLight,
    surface = SurfaceLight,
    surfaceVariant = CardLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFA),
    surfaceContainer = Color(0xFFF5F5F2),
    surfaceContainerHigh = Color(0xFFF0F0EC),
    surfaceContainerHighest = Color(0xFFE9E9E4),
    onBackground = Color(0xFF0F0F1A),
    onSurface = Color(0xFF0F0F1A),
    onSurfaceVariant = Color(0xFF5A5A6E),
    outline = ColorTokens.BorderLight,
    outlineVariant = ColorTokens.BorderLight,
    error = ExpenseRed,
    onError = Color.White
)

@Composable
fun KdachTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set false to ensure premium branding colors are consistent
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
