package com.qdash.presentation.templates.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.TransactionTemplate
import com.qdash.domain.model.TransactionType
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.LocalIsDarkTheme
import com.qdash.ui.theme.TextGray
import com.qdash.ui.theme.TransferBlue

/**
 * Starter suggestion item shown in the empty state so new users can bootstrap
 * common Algerian daily transaction templates with one tap.
 */
data class StarterTemplateSuggestion(
    val name: String,
    val emoji: String,
    val amount: Double,
    val type: TransactionType,
    val categoryHint: String
)

val ALGERIAN_STARTER_TEMPLATES = listOf(
    StarterTemplateSuggestion("قهوة الصباح", "☕", 100.0, TransactionType.EXPENSE, "طعام"),
    StarterTemplateSuggestion("بنزين السيارة", "⛽", 2000.0, TransactionType.EXPENSE, "نقل"),
    StarterTemplateSuggestion("مشتريات يومية", "🛒", 1500.0, TransactionType.EXPENSE, "تسوق"),
    StarterTemplateSuggestion("فاتورة الإنترنت", "🌐", 2400.0, TransactionType.EXPENSE, "فواتير")
)

/**
 * Signature Qdash Charcoal Hero Card summarizing template shortcuts.
 */
@Composable
fun TemplatesHeroSummaryCard(
    totalCount: Int,
    pinnedCount: Int,
    totalUsages: Int,
    modifier: Modifier = Modifier
) {
    val appearance = com.qdash.ui.theme.LocalAppearanceConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val isDark = com.qdash.ui.theme.LocalIsDarkTheme.current
    val heroGradient = remember(appearance, primaryColor, isDark) {
        Brush.verticalGradient(
            colors = com.qdash.ui.theme.deriveHeroGradient(appearance, primaryColor, isDark)
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "اختصارات المعاملات السريعة",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "اضغط على أي قالب لتعبئة معاملتك المتكررة بضغطة واحدة",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroMetricItem(
                        value = FormatterUtils.convertNumerals(totalCount.toString()),
                        label = "إجمالي القوالب",
                        accent = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    HeroMetricItem(
                        value = FormatterUtils.convertNumerals(pinnedCount.toString()),
                        label = "مثبتة بالرئيسية",
                        accent = IncomeGreen,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    HeroMetricItem(
                        value = FormatterUtils.convertNumerals(totalUsages.toString()),
                        label = "مرات الاستخدام",
                        accent = TransferBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricItem(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            ),
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean section header with icon pill and count badge.
 */
@Composable
fun TemplatesSectionHeader(
    title: String,
    count: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Surface(
            shape = RoundedCornerShape(100.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) {
            Text(
                text = FormatterUtils.convertNumerals(count.toString()),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Redesigned Notion-Sleek Bento card for a single TransactionTemplate.
 * Flat surface + 1dp hairline border + direct Pin toggle + AppBottomSheet actions menu.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TemplateItemCard(
    template: TransactionTemplate,
    categories: List<Category>,
    accounts: List<Account>,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val account = accounts.find { it.id == template.accountId }
    val accountName = account?.name ?: "حساب محذوف"
    val accountCurrency = account?.currency ?: "DZD"
    val targetAccountName = accounts.find { it.id == template.targetAccountId }?.name
    val mainCatName = categories.find { it.id == template.categoryId }?.name
    val subCatName = categories.find { it.id == template.subcategoryId }?.name

    val subtitleLabel = when {
        template.transactionType == TransactionType.TRANSFER && targetAccountName != null -> "$accountName ← $targetAccountName"
        subCatName != null && mainCatName != null && subCatName != mainCatName -> "$mainCatName ($subCatName) • $accountName"
        mainCatName != null -> "$mainCatName • $accountName"
        else -> accountName
    }

    val (typeAccentColor, typeLabel, typeIcon) = when (template.transactionType) {
        TransactionType.EXPENSE -> Triple(ExpenseRed, "مصروف", Icons.AutoMirrored.Filled.TrendingDown)
        TransactionType.INCOME -> Triple(IncomeGreen, "دخل", Icons.AutoMirrored.Filled.TrendingUp)
        TransactionType.TRANSFER -> Triple(TransferBlue, "تحويل", Icons.Default.SyncAlt)
    }

    val cardBg = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface
    val borderColor = if (template.isPinned) {
        primary.copy(alpha = 0.35f)
    } else if (isDark) {
        ColorTokens.BorderDark
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    var showActionSheet by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showActionSheet = true }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Rounded-square tinted emoji/icon badge
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(typeAccentColor.copy(alpha = 0.11f)),
                    contentAlignment = Alignment.Center
                ) {
                    val emoji = template.iconEmoji
                    if (!emoji.isNullOrBlank()) {
                        Text(text = emoji, fontSize = 23.sp)
                    } else {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = null,
                            tint = typeAccentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Name + metadata
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = template.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = typeAccentColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = typeAccentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = subtitleLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Amount formatted with account's true currency
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatterUtils.formatCurrency(template.amount, accountCurrency),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp
                        ),
                        color = typeAccentColor,
                        maxLines = 1
                    )
                    if (template.usageCount > 0) {
                        Text(
                            text = FormatterUtils.convertNumerals("استُخدم ${template.usageCount}×"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextGray
                        )
                    }
                }
            }

            // Optional note + quick compact footer actions
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (!template.notes.isNullOrBlank()) {
                    Text(
                        text = template.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = "اضغط لتعبئة المعاملة فوراً",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextGray.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = if (template.isPinned) "إلغاء التثبيت" else "تثبيت في الرئيسية",
                            tint = if (template.isPinned) primary else TextGray.copy(alpha = 0.65f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "تعديل القالب",
                            tint = TextGray,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = { showActionSheet = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "خيارات إضافية",
                            tint = TextGray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showActionSheet) {
        TemplateActionBottomSheet(
            template = template,
            currency = accountCurrency,
            typeAccentColor = typeAccentColor,
            onDismiss = { showActionSheet = false },
            onUse = {
                showActionSheet = false
                onClick()
            },
            onEdit = {
                showActionSheet = false
                onEdit()
            },
            onTogglePin = {
                showActionSheet = false
                onTogglePin()
            },
            onDelete = {
                showActionSheet = false
                onDelete()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateActionBottomSheet(
    template: TransactionTemplate,
    currency: String,
    typeAccentColor: Color,
    onDismiss: () -> Unit,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "${template.iconEmoji.orEmpty()} ${template.name}".trim(),
        subtitle = FormatterUtils.formatCurrency(template.amount, currency)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TemplateActionRow(
                icon = Icons.Default.Bolt,
                label = "استخدام القالب الآن",
                subtitle = "فتح شاشة المعاملة معبأة بهذه البيانات",
                tint = typeAccentColor,
                onClick = onUse
            )
            TemplateActionRow(
                icon = Icons.Default.Edit,
                label = "تعديل بيانات القالب",
                subtitle = "تغيير الاسم، المبلغ، الفئة أو الحساب",
                tint = primary,
                onClick = onEdit
            )
            TemplateActionRow(
                icon = Icons.Default.PushPin,
                label = if (template.isPinned) "إلغاء التثبيت من الرئيسية" else "تثبيت في الصفحة الرئيسية",
                subtitle = if (template.isPinned) "إزالة الاختصار من لوحة الرئيسية" else "إظهار اختصار سريع في الصفحة الرئيسية",
                tint = primary,
                onClick = onTogglePin
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            TemplateActionRow(
                icon = Icons.Default.DeleteOutline,
                label = "حذف القالب",
                subtitle = "حذف نهائي لهذا القالب",
                tint = ExpenseRed,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun TemplateActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (tint == ExpenseRed) ExpenseRed else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextGray
                )
            }
        }
    }
}

/**
 * Elevated quick-access chip for the most frequently used templates strip.
 */
@Composable
fun FrequentTemplateChip(
    template: TransactionTemplate,
    currency: String = "DZD",
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val typeAccentColor = when (template.transactionType) {
        TransactionType.EXPENSE -> ExpenseRed
        TransactionType.INCOME -> IncomeGreen
        TransactionType.TRANSFER -> TransferBlue
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, typeAccentColor.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(typeAccentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                val emoji = template.iconEmoji
                if (!emoji.isNullOrBlank()) {
                    Text(text = emoji, fontSize = 15.sp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = typeAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FormatterUtils.formatCurrency(template.amount, currency),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = typeAccentColor
                )
            }
        }
    }
}

/**
 * Smart Empty State for TemplatesScreen:
 * - When filtered/searching -> clear message + reset filters CTA.
 * - When no templates exist -> create button + one-tap Algerian starter suggestions.
 */
@Composable
fun TemplatesEmptyState(
    isFilteredOrSearching: Boolean,
    onResetFilters: () -> Unit,
    onCreateCustomClick: () -> Unit,
    onQuickAddStarter: (StarterTemplateSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val cardBg = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface
    val borderColor = if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFilteredOrSearching) Icons.Default.SearchOff else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = if (isFilteredOrSearching) "لا توجد قوالب مطابقة" else "أنشئ قوالبك لتسجيل أسرع",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isFilteredOrSearching) {
                        "جرّب تعديل كلمة البحث أو إعادة ضبط فلتر النوع."
                    } else {
                        "احفظ معاملاتك اليومية المتكررة مثل القهوة، البنزين، أو الفواتير وسجّلها بضغطة زر."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextGray,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                if (isFilteredOrSearching) {
                    OutlinedButton(
                        onClick = onResetFilters,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إعادة ضبط الفلاتر", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onCreateCustomClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إنشاء قالب مخصص", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (!isFilteredOrSearching) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "قوالب مقترحة للبدء السريع (اضغط للإضافة فوراً)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ALGERIAN_STARTER_TEMPLATES, key = { it.name }) { starter ->
                        Surface(
                            onClick = { onQuickAddStarter(starter) },
                            shape = RoundedCornerShape(14.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, borderColor)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = starter.emoji, fontSize = 18.sp)
                                Column {
                                    Text(
                                        text = starter.name,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = FormatterUtils.formatCurrency(starter.amount),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ExpenseRed
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "إضافة ${starter.name}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
