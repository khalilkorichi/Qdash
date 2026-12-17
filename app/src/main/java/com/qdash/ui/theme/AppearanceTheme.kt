package com.qdash.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.qdash.core.preferences.AppearanceConfig
import com.qdash.core.preferences.CardBorderStyle
import com.qdash.core.preferences.CornerStyle
import com.qdash.core.preferences.HeroCardStyle
import com.qdash.core.preferences.SemanticColorPalette
import com.qdash.core.preferences.SurfaceTintStyle
import com.qdash.ui.designsystem.tokens.ColorTokens
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Immutable
data class SemanticColors(
    val income: Color,
    val expense: Color,
    val incomeContainer: Color,
    val expenseContainer: Color
)

val LocalAppearanceConfig = compositionLocalOf { AppearanceConfig() }

val LocalSemanticColors = compositionLocalOf {
    SemanticColors(
        income = ColorTokens.Success,
        expense = ColorTokens.Danger,
        incomeContainer = ColorTokens.Success.copy(alpha = 0.14f),
        expenseContainer = ColorTokens.Danger.copy(alpha = 0.14f)
    )
}

internal val DefaultDarkPrimary = Color(0xFF818CF8)
internal val DefaultDarkPrimaryContainer = Color(0xFF312E81)
internal val DefaultDarkOnPrimaryContainer = Color(0xFFE0E7FF)
internal val DefaultDarkSecondary = Color(0xFF38BDF8)
internal val DefaultLightSecondary = ColorTokens.Info

fun formatHexRgb(argb: Long): String {
    val rgb = (argb and 0x00FFFFFFL).toInt()
    return String.format(Locale.US, "#%06X", rgb)
}

fun formatHexRgb(color: Color): String = formatHexRgb(color.toArgb().toLong() and 0xFFFFFFFFL)

fun parseHexRgb(raw: String): Long? {
    val cleaned = raw.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    val parsed = cleaned.toLongOrNull(16) ?: return null
    return 0xFF000000L or parsed
}

fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return ((lighter + 0.05f) / (darker + 0.05f))
}

fun bestOnColor(background: Color): Color {
    val white = Color.White
    val dark = Color(0xFF09090B)
    // Prefer white on mid-tone saturated accents (e.g. #3B82F6, #059669) once WCAG UI contrast (>= 3.2) is met
    return if (contrastRatio(white, background) >= 3.2f) white else dark
}

/**
 * Pure-Kotlin RGB (0..1) to HSL (H: 0..360, S: 0..1, L: 0..1) conversion.
 */
fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val l = (maxC + minC) / 2f
    if (delta < 1e-5f) return floatArrayOf(0f, 0f, l)
    val s = if (l < 0.5f) delta / (maxC + minC) else delta / (2f - maxC - minC)
    val hRaw = when (maxC) {
        r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    }
    return floatArrayOf((hRaw * 60f).coerceIn(0f, 360f), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

fun hslToColor(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val light = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * light - 1f)) * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = light - c / 2f
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f)
    )
}

fun rgbToHsv(r: Float, g: Float, b: Float): FloatArray {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val v = maxC
    val s = if (maxC < 1e-5f) 0f else delta / maxC
    if (delta < 1e-5f) return floatArrayOf(0f, s, v)
    val hRaw = when (maxC) {
        r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    }
    return floatArrayOf((hRaw * 60f).coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
}

fun hsvToColor(h: Float, s: Float, v: Float, alpha: Float = 1f): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val value = v.coerceIn(0f, 1f)
    val c = value * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = value - c
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f)
    )
}

/**
 * Adapts any user-chosen seed accent so icons, text, and buttons remain legible
 * on light and dark surfaces (and flips neutral charcoal/white cleanly).
 */
