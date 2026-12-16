package com.qdash.ui.theme

import androidx.compose.ui.graphics.Color
import com.qdash.core.preferences.*
import com.qdash.ui.designsystem.tokens.ColorTokens
import org.junit.Assert.*
import org.junit.Test

class AppearanceConfigAndThemeTest {

    @Test
    fun appearanceConfig_jsonRoundTrip_preservesAllFieldsAndCustomThemes() {
        val original = AppearanceConfig(
            themeMode = PreferencesManager.ThemeMode.DARK,
            presetId = "user_1",
            customPrimaryArgb = 0xFF059669L,
            customSecondaryArgb = 0xFF0EA5E9L,
            surfaceTint = SurfaceTintStyle.WARM,
            amoledDark = true,
            cornerStyle = CornerStyle.ROUNDED,
            fontScalePreset = FontScalePreset.LARGE,
            cardBorderStyle = CardBorderStyle.SOFT,
            heroCardStyle = HeroCardStyle.ACCENT_GRADIENT,
            semanticPalette = SemanticColorPalette.COLORBLIND,
            savedCustomThemes = listOf(
                CustomThemePreset(
                    id = "user_1",
                    name = "ثيمي الأخضر",
                    primaryArgb = 0xFF059669L,
                    secondaryArgb = 0xFF0EA5E9L,
                    surfaceTint = SurfaceTintStyle.WARM,
                    heroCardStyle = HeroCardStyle.ACCENT_GRADIENT
                )
            )
        )

        val restored = AppearanceConfig.fromJsonString(original.toJsonString())
        assertEquals(original, restored)
    }

    @Test
    fun appearanceConfig_fromJsonString_handlesUnknownEnumsAndRejectsMalformed() {
        assertNull(AppearanceConfig.fromJsonString(""))
        assertNull(AppearanceConfig.fromJsonString("not-json"))
        assertNull(AppearanceConfig.fromJsonString("""{"unrelated": 123}"""))

        val withUnknown = """{"version":1,"themeMode":"UNKNOWN","surfaceTint":"FUTURE","semanticPalette":"X"}"""
        val parsed = AppearanceConfig.fromJsonString(withUnknown, PreferencesManager.ThemeMode.LIGHT)
        assertNotNull(parsed)
        assertEquals(PreferencesManager.ThemeMode.LIGHT, parsed!!.themeMode)
        assertEquals(SurfaceTintStyle.NEUTRAL, parsed.surfaceTint)
        assertEquals(SemanticColorPalette.CLASSIC, parsed.semanticPalette)
    }

    @Test
    fun hexFormattingAndParsing_roundTripsCleanly() {
        assertEquals("#059669", formatHexRgb(0xFF059669L))
        assertEquals(0xFF059669L, parseHexRgb("#059669"))
        assertEquals(0xFF059669L, parseHexRgb("059669"))
        assertNull(parseHexRgb("#12345"))
        assertNull(parseHexRgb("#ZZZZZZ"))
    }

    @Test
    fun adaptAccentForMode_keepsMonochromeAndExtremeColorsLegible() {
        // Dark charcoal flips to bright neutral on dark mode
        val darkMono = adaptAccentForMode(Color(0xFF191919), darkTheme = true)
        assertTrue("Expected high contrast for monochrome in dark mode", contrastRatio(darkMono, ColorTokens.SurfaceDark) >= 10f)

        // Very pale yellow darkens on light mode for legibility
        val lightYellow = adaptAccentForMode(Color(0xFFFFFF99), darkTheme = false)
        assertTrue("Expected legible contrast for pale color in light mode", contrastRatio(lightYellow, ColorTokens.SurfaceLight) >= 3.2f)

        // Very dark navy lifts on dark mode for legibility
        val darkNavy = adaptAccentForMode(Color(0xFF0A1438), darkTheme = true)
        assertTrue("Expected legible contrast for dark navy in dark mode", contrastRatio(darkNavy, ColorTokens.SurfaceDark) >= 4.5f)
    }

