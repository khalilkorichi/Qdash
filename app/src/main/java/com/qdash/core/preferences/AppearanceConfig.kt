package com.qdash.core.preferences

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class SurfaceTintStyle(val label: String) {
    NEUTRAL("محايد"),
    WARM("دافئ"),
    COOL("بارد"),
    ACCENT("ملوّن خفيف")
}

enum class CornerStyle(val label: String, val factor: Float) {
    SHARP("حاد", 0.45f),
    MEDIUM("متوسط", 1.0f),
    ROUNDED("دائري", 1.45f)
}

enum class FontScalePreset(val label: String, val scale: Float) {
    SMALL("صغير", 0.90f),
    NORMAL("عادي", 1.00f),
    LARGE("كبير", 1.12f)
}

enum class CardBorderStyle(val label: String) {
    SOFT("ناعم"),
    CLEAR("واضح")
}

enum class HeroCardStyle(val label: String) {
    CLASSIC_CHARCOAL("فحمي كلاسيكي"),
    ACCENT_GRADIENT("متدرّج باللون")
}

enum class SemanticColorPalette(
    val label: String,
    val subtitle: String,
    val lightIncomeArgb: Long,
    val darkIncomeArgb: Long,
    val lightExpenseArgb: Long,
    val darkExpenseArgb: Long
) {
    CLASSIC(
        label = "كلاسيكي",
        subtitle = "أخضر / أحمر",
        lightIncomeArgb = 0xFF22C55EL,
        darkIncomeArgb = 0xFF4ADE80L,
        lightExpenseArgb = 0xFFEF4444L,
        darkExpenseArgb = 0xFFF87171L
    ),
    COLORBLIND(
        label = "عمى الألوان",
        subtitle = "أزرق / برتقالي",
        lightIncomeArgb = 0xFF0072B2L,
        darkIncomeArgb = 0xFF56B4E9L,
        lightExpenseArgb = 0xFFD55E00L,
        darkExpenseArgb = 0xFFFB923CL
    ),
    TEAL_CORAL(
        label = "فيروزي / مرجاني",
        subtitle = "متوازن وهادئ",
        lightIncomeArgb = 0xFF0D9488L,
        darkIncomeArgb = 0xFF2DD4BFL,
        lightExpenseArgb = 0xFFE11D48L,
        darkExpenseArgb = 0xFFFB7185L
    ),
    EMERALD_AMBER(
        label = "زمردي / عنبري",
        subtitle = "ناعم للعين",
        lightIncomeArgb = 0xFF059669L,
        darkIncomeArgb = 0xFF34D399L,
        lightExpenseArgb = 0xFFD97706L,
        darkExpenseArgb = 0xFFFBBF24L
    )
}

@Immutable
data class CustomThemePreset(
    val id: String,
    val name: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val surfaceTint: SurfaceTintStyle = SurfaceTintStyle.NEUTRAL,
    val heroCardStyle: HeroCardStyle = HeroCardStyle.CLASSIC_CHARCOAL
)

@Immutable
data class BuiltInThemePreset(
    val id: String,
    val name: String,
    val primaryArgb: Long?,
    val secondaryArgb: Long?,
    val previewLightArgb: Long,
    val previewDarkArgb: Long,
    val previewSecondaryArgb: Long,
    val surfaceTint: SurfaceTintStyle = SurfaceTintStyle.NEUTRAL,
    val heroCardStyle: HeroCardStyle = HeroCardStyle.CLASSIC_CHARCOAL
)

object AppearancePresets {
    const val DEFAULT_ID = "default"
    const val CUSTOM_ID = "custom"
    const val MAX_SAVED_CUSTOM_THEMES = 6

