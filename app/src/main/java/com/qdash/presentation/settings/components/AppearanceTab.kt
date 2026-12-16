package com.qdash.presentation.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.preferences.*
import com.qdash.core.utils.FormatterUtils
import com.qdash.presentation.navigation.LocalBottomBarPadding
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.theme.*

private enum class ColorPickerTarget {
    PRIMARY,
    SECONDARY
}

@Composable
fun AppearanceTab(
    config: AppearanceConfig,
    onThemeModeChange: (PreferencesManager.ThemeMode) -> Unit,
    onSelectBuiltInPreset: (BuiltInThemePreset) -> Unit,
    onSelectCustomPreset: (CustomThemePreset) -> Unit,
    onPrimaryColorChange: (Long) -> Unit,
    onSecondaryColorChange: (Long) -> Unit,
    onSurfaceTintChange: (SurfaceTintStyle) -> Unit,
    onAmoledDarkChange: (Boolean) -> Unit,
    onCornerStyleChange: (CornerStyle) -> Unit,
    onFontScaleChange: (FontScalePreset) -> Unit,
    onCardBorderStyleChange: (CardBorderStyle) -> Unit,
    onHeroCardStyleChange: (HeroCardStyle) -> Unit,
    onSemanticPaletteChange: (SemanticColorPalette) -> Unit,
    onSaveCustomTheme: (String) -> Unit,
    onDeleteCustomTheme: (String) -> Unit,
    onResetToDefault: () -> Unit,
    onCustomiseDashboardClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = LocalIsDarkTheme.current
    val bottomBarPadding = LocalBottomBarPadding.current

    var pickerTarget by remember { mutableStateOf<ColorPickerTarget?>(null) }
    var showSaveThemeDialog by remember { mutableStateOf(false) }
    var themeNameInput by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }

    val rainbowBrush = remember {
        Brush.sweepGradient(
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        )
    }

    val effectivePrimaryArgb = config.customPrimaryArgb
        ?: (if (isDark) DefaultDarkPrimary.toArgb() else primary.toArgb()).toLong() and 0xFFFFFFFFL
    val effectiveSecondaryArgb = config.customSecondaryArgb
        ?: (secondary.toArgb().toLong() and 0xFFFFFFFFL)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Live Mini-Preview
        LiveAppearancePreviewCard(config = config, isDark = isDark)

        // 2. Theme Mode
        SettingsSectionTitle("نمط الإضاءة")
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            variant = CardVariant.SOLID,
            shape = ShapeTokens.Lg,
            backgroundColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeModeChip(
                        label = "فاتح",
                        icon = Icons.Default.LightMode,
                        selected = config.themeMode == PreferencesManager.ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(PreferencesManager.ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeModeChip(
                        label = "داكن",
                        icon = Icons.Default.DarkMode,
                        selected = config.themeMode == PreferencesManager.ThemeMode.DARK,
                        onClick = { onThemeModeChange(PreferencesManager.ThemeMode.DARK) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeModeChip(
                        label = "النظام",
                        icon = Icons.Default.SettingsBrightness,
                        selected = config.themeMode == PreferencesManager.ThemeMode.SYSTEM,
                        onClick = { onThemeModeChange(PreferencesManager.ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contrast,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "أسود خالص لشاشات AMOLED",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isDark) "يُفعّل خلفية سوداء تماماً لتوفير البطارية" else "يُطبّق تلقائياً عند تفعيل الوضع الداكن",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.amoledDark,
                        onCheckedChange = onAmoledDarkChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = primary)
                    )
                }
            }
        }

        // 3. Built-in Preset Themes
        SettingsSectionTitle("ثيمات جاهزة متناسقة")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(AppearancePresets.builtIn, key = { it.id }) { preset ->
                BuiltInPresetTile(
                    preset = preset,
                    isDark = isDark,
                    selected = config.presetId == preset.id,
                    onClick = { onSelectBuiltInPreset(preset) }
                )
            }
        }

        // 4. Saved Custom Themes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "تنسيقاتي المحفوظة (${config.savedCustomThemes.size}/${AppearancePresets.MAX_SAVED_CUSTOM_THEMES})",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
            val canSaveMore = config.savedCustomThemes.size < AppearancePresets.MAX_SAVED_CUSTOM_THEMES
            TextButton(
                onClick = {
                    themeNameInput = "تنسيقي ${config.savedCustomThemes.size + 1}"
                    showSaveThemeDialog = true
                },
                enabled = canSaveMore,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "حفظ التنسيق الحالي",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (config.savedCustomThemes.isEmpty()) {
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                variant = CardVariant.FLAT,
                shape = ShapeTokens.Lg,
                backgroundColor = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "نسّق ألوانك أدناه ثم اضغط «حفظ التنسيق الحالي» للرجوع إليه لاحقاً بضغطة واحدة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(config.savedCustomThemes, key = { it.id }) { saved ->
                    SavedCustomThemeChip(
                        preset = saved,
                        selected = config.presetId == saved.id,
                        onSelect = { onSelectCustomPreset(saved) },
                        onDelete = { onDeleteCustomTheme(saved.id) }
                    )
                }
            }
        }

        // 5. Manual Color Coordination
        SettingsSectionTitle("تنسيق الألوان يدوياً")
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            variant = CardVariant.SOLID,
            shape = ShapeTokens.Lg,
            backgroundColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ColorSwatchSection(
                    title = "اللون الرئيسي (بديل البنفسجي)",
                    subtitle = "يُطبّق على الأزرار، التبويبات، شريط التنقّل وعناصر التمييز",
                    hexLabel = formatHexRgb(effectivePrimaryArgb),
                    swatches = AppearancePresets.primarySwatches,
                    selectedArgb = config.customPrimaryArgb,
                    rainbowBrush = rainbowBrush,
                    onSelectSwatch = onPrimaryColorChange,
                    onOpenCustomPicker = { pickerTarget = ColorPickerTarget.PRIMARY }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                ColorSwatchSection(
                    title = "اللون الثانوي",
                    subtitle = "لشارات التكميل، الرسوم البيانية وتدرّج المساعد الذكي",
                    hexLabel = formatHexRgb(effectiveSecondaryArgb),
                    swatches = AppearancePresets.secondarySwatches,
                    selectedArgb = config.customSecondaryArgb,
                    rainbowBrush = rainbowBrush,
                    onSelectSwatch = onSecondaryColorChange,
                    onOpenCustomPicker = { pickerTarget = ColorPickerTarget.SECONDARY }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Surface tint selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "طابع الخلفيات والأسطح",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SurfaceTintStyle.entries.forEach { tint ->
                            val isSelected = config.surfaceTint == tint
                            val swatchBg = when (tint) {
                                SurfaceTintStyle.NEUTRAL -> if (isDark) Color(0xFF1C1C1F) else Color(0xFFF3F3F1)
                                SurfaceTintStyle.WARM -> if (isDark) Color(0xFF26201B) else Color(0xFFF6EFE4)
                                SurfaceTintStyle.COOL -> if (isDark) Color(0xFF172233) else Color(0xFFEAF2FA)
                                SurfaceTintStyle.ACCENT -> primary.copy(alpha = if (isDark) 0.35f else 0.22f)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSurfaceTintChange(tint) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(swatchBg)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    )
                                    Text(
                                        text = tint.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Hero card style
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "مظهر بطاقة الرصيد الرئيسية",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroCardStyle.entries.forEach { style ->
                            val isSelected = config.heroCardStyle == style
                            val previewGradient = remember(style, config.customPrimaryArgb, primary, isDark) {
                                deriveHeroGradient(config.copy(heroCardStyle = style), primary, isDark)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onHeroCardStyleChange(style) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 26.dp, height = 18.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Brush.linearGradient(previewGradient))
                                            .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                                    )
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Semantic Income / Expense Palette
        SettingsSectionTitle("ألوان الدخل والمصاريف")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SemanticColorPalette.entries.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { palette ->
                        SemanticPaletteCard(
                            palette = palette,
                            isDark = isDark,
                            selected = config.semanticPalette == palette,
                            onClick = { onSemanticPaletteChange(palette) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 7. Light UI Details
        SettingsSectionTitle("تفاصيل الواجهة")
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            variant = CardVariant.SOLID,
            shape = ShapeTokens.Lg,
            backgroundColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Corner radius
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "استدارة الزوايا",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CornerStyle.entries.forEach { style ->
                            val sampleRadius = when (style) {
                                CornerStyle.SHARP -> 2.dp
                                CornerStyle.MEDIUM -> 5.dp
                                CornerStyle.ROUNDED -> 8.dp
                            }
                            OptionPillTile(
                                label = style.label,
                                selected = config.cornerStyle == style,
                                onClick = { onCornerStyleChange(style) },
                                leading = {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .border(
                                                width = 1.8.dp,
                                                color = if (config.cornerStyle == style) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                shape = RoundedCornerShape(sampleRadius)
                                            )
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Card borders
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "نمط حدود البطاقات",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CardBorderStyle.entries.forEach { style ->
                            OptionPillTile(
                                label = style.label,
                                selected = config.cardBorderStyle == style,
                                onClick = { onCardBorderStyleChange(style) },
                                leading = {
                                    Icon(
                                        imageVector = if (style == CardBorderStyle.SOFT) Icons.Default.CropDin else Icons.Default.BorderOuter,
                                        contentDescription = null,
                                        tint = if (config.cardBorderStyle == style) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Font scale
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "حجم الخط",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FontScalePreset.entries.forEach { preset ->
                            val glyphSize = when (preset) {
                                FontScalePreset.SMALL -> 11.sp
                                FontScalePreset.NORMAL -> 14.sp
                                FontScalePreset.LARGE -> 17.sp
                            }
                            OptionPillTile(
                                label = preset.label,
                                selected = config.fontScalePreset == preset,
                                onClick = { onFontScaleChange(preset) },
                                leading = {
                                    Text(
                                        text = "أ",
                                        fontSize = glyphSize,
                                        fontWeight = FontWeight.Bold,
                                        color = if (config.fontScalePreset == preset) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Dashboard layout shortcut moved from GeneralTab
        SettingsNavItem(
            icon = Icons.Default.Tune,
            iconTint = primary,
            title = "ترتيب وإخفاء أقسام الواجهة",
            subtitle = "تخصيص البطاقات والترتيب في الصفحة الرئيسية",
            onClick = onCustomiseDashboardClick
        )

        Spacer(modifier = Modifier.height(4.dp))

        // 8. Reset to default
        AppButton(
            onClick = { showResetDialog = true },
            variant = ButtonVariant.BORDERED,
            intent = ButtonIntent.PRIMARY,
            shape = ShapeTokens.Lg,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        ) {
            Text(
                text = "استعادة المظهر الافتراضي",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(bottomBarPadding + 36.dp))
    }

    // ── Custom HSV + HEX Picker Dialog ────────────────────────────────────────
    val activeTarget = pickerTarget
    if (activeTarget != null) {
        val initialArgb = when (activeTarget) {
            ColorPickerTarget.PRIMARY -> effectivePrimaryArgb
            ColorPickerTarget.SECONDARY -> effectiveSecondaryArgb
        }
        val dialogTitle = when (activeTarget) {
            ColorPickerTarget.PRIMARY -> "اختر اللون الرئيسي"
            ColorPickerTarget.SECONDARY -> "اختر اللون الثانوي"
        }
        HsvColorPickerDialog(
            initialColor = Color(initialArgb),
            title = dialogTitle,
            showContrastHint = true,
            onDismiss = { pickerTarget = null },
            onConfirm = { picked ->
                val argb = (picked.toArgb().toLong() and 0x00FFFFFFL) or 0xFF000000L
                when (activeTarget) {
                    ColorPickerTarget.PRIMARY -> onPrimaryColorChange(argb)
                    ColorPickerTarget.SECONDARY -> onSecondaryColorChange(argb)
                }
                pickerTarget = null
            }
        )
    }

    // ── Save Custom Theme Dialog ──────────────────────────────────────────────
    if (showSaveThemeDialog) {
        AppCustomDialog(
            onDismissRequest = { showSaveThemeDialog = false },
            title = "حفظ التنسيق المخصّص",
            subtitle = "سيُحفظ اللون الرئيسي والثانوي وطابع الخلفية ومظهر بطاقة الرصيد",
            icon = {
                Icon(
                    imageVector = Icons.Default.BookmarkAdd,
                    contentDescription = null,
                    tint = primary
                )
            },
            confirmButtonText = "حفظ",
            confirmEnabled = themeNameInput.trim().isNotEmpty(),
            onConfirm = {
                onSaveCustomTheme(themeNameInput.trim())
                showSaveThemeDialog = false
            },
            dismissButtonText = "إلغاء"
        ) {
            OutlinedTextField(
                value = themeNameInput,
                onValueChange = { themeNameInput = it.take(28) },
                label = { Text("اسم التنسيق") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // ── Reset Confirmation Dialog ─────────────────────────────────────────────
    if (showResetDialog) {
        AppDialog(
            onDismissRequest = { showResetDialog = false },
            title = "استعادة المظهر الافتراضي؟",
            text = "ستعود الألوان وحجم الخط والزوايا والحدود إلى إعداداتها الأصلية، مع الاحتفاظ بتنسيقاتك المحفوظة.",
            confirmButtonText = "استعادة",
            dismissButtonText = "إلغاء",
            onConfirm = {
                onResetToDefault()
                showResetDialog = false
            },
            onDismiss = { showResetDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = primary
                )
            }
        )
    }
}

@Composable
private fun LiveAppearancePreviewCard(
    config: AppearanceConfig,
    isDark: Boolean
) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val secondary = MaterialTheme.colorScheme.secondary
    val heroSemantic = remember(config.semanticPalette) {
        buildSemanticColors(config.semanticPalette, darkTheme = true)
    }
    val heroGradient = remember(config, primary, isDark) {
        deriveHeroGradient(config, primary, isDark)
    }
    val innerShape = remember(config.cornerStyle) {
        config.cornerStyle.scaleShape(ShapeTokens.Lg)
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Xl,
        backgroundColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "معاينة حيّة",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(secondary.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isDark) "وضع داكن" else "وضع فاتح",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                }
            }

            // Mini Hero Balance Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(innerShape)
                    .background(Brush.linearGradient(heroGradient))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "إجمالي الرصيد المتوفر",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = FormatterUtils.convertNumerals("125,400 د.ج"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PreviewMetricPill(
                            text = FormatterUtils.convertNumerals("+45k"),
                            color = heroSemantic.income
                        )
                        PreviewMetricPill(
                            text = FormatterUtils.convertNumerals("-12k"),
                            color = heroSemantic.expense
                        )
                    }
                }
            }

            // Mini Controls Strip (primary button + active tab + AI pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(config.cornerStyle.scaleShape(ShapeTokens.Md))
                        .background(primary)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "زر رئيسي",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = onPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(config.cornerStyle.scaleShape(ShapeTokens.Md))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = if (config.cardBorderStyle == CardBorderStyle.SOFT) 0.75.dp else 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = config.cornerStyle.scaleShape(ShapeTokens.Md)
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(primary)
                        )
                        Text(
                            text = "بطاقة وعنصر نشط",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMetricPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                textDirection = TextDirection.Ltr
            ),
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun ThemeModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        targetValue = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeBg"
    )
    val content by animateColorAsState(
        targetValue = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modeContent"
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = content,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BuiltInPresetTile(
    preset: BuiltInThemePreset,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activePrimary = MaterialTheme.colorScheme.primary
    val previewPrimary = Color(if (isDark) preset.previewDarkArgb else preset.previewLightArgb)
    val previewSecondary = Color(preset.previewSecondaryArgb)
    val previewBg = when (preset.surfaceTint) {
        SurfaceTintStyle.WARM -> if (isDark) Color(0xFF161311) else Color(0xFFFDFBF7)
        SurfaceTintStyle.COOL -> if (isDark) Color(0xFF101620) else Color(0xFFF7FAFC)
        else -> if (isDark) Color(0xFF121214) else Color(0xFFFFFFFF)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) activePrimary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(previewBg)
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .padding(6.dp)
            ) {
                // Mini header bar + dots
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(previewPrimary)
                )
                Row(
                    modifier = Modifier.align(Alignment.BottomStart),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(previewPrimary.copy(alpha = 0.25f))
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(previewSecondary)
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(activePrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) activePrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SavedCustomThemeChip(
    preset: CustomThemePreset,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val activePrimary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activePrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) activePrimary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(preset.primaryArgb))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color(preset.secondaryArgb))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) activePrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "حذف التنسيق",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchSection(
    title: String,
    subtitle: String,
    hexLabel: String,
    swatches: List<Long>,
    selectedArgb: Long?,
    rainbowBrush: Brush,
    onSelectSwatch: (Long) -> Unit,
    onOpenCustomPicker: () -> Unit
) {
    val isCustomPicked = selectedArgb != null && swatches.none { it == selectedArgb }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenCustomPicker)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = hexLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Ltr
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            // Custom HSV picker button first for fast discovery
            item(key = "custom_picker") {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(rainbowBrush)
                        .border(
                            width = if (isCustomPicked) 2.5.dp else 1.dp,
                            color = if (isCustomPicked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable(onClick = onOpenCustomPicker),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Colorize,
                        contentDescription = "اختيار لون مخصص",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            items(swatches, key = { it }) { argb ->
                val swatchColor = Color(argb)
                val isSelected = selectedArgb == argb
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = CircleShape
                        )
                        .clickable { onSelectSwatch(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = bestOnColor(swatchColor),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SemanticPaletteCard(
    palette: SemanticColorPalette,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val income = Color(if (isDark) palette.darkIncomeArgb else palette.lightIncomeArgb)
    val expense = Color(if (isDark) palette.darkExpenseArgb else palette.lightExpenseArgb)

    AppCard(
        modifier = modifier,
        variant = CardVariant.SOLID,
        shape = ShapeTokens.Lg,
        onClick = onClick,
        backgroundColor = if (selected) primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
        borderStroke = if (selected) BorderStroke(1.6.dp, primary) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(income)
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(expense)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Text(
                text = palette.label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = palette.subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OptionPillTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            leading()
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