fun adaptAccentForMode(seed: Color, darkTheme: Boolean, surface: Color = if (darkTheme) ColorTokens.SurfaceDark else ColorTokens.SurfaceLight): Color {
    val hsl = rgbToHsl(seed.red, seed.green, seed.blue)
    val h = hsl[0]
    val s = hsl[1]
    val l = hsl[2]

    // Neutral monochrome colors (e.g. Notion #191919 charcoal or light zinc)
    if (s < 0.08f) {
        return if (darkTheme) {
            if (l < 0.55f) Color(0xFFE4E4E7) else seed
        } else {
            if (l > 0.45f) Color(0xFF191919) else seed
        }
    }

    return if (darkTheme) {
        val targetS = min(s, 0.86f).coerceAtLeast(0.42f)
        var targetL = l.coerceIn(0.62f, 0.78f)
        var candidate = hslToColor(h, targetS, targetL)
        while (contrastRatio(candidate, surface) < 4.5f && targetL < 0.88f) {
            targetL += 0.03f
            candidate = hslToColor(h, targetS, targetL)
        }
        candidate
    } else {
        if (contrastRatio(seed, surface) >= 3.2f) {
            seed
        } else {
            val targetS = s.coerceAtLeast(0.35f)
            var targetL = l.coerceAtMost(0.46f)
            var candidate = hslToColor(h, targetS, targetL)
            while (contrastRatio(candidate, surface) < 3.6f && targetL > 0.24f) {
                targetL -= 0.03f
                candidate = hslToColor(h, targetS, targetL)
            }
            candidate
        }
    }
}

private data class SurfacePalette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color
)

private fun resolveSurfacePalette(config: AppearanceConfig, darkTheme: Boolean, accentSeed: Color): SurfacePalette {
    val base = if (darkTheme && config.amoledDark) {
        SurfacePalette(
            background = Color(0xFF000000),
            surface = Color(0xFF0A0A0C),
            surfaceVariant = Color(0xFF141417),
            outline = Color(0xFF232328),
            outlineVariant = Color(0xFF18181B),
            onBackground = Color(0xFFF4F4F5),
            onSurface = Color(0xFFF4F4F5),
            onSurfaceVariant = Color(0xFFA1A1AA)
        )
    } else if (darkTheme) {
        when (config.surfaceTint) {
            SurfaceTintStyle.WARM -> SurfacePalette(
                background = Color(0xFF0C0A09),
                surface = Color(0xFF161311),
                surfaceVariant = Color(0xFF211C19),
                outline = Color(0xFF312A26),
                outlineVariant = Color(0xFF241F1C),
                onBackground = Color(0xFFFAF8F5),
                onSurface = Color(0xFFFAF8F5),
                onSurfaceVariant = Color(0xFFA8A29E)
            )
            SurfaceTintStyle.COOL -> SurfacePalette(
                background = Color(0xFF080C12),
                surface = Color(0xFF101620),
                surfaceVariant = Color(0xFF1A2230),
                outline = Color(0xFF273244),
                outlineVariant = Color(0xFF1D2635),
                onBackground = Color(0xFFF1F5F9),
                onSurface = Color(0xFFF1F5F9),
                onSurfaceVariant = Color(0xFF94A3B8)
            )
            else -> SurfacePalette(
                background = ColorTokens.BackgroundDark,
                surface = ColorTokens.SurfaceDark,
                surfaceVariant = ColorTokens.CardDark,
                outline = ColorTokens.BorderDark,
                outlineVariant = ColorTokens.DividerDark,
                onBackground = Color(0xFFF4F4F5),
                onSurface = Color(0xFFF4F4F5),
                onSurfaceVariant = Color(0xFFA1A1AA)
            )
        }
    } else {
        when (config.surfaceTint) {
            SurfaceTintStyle.WARM -> SurfacePalette(
                background = Color(0xFFFDFBF7),
                surface = Color(0xFFFFFEFB),
                surfaceVariant = Color(0xFFF6F1E9),
                outline = Color(0xFFE7DFD3),
                outlineVariant = Color(0xFFEDE6DC),
                onBackground = Color(0xFF1C1917),
                onSurface = Color(0xFF1C1917),
                onSurfaceVariant = Color(0xFF6B6259)
            )
            SurfaceTintStyle.COOL -> SurfacePalette(
                background = Color(0xFFF7FAFC),
                surface = Color(0xFFFFFFFF),
                surfaceVariant = Color(0xFFEEF3F8),
                outline = Color(0xFFDCE5EF),
                outlineVariant = Color(0xFFE5ECF4),
                onBackground = Color(0xFF0F172A),
                onSurface = Color(0xFF0F172A),
                onSurfaceVariant = Color(0xFF526071)
            )
            else -> SurfacePalette(
                background = ColorTokens.BackgroundLight,
                surface = ColorTokens.SurfaceLight,
                surfaceVariant = ColorTokens.CardLight,
                outline = ColorTokens.BorderLight,
                outlineVariant = ColorTokens.BorderLight,
                onBackground = Color(0xFF0F0F1A),
                onSurface = Color(0xFF0F0F1A),
                onSurfaceVariant = Color(0xFF5A5A75)
            )
        }
    }

    val tinted = if (config.surfaceTint == SurfaceTintStyle.ACCENT && !(darkTheme && config.amoledDark)) {
        val bgRatio = if (darkTheme) 0.06f else 0.045f
        val surfRatio = if (darkTheme) 0.08f else 0.02f
        val varRatio = if (darkTheme) 0.11f else 0.07f
        val outRatio = if (darkTheme) 0.18f else 0.16f
        base.copy(
            background = lerp(base.background, accentSeed, bgRatio),
            surface = lerp(base.surface, accentSeed, surfRatio),
            surfaceVariant = lerp(base.surfaceVariant, accentSeed, varRatio),
            outline = lerp(base.outline, accentSeed, outRatio),
            outlineVariant = lerp(base.outlineVariant, accentSeed, outRatio * 0.7f)
        )
    } else if (config.surfaceTint == SurfaceTintStyle.ACCENT && darkTheme && config.amoledDark) {
        // Keep background pure black on AMOLED, softly tint elevated cards & borders
        base.copy(
            surfaceVariant = lerp(base.surfaceVariant, accentSeed, 0.08f),
            outline = lerp(base.outline, accentSeed, 0.18f)
        )
    } else {
        base
    }

    return if (config.cardBorderStyle == CardBorderStyle.SOFT) {
        tinted.copy(
            outline = tinted.outline.copy(alpha = if (darkTheme) 0.55f else 0.65f),
            outlineVariant = tinted.outlineVariant.copy(alpha = if (darkTheme) 0.45f else 0.55f)
        )
    } else {
        tinted
    }
}