    val builtIn: List<BuiltInThemePreset> = listOf(
        BuiltInThemePreset(
            id = DEFAULT_ID,
            name = "الافتراضي",
            primaryArgb = null,
            secondaryArgb = null,
            previewLightArgb = 0xFF191919L,
            previewDarkArgb = 0xFF818CF8L,
            previewSecondaryArgb = 0xFF3B82F6L
        ),
        BuiltInThemePreset(
            id = "monochrome",
            name = "أحادي نوشن",
            primaryArgb = 0xFF191919L,
            secondaryArgb = 0xFF52525BL,
            previewLightArgb = 0xFF191919L,
            previewDarkArgb = 0xFFE4E4E7L,
            previewSecondaryArgb = 0xFF71717AL
        ),
        BuiltInThemePreset(
            id = "emerald",
            name = "زمردي",
            primaryArgb = 0xFF059669L,
            secondaryArgb = 0xFF0EA5E9L,
            previewLightArgb = 0xFF059669L,
            previewDarkArgb = 0xFF34D399L,
            previewSecondaryArgb = 0xFF0EA5E9L
        ),
        BuiltInThemePreset(
            id = "royal_blue",
            name = "أزرق ملكي",
            primaryArgb = 0xFF2563EBL,
            secondaryArgb = 0xFF06B6D4L,
            previewLightArgb = 0xFF2563EBL,
            previewDarkArgb = 0xFF60A5FAL,
            previewSecondaryArgb = 0xFF06B6D4L
        ),
        BuiltInThemePreset(
            id = "teal",
            name = "فيروزي",
            primaryArgb = 0xFF0D9488L,
            secondaryArgb = 0xFF3B82F6L,
            previewLightArgb = 0xFF0D9488L,
            previewDarkArgb = 0xFF2DD4BFL,
            previewSecondaryArgb = 0xFF3B82F6L
        ),
        BuiltInThemePreset(
            id = "amber",
            name = "عنبر دافئ",
            primaryArgb = 0xFFD97706L,
            secondaryArgb = 0xFF0D9488L,
            previewLightArgb = 0xFFD97706L,
            previewDarkArgb = 0xFFFBBF24L,
            previewSecondaryArgb = 0xFF0D9488L,
            surfaceTint = SurfaceTintStyle.WARM
        ),
        BuiltInThemePreset(
            id = "crimson",
            name = "قرمزي",
            primaryArgb = 0xFFDC2626L,
            secondaryArgb = 0xFFF59E0BL,
            previewLightArgb = 0xFFDC2626L,
            previewDarkArgb = 0xFFF87171L,
            previewSecondaryArgb = 0xFFF59E0BL
        ),
        BuiltInThemePreset(
            id = "rose",
            name = "وردي",
            primaryArgb = 0xFFDB2777L,
            secondaryArgb = 0xFF0EA5E9L,
            previewLightArgb = 0xFFDB2777L,
            previewDarkArgb = 0xFFF472B6L,
            previewSecondaryArgb = 0xFF0EA5E9L
        )
    )

    val primarySwatches: List<Long> = listOf(
        0xFF191919L, // Charcoal / Monochrome
        0xFF059669L, // Emerald
        0xFF10B981L, // Mint Green
        0xFF0D9488L, // Teal
        0xFF0284C7L, // Sky
        0xFF2563EBL, // Royal Blue
        0xFF1D4ED8L, // Cobalt
        0xFF6366F1L, // Indigo
        0xFF7C3AEDL, // Violet
        0xFFDB2777L, // Rose
        0xFFDC2626L, // Crimson
        0xFFEA580CL, // Orange
        0xFFD97706L, // Amber
        0xFF65A30DL  // Olive
    )

    val secondarySwatches: List<Long> = listOf(
        0xFF3B82F6L, // Blue
        0xFF06B6D4L, // Cyan
        0xFF0EA5E9L, // Sky
        0xFF14B8A6L, // Teal
        0xFF10B981L, // Emerald
        0xFFF59E0BL, // Amber
        0xFFF97316L, // Orange
        0xFFEC4899L, // Pink
        0xFF52525BL, // Zinc
        0xFF64748BL, // Slate
        0xFF84CC16L, // Lime
        0xFFE11D48L  // Rose Red
    )
}