    @Test
    fun buildQdashColorScheme_preservesDefaultsAndAppliesAmoledAndCustomAccent() {
        val defaultLight = buildQdashColorScheme(AppearanceConfig(), darkTheme = false)
        assertEquals(ColorTokens.Primary, defaultLight.primary)

        val defaultDark = buildQdashColorScheme(AppearanceConfig(), darkTheme = true)
        assertEquals(DefaultDarkPrimary, defaultDark.primary)

        val amoledCustom = buildQdashColorScheme(
            AppearanceConfig(customPrimaryArgb = 0xFF059669L, amoledDark = true),
            darkTheme = true
        )
        assertEquals(Color(0xFF000000), amoledCustom.background)
        assertNotEquals(DefaultDarkPrimary, amoledCustom.primary)
        assertTrue(contrastRatio(amoledCustom.onPrimary, amoledCustom.primary) >= 4.5f)
    }

    @Test
    fun deriveHeroAndNetWorthGradients_keepWhiteTextAccessibleForBrightAccents() {
        val brightConfig = AppearanceConfig(
            presetId = AppearancePresets.CUSTOM_ID,
            customPrimaryArgb = 0xFFFEF08AL, // very bright yellow
            heroCardStyle = HeroCardStyle.ACCENT_GRADIENT
        )
        val heroStops = deriveHeroGradient(brightConfig, Color(0xFFFEF08A), darkTheme = false)
        assertEquals(2, heroStops.size)
        heroStops.forEach { stop ->
            assertTrue("Hero stop must contrast >= 6.0 with white, got ${contrastRatio(Color.White, stop)}", contrastRatio(Color.White, stop) >= 6.0f)
        }

        val netWorthStops = deriveNetWorthGradient(brightConfig, Color(0xFFFEF08A), darkTheme = true)
        netWorthStops.forEach { stop ->
            assertTrue(contrastRatio(Color.White, stop) >= 6.0f)
        }

        val classicHero = deriveHeroGradient(AppearanceConfig(heroCardStyle = HeroCardStyle.CLASSIC_CHARCOAL), Color.Red, darkTheme = false)
        assertEquals(listOf(Color(0xFF1E1E1E), Color(0xFF121212)), classicHero)
    }

    @Test
    fun deriveAiGradient_removesPurpleWhenCustomized() {
        val customConfig = AppearanceConfig(
            presetId = "emerald",
            customPrimaryArgb = 0xFF059669L,
            customSecondaryArgb = 0xFF0EA5E9L
        )
        val gradient = deriveAiGradient(customConfig, Color(0xFF059669), Color(0xFF0EA5E9))
        assertEquals(3, gradient.size)
        assertFalse(gradient.contains(Color(0xFF8B5CF6)))

        // Monochrome preset must produce strictly neutral stops (no purple/brown tint)
        val monoConfig = AppearanceConfig(
            presetId = "monochrome",
            customPrimaryArgb = 0xFF191919L,
            customSecondaryArgb = 0xFF52525BL
        )
        val monoGradient = deriveAiGradient(monoConfig, Color(0xFFE4E4E7), Color(0xFFA1A1AA))
        assertEquals(3, monoGradient.size)
        monoGradient.forEach { stop ->
            val sat = rgbToHsl(stop.red, stop.green, stop.blue)[1]
            assertTrue("Expected neutral stop saturation < 0.1, got $sat for ${formatHexRgb(stop)}", sat < 0.1f)
        }
    }

    @Test
    fun bestOnColor_prefersWhiteForReadableSaturatedAccentsAndDarkForLightAccents() {
        assertEquals(Color.White, bestOnColor(Color(0xFF3B82F6)))
        assertEquals(Color.White, bestOnColor(Color(0xFF059669)))
        assertEquals(Color(0xFF09090B), bestOnColor(Color(0xFFE4E4E7)))
        assertEquals(Color(0xFF09090B), bestOnColor(Color(0xFF34D399)))
    }
}