fun buildSemanticColors(palette: SemanticColorPalette, darkTheme: Boolean): SemanticColors {
    val income = Color(if (darkTheme) palette.darkIncomeArgb else palette.lightIncomeArgb)
    val expense = Color(if (darkTheme) palette.darkExpenseArgb else palette.lightExpenseArgb)
    val alpha = if (darkTheme) 0.18f else 0.12f
    return SemanticColors(
        income = income,
        expense = expense,
        incomeContainer = income.copy(alpha = alpha),
        expenseContainer = expense.copy(alpha = alpha)
    )
}

fun buildQdashColorScheme(config: AppearanceConfig, darkTheme: Boolean): ColorScheme {
    val accentSeed = config.customPrimaryArgb?.let(::Color)
        ?: if (darkTheme) DefaultDarkPrimary else ColorTokens.Primary
    val surfaces = resolveSurfacePalette(config, darkTheme, accentSeed)

    val primary = if (config.customPrimaryArgb != null) {
        adaptAccentForMode(Color(config.customPrimaryArgb), darkTheme, surfaces.surface)
    } else {
        if (darkTheme) DefaultDarkPrimary else ColorTokens.Primary
    }

    val onPrimary = if (config.customPrimaryArgb != null) {
        bestOnColor(primary)
    } else {
        if (darkTheme) Color(0xFF09090B) else Color.White
    }

    val (primaryContainer, onPrimaryContainer) = if (config.customPrimaryArgb != null) {
        val hsl = rgbToHsl(primary.red, primary.green, primary.blue)
        if (darkTheme) {
            val container = if (hsl[1] < 0.08f) Color(0xFF27272A) else hslToColor(hsl[0], min(hsl[1], 0.55f), 0.22f)
            val onContainer = if (hsl[1] < 0.08f) Color(0xFFF4F4F5) else hslToColor(hsl[0], min(hsl[1], 0.65f), 0.88f)
            container to onContainer
        } else {
            val container = if (hsl[1] < 0.08f) Color(0xFFEDEDEB) else lerp(Color.White, primary, 0.14f)
            val onContainer = if (hsl[1] < 0.08f) Color(0xFF0F0F0F) else hslToColor(hsl[0], hsl[1].coerceAtLeast(0.4f), 0.20f)
            container to onContainer
        }
    } else {
        if (darkTheme) {
            DefaultDarkPrimaryContainer to DefaultDarkOnPrimaryContainer
        } else {
            surfaces.surfaceVariant to ColorTokens.PrimaryDark
        }
    }

    val secondary = if (config.customSecondaryArgb != null) {
        adaptAccentForMode(Color(config.customSecondaryArgb), darkTheme, surfaces.surface)
    } else {
        if (darkTheme) DefaultDarkSecondary else DefaultLightSecondary
    }
    val onSecondary = bestOnColor(secondary)
    val secondaryContainer = if (darkTheme) {
        lerp(surfaces.surfaceVariant, secondary, 0.24f)
    } else {
        lerp(Color.White, secondary, 0.16f)
    }
    val onSecondaryContainer = bestOnColor(secondaryContainer)

    val tertiary = if (darkTheme) Color(0xFFFBBF24) else ColorTokens.Warning
    val errorColor = if (config.semanticPalette == SemanticColorPalette.COLORBLIND) {
        Color(if (darkTheme) SemanticColorPalette.COLORBLIND.darkExpenseArgb else SemanticColorPalette.COLORBLIND.lightExpenseArgb)
    } else {
        if (darkTheme) ColorTokens.DangerDark else ColorTokens.Danger
    }

    val onTertiary = bestOnColor(tertiary)
    val onError = bestOnColor(errorColor)

    return if (darkTheme) {
        val surfaceContainer = lerp(surfaces.surface, surfaces.surfaceVariant, 0.6f)
        val surfaceContainerHighest = lerp(surfaces.surfaceVariant, surfaces.onSurface, if (config.amoledDark) 0.04f else 0.07f)
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = Color(0xFF2D2512),
            onTertiaryContainer = Color(0xFFFDE68A),
            background = surfaces.background,
            surface = surfaces.surface,
            surfaceVariant = surfaces.surfaceVariant,
            surfaceContainerLowest = surfaces.background,
            surfaceContainerLow = surfaces.surface,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaces.surfaceVariant,
            surfaceContainerHighest = surfaceContainerHighest,
            onBackground = surfaces.onBackground,
            onSurface = surfaces.onSurface,
            onSurfaceVariant = surfaces.onSurfaceVariant,
            outline = surfaces.outline,
            outlineVariant = surfaces.outlineVariant,
            error = errorColor,
            onError = onError
        )
    } else {
        val surfaceContainerHigh = lerp(surfaces.surfaceVariant, surfaces.outline, 0.45f)
        val surfaceContainerHighest = lerp(surfaces.surfaceVariant, surfaces.outline, 0.8f)
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = Color(0xFFFEF3C7),
            onTertiaryContainer = Color(0xFF78350F),
            background = surfaces.background,
            surface = surfaces.surface,
            surfaceVariant = surfaces.surfaceVariant,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = surfaces.background,
            surfaceContainer = surfaces.surfaceVariant,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            onBackground = surfaces.onBackground,
            onSurface = surfaces.onSurface,
            onSurfaceVariant = surfaces.onSurfaceVariant,
            outline = surfaces.outline,
            outlineVariant = surfaces.outlineVariant,
            error = errorColor,
            onError = onError
        )
    }
}