@Immutable
data class AppearanceConfig(
    val themeMode: PreferencesManager.ThemeMode = PreferencesManager.ThemeMode.SYSTEM,
    val presetId: String = AppearancePresets.DEFAULT_ID,
    val customPrimaryArgb: Long? = null,
    val customSecondaryArgb: Long? = null,
    val surfaceTint: SurfaceTintStyle = SurfaceTintStyle.NEUTRAL,
    val amoledDark: Boolean = false,
    val cornerStyle: CornerStyle = CornerStyle.MEDIUM,
    val fontScalePreset: FontScalePreset = FontScalePreset.NORMAL,
    val cardBorderStyle: CardBorderStyle = CardBorderStyle.CLEAR,
    val heroCardStyle: HeroCardStyle = HeroCardStyle.CLASSIC_CHARCOAL,
    val semanticPalette: SemanticColorPalette = SemanticColorPalette.CLASSIC,
    val savedCustomThemes: List<CustomThemePreset> = emptyList()
) {
    val isDefaultAccent: Boolean
        get() = customPrimaryArgb == null && presetId == AppearancePresets.DEFAULT_ID

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("themeMode", themeMode.name)
        put("presetId", presetId)
        if (customPrimaryArgb != null) put("customPrimaryArgb", customPrimaryArgb) else put("customPrimaryArgb", JSONObject.NULL)
        if (customSecondaryArgb != null) put("customSecondaryArgb", customSecondaryArgb) else put("customSecondaryArgb", JSONObject.NULL)
        put("surfaceTint", surfaceTint.name)
        put("amoledDark", amoledDark)
        put("cornerStyle", cornerStyle.name)
        put("fontScalePreset", fontScalePreset.name)
        put("cardBorderStyle", cardBorderStyle.name)
        put("heroCardStyle", heroCardStyle.name)
        put("semanticPalette", semanticPalette.name)
        val savedArray = JSONArray()
        savedCustomThemes.take(AppearancePresets.MAX_SAVED_CUSTOM_THEMES).forEach { theme ->
            savedArray.put(JSONObject().apply {
                put("id", theme.id)
                put("name", theme.name)
                put("primaryArgb", theme.primaryArgb)
                put("secondaryArgb", theme.secondaryArgb)
                put("surfaceTint", theme.surfaceTint.name)
                put("heroCardStyle", theme.heroCardStyle.name)
            })
        }
        put("savedCustomThemes", savedArray)
    }

    fun toJsonString(): String = toJsonObject().toString()

    companion object {
        private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
            if (raw.isNullOrBlank()) return fallback
            return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
        }

        private fun normalizeOpaqueArgb(value: Long?): Long? {
            if (value == null) return null
            return (value and 0x00FFFFFFL) or 0xFF000000L
        }

        fun fromJsonObject(obj: JSONObject, fallbackThemeMode: PreferencesManager.ThemeMode = PreferencesManager.ThemeMode.SYSTEM): AppearanceConfig {
            val savedList = mutableListOf<CustomThemePreset>()
            val savedArr = obj.optJSONArray("savedCustomThemes")
            if (savedArr != null) {
                val limit = minOf(savedArr.length(), AppearancePresets.MAX_SAVED_CUSTOM_THEMES)
                for (i in 0 until limit) {
                    val item = savedArr.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    val name = item.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    if (!item.has("primaryArgb") || !item.has("secondaryArgb")) continue
                    val pArgb = normalizeOpaqueArgb(item.optLong("primaryArgb")) ?: continue
                    val sArgb = normalizeOpaqueArgb(item.optLong("secondaryArgb")) ?: continue
                    savedList.add(
                        CustomThemePreset(
                            id = id,
                            name = name.take(28),
                            primaryArgb = pArgb,
                            secondaryArgb = sArgb,
                            surfaceTint = parseEnum(item.optString("surfaceTint"), SurfaceTintStyle.NEUTRAL),
                            heroCardStyle = parseEnum(item.optString("heroCardStyle"), HeroCardStyle.CLASSIC_CHARCOAL)
                        )
                    )
                }
            }

            val primaryRaw = if (obj.has("customPrimaryArgb") && !obj.isNull("customPrimaryArgb")) {
                normalizeOpaqueArgb(obj.optLong("customPrimaryArgb"))
            } else null

            val secondaryRaw = if (obj.has("customSecondaryArgb") && !obj.isNull("customSecondaryArgb")) {
                normalizeOpaqueArgb(obj.optLong("customSecondaryArgb"))
            } else null

            return AppearanceConfig(
                themeMode = parseEnum(obj.optString("themeMode"), fallbackThemeMode),
                presetId = obj.optString("presetId").ifBlank { AppearancePresets.DEFAULT_ID },
                customPrimaryArgb = primaryRaw,
                customSecondaryArgb = secondaryRaw,
                surfaceTint = parseEnum(obj.optString("surfaceTint"), SurfaceTintStyle.NEUTRAL),
                amoledDark = obj.optBoolean("amoledDark", false),
                cornerStyle = parseEnum(obj.optString("cornerStyle"), CornerStyle.MEDIUM),
                fontScalePreset = parseEnum(obj.optString("fontScalePreset"), FontScalePreset.NORMAL),
                cardBorderStyle = parseEnum(obj.optString("cardBorderStyle"), CardBorderStyle.CLEAR),
                heroCardStyle = parseEnum(obj.optString("heroCardStyle"), HeroCardStyle.CLASSIC_CHARCOAL),
                semanticPalette = parseEnum(obj.optString("semanticPalette"), SemanticColorPalette.CLASSIC),
                savedCustomThemes = savedList
            )
        }

        fun fromJsonString(raw: String, fallbackThemeMode: PreferencesManager.ThemeMode = PreferencesManager.ThemeMode.SYSTEM): AppearanceConfig? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                // Require at least one recognized appearance field to reject unrelated JSON objects
                val hasKnownKey = obj.has("themeMode") || obj.has("presetId") || obj.has("version") ||
                    obj.has("customPrimaryArgb") || obj.has("surfaceTint") || obj.has("semanticPalette")
                if (!hasKnownKey) return null
                fromJsonObject(obj, fallbackThemeMode)
            }.getOrNull()
        }
    }
}
