package com.qdash.presentation.settings

import com.qdash.core.preferences.AppearanceConfig
import com.qdash.core.preferences.AppearancePresets
import com.qdash.core.preferences.BuiltInThemePreset
import com.qdash.core.preferences.CardBorderStyle
import com.qdash.core.preferences.CornerStyle
import com.qdash.core.preferences.CustomThemePreset
import com.qdash.core.preferences.FontScalePreset
import com.qdash.core.preferences.HeroCardStyle
import com.qdash.core.preferences.PreferencesManager
import com.qdash.core.preferences.SemanticColorPalette
import com.qdash.core.preferences.SurfaceTintStyle
import java.util.UUID

private fun SettingsViewModel.updateAppearance(transform: (AppearanceConfig) -> AppearanceConfig) {
    val updated = transform(_uiState.value.appearanceConfig)
    preferencesManager.updateAppearanceConfig(updated)
}

fun SettingsViewModel.updateThemeMode(mode: PreferencesManager.ThemeMode) {
    updateAppearance { it.copy(themeMode = mode) }
}

fun SettingsViewModel.applyBuiltInPreset(preset: BuiltInThemePreset) {
    updateAppearance {
        it.copy(
            presetId = preset.id,
            customPrimaryArgb = preset.primaryArgb,
            customSecondaryArgb = preset.secondaryArgb,
            surfaceTint = preset.surfaceTint,
            heroCardStyle = preset.heroCardStyle
        )
    }
}

fun SettingsViewModel.applyCustomPreset(preset: CustomThemePreset) {
    updateAppearance {
        it.copy(
            presetId = preset.id,
            customPrimaryArgb = preset.primaryArgb,
            customSecondaryArgb = preset.secondaryArgb,
            surfaceTint = preset.surfaceTint,
            heroCardStyle = preset.heroCardStyle
        )
    }
}

fun SettingsViewModel.setCustomPrimaryColor(argb: Long) {
    updateAppearance {
        it.copy(
            presetId = AppearancePresets.CUSTOM_ID,
            customPrimaryArgb = argb
        )
    }
}

fun SettingsViewModel.setCustomSecondaryColor(argb: Long) {
    updateAppearance {
        it.copy(
            presetId = AppearancePresets.CUSTOM_ID,
            customSecondaryArgb = argb
        )
    }
}

fun SettingsViewModel.setSurfaceTint(tint: SurfaceTintStyle) {
    updateAppearance { it.copy(surfaceTint = tint) }
}

fun SettingsViewModel.setAmoledDark(enabled: Boolean) {
    updateAppearance { it.copy(amoledDark = enabled) }
}

fun SettingsViewModel.setCornerStyle(style: CornerStyle) {
    updateAppearance { it.copy(cornerStyle = style) }
}

fun SettingsViewModel.setFontScalePreset(preset: FontScalePreset) {
    updateAppearance { it.copy(fontScalePreset = preset) }
}

fun SettingsViewModel.setCardBorderStyle(style: CardBorderStyle) {
    updateAppearance { it.copy(cardBorderStyle = style) }
}

fun SettingsViewModel.setHeroCardStyle(style: HeroCardStyle) {
    updateAppearance { it.copy(heroCardStyle = style) }
}

fun SettingsViewModel.setSemanticPalette(palette: SemanticColorPalette) {
    updateAppearance { it.copy(semanticPalette = palette) }
}

fun SettingsViewModel.saveCurrentAsCustomTheme(name: String): Boolean {
    val trimmed = name.trim().take(28)
    if (trimmed.isEmpty()) return false
    val current = _uiState.value.appearanceConfig
    if (current.savedCustomThemes.size >= AppearancePresets.MAX_SAVED_CUSTOM_THEMES) return false
    val primaryArgb = current.customPrimaryArgb
        ?: if (preferencesManager.darkModeEnabled) 0xFF818CF8L else 0xFF191919L
    val secondaryArgb = current.customSecondaryArgb
        ?: if (preferencesManager.darkModeEnabled) 0xFF38BDF8L else 0xFF3B82F6L
    val newPreset = CustomThemePreset(
        id = "user_${UUID.randomUUID().toString().take(8)}",
        name = trimmed,
        primaryArgb = primaryArgb,
        secondaryArgb = secondaryArgb,
        surfaceTint = current.surfaceTint,
        heroCardStyle = current.heroCardStyle
    )
    preferencesManager.updateAppearanceConfig(
        current.copy(
            presetId = newPreset.id,
            customPrimaryArgb = primaryArgb,
            customSecondaryArgb = secondaryArgb,
            savedCustomThemes = current.savedCustomThemes + newPreset
        )
    )
    return true
}

fun SettingsViewModel.deleteCustomTheme(id: String) {
    updateAppearance { current ->
        val remaining = current.savedCustomThemes.filterNot { it.id == id }
        current.copy(
            presetId = if (current.presetId == id) AppearancePresets.CUSTOM_ID else current.presetId,
            savedCustomThemes = remaining
        )
    }
}

fun SettingsViewModel.resetAppearanceToDefault() {
    updateAppearance { current ->
        AppearanceConfig(savedCustomThemes = current.savedCustomThemes)
    }
}