/**
 * Computes a rich dark gradient for hero balance cards that always keeps white text legible.
 */
fun deriveHeroGradient(config: AppearanceConfig, primary: Color, darkTheme: Boolean): List<Color> {
    if (config.heroCardStyle == HeroCardStyle.CLASSIC_CHARCOAL) {
        return listOf(Color(0xFF1E1E1E), Color(0xFF121212))
    }
    val seed = config.customPrimaryArgb?.let(::Color) ?: primary
    return buildAccessibleDarkCardGradient(seed, darkTheme && config.amoledDark)
}

/**
 * Replaces the fixed dark-indigo gradient on the Accounts Net Worth hero card
 * while preserving strong contrast for white text across any user-picked accent.
 */
fun deriveNetWorthGradient(config: AppearanceConfig, primary: Color, darkTheme: Boolean): List<Color> {
    if (config.isDefaultAccent) {
        return if (darkTheme) {
            listOf(Color(0xFF4338CA), Color(0xFF1E1B4B))
        } else {
            listOf(primary, primary)
        }
    }
    val seed = config.customPrimaryArgb?.let(::Color) ?: primary
    return buildAccessibleDarkCardGradient(seed, darkTheme && config.amoledDark)
}

private fun buildAccessibleDarkCardGradient(seed: Color, isAmoled: Boolean): List<Color> {
    val hsl = rgbToHsl(seed.red, seed.green, seed.blue)
    if (hsl[1] < 0.08f) {
        return if (isAmoled) {
            listOf(Color(0xFF1C1C20), Color(0xFF0C0C0E))
        } else {
            listOf(Color(0xFF27272A), Color(0xFF121215))
        }
    }
    val topSat = hsl[1].coerceIn(0.45f, 0.78f)
    val bottomSat = (topSat * 0.85f).coerceAtLeast(0.35f)
    var topL = if (isAmoled) 0.24f else 0.28f
    var top = hslToColor(hsl[0], topSat, topL)
    while (contrastRatio(Color.White, top) < 6.0f && topL > 0.14f) {
        topL -= 0.02f
        top = hslToColor(hsl[0], topSat, topL)
    }
    val bottomL = (topL - 0.13f).coerceAtLeast(0.09f)
    val bottom = hslToColor((hsl[0] + 10f) % 360f, bottomSat, bottomL)
    return listOf(top, bottom)
}

fun deriveAiGradient(config: AppearanceConfig, primary: Color, secondary: Color): List<Color> {
    if (config.isDefaultAccent) {
        return listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF10B981))
    }
    val hsl = rgbToHsl(primary.red, primary.green, primary.blue)
    val secHsl = rgbToHsl(secondary.red, secondary.green, secondary.blue)
    val primaryNeutral = hsl[1] < 0.08f
    val secondaryNeutral = secHsl[1] < 0.08f

    if (primaryNeutral && secondaryNeutral) {
        return listOf(Color(0xFF18181B), Color(0xFF3F3F46), Color(0xFF71717A))
    }
    if (primaryNeutral) {
        val baseHue = secHsl[0]
        val baseSat = secHsl[1].coerceIn(0.50f, 0.82f)
        return listOf(
            Color(0xFF27272A),
            hslToColor(baseHue, baseSat, 0.44f),
            hslToColor((baseHue + 22f) % 360f, baseSat * 0.9f, 0.42f)
        )
    }
    val first = hslToColor(hsl[0], hsl[1].coerceIn(0.55f, 0.85f), hsl[2].coerceIn(0.38f, 0.56f))
    if (secondaryNeutral) {
        return listOf(
            first,
            hslToColor((hsl[0] + 18f) % 360f, (hsl[1] * 0.7f).coerceIn(0.25f, 0.65f), 0.40f),
            Color(0xFF3F3F46)
        )
    }
    val second = hslToColor(secHsl[0], secHsl[1].coerceIn(0.50f, 0.85f), secHsl[2].coerceIn(0.40f, 0.56f))
    val third = hslToColor((secHsl[0] + 24f) % 360f, secHsl[1].coerceIn(0.45f, 0.80f), 0.42f)
    return listOf(first, second, third)
}

@Immutable
private data class ScaledCornerSize(
    val original: CornerSize,
    val multiplier: Float
) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float {
        val raw = original.toPx(shapeSize, density)
        if (raw <= 0f) return 0f
        val minDim = min(shapeSize.width, shapeSize.height)
        // Preserve circular / pill shapes
        if (minDim > 0f && raw >= minDim * 0.45f) return raw
        val minPx = with(density) { 2.dp.toPx() }
        val maxPx = if (minDim > 0f) min(minDim * 0.45f, with(density) { 30.dp.toPx() }) else with(density) { 30.dp.toPx() }
        return (raw * multiplier).coerceIn(minPx, maxPx)
    }
}

fun CornerStyle.scaleShape(shape: RoundedCornerShape): RoundedCornerShape {
    if (this == CornerStyle.MEDIUM) return shape
    val multiplier = factor
    return RoundedCornerShape(
        topStart = ScaledCornerSize(shape.topStart, multiplier),
        topEnd = ScaledCornerSize(shape.topEnd, multiplier),
        bottomEnd = ScaledCornerSize(shape.bottomEnd, multiplier),
        bottomStart = ScaledCornerSize(shape.bottomStart, multiplier)
    )
}

fun buildQdashShapes(cornerStyle: CornerStyle): Shapes = Shapes(
    extraSmall = cornerStyle.scaleShape(RoundedCornerShape(4.dp)),
    small = cornerStyle.scaleShape(RoundedCornerShape(8.dp)),
    medium = cornerStyle.scaleShape(RoundedCornerShape(12.dp)),
    large = cornerStyle.scaleShape(RoundedCornerShape(16.dp)),
    extraLarge = cornerStyle.scaleShape(RoundedCornerShape(24.dp))
)
