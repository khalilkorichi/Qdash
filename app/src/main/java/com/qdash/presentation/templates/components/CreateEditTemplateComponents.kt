package com.qdash.presentation.templates.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.CategoryChip
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.TransactionType
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen
import com.qdash.ui.theme.LocalIsDarkTheme
import com.qdash.ui.theme.TextGray
import com.qdash.ui.theme.TransferBlue

/**
 * Live charcoal preview card showing exactly how the template will appear once saved.
 */
@Composable
fun TemplateLivePreviewCard(
    name: String,
    iconEmoji: String,
    amount: Double,
    currency: String,
    type: TransactionType,
    subtitle: String,
    isPinned: Boolean,
    modifier: Modifier = Modifier
) {
    val (accent, typeLabel) = when (type) {
        TransactionType.EXPENSE -> ExpenseRed to "مصروف"
        TransactionType.INCOME -> IncomeGreen to "دخل"
        TransactionType.TRANSFER -> TransferBlue to "تحويل"
    }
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "معاينة القالب المباشرة",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isPinned) {
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "مثبّت",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = accent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = iconEmoji, fontSize = 24.sp)
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = name.ifBlank { "اسم القالب" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle.ifBlank { "اختر الفئة والحساب" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = FormatterUtils.formatCurrency(amount, currency),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = accent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun TransactionTypeSelector(
    selectedType: TransactionType,
    onTypeSelected: (TransactionType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(TransactionType.EXPENSE, "مصروف", Icons.AutoMirrored.Filled.TrendingDown),
                Triple(TransactionType.INCOME, "دخل", Icons.AutoMirrored.Filled.TrendingUp),
                Triple(TransactionType.TRANSFER, "تحويل", Icons.Default.SyncAlt)
            ).forEach { (t, label, icon) ->
                val isSelected = selectedType == t
                val activeColor = when (t) {
                    TransactionType.EXPENSE -> ExpenseRed
                    TransactionType.INCOME -> IncomeGreen
                    TransactionType.TRANSFER -> TransferBlue
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) activeColor else Color.Transparent)
                        .clickable { onTypeSelected(t) }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun CategoryPickerSection(
    categories: List<Category>,
    type: TransactionType,
    selectedCategoryId: Long?,
    subcategoryId: Long?,
    onCategorySelected: (Long) -> Unit,
    onSubcategorySelected: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (type == TransactionType.TRANSFER) return

    val isDark = LocalIsDarkTheme.current
    val filteredCats = remember(categories, type) {
        categories.filter { cat ->
            cat.parentId == null &&
                when (type) {
                    TransactionType.INCOME -> cat.type == CategoryType.INCOME
                    else -> cat.type == CategoryType.EXPENSE
                }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filteredCats.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "الفئة الرئيسية",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredCats, key = { it.id }) { cat ->
                            CategoryChip(
                                category = cat,
                                isSelected = selectedCategoryId == cat.id,
                                onClick = { onCategorySelected(cat.id) }
                            )
                        }
                    }
                }
            }

            val subcats = remember(categories, selectedCategoryId) {
                categories.filter { it.parentId != null && it.parentId == selectedCategoryId }
            }
            if (subcats.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "الفئة الفرعية (اختياري)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subcats, key = { it.id }) { sub ->
                            CategoryChip(
                                category = sub,
                                isSelected = subcategoryId == sub.id,
                                onClick = { onSubcategorySelected(if (subcategoryId == sub.id) null else sub.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountPickerSection(
    accounts: List<Account>,
    type: TransactionType,
    selectedAccountId: Long?,
    toAccountId: Long?,
    onAccountSelected: (Long) -> Unit,
    onTargetAccountSelected: (Long) -> Unit,
    typeAccentColor: Color,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val visibleAccounts = remember(accounts) {
        accounts.filter { !it.isArchived }
    }
    if (visibleAccounts.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Source Account
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when (type) {
                        TransactionType.INCOME -> "حساب الإيداع"
                        TransactionType.EXPENSE -> "حساب الدفع"
                        TransactionType.TRANSFER -> "الحساب المرسل"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleAccounts, key = { it.id }) { acc ->
                        val isSelected = selectedAccountId == acc.id
                        Column(
                            modifier = Modifier
                                .widthIn(min = 132.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) typeAccentColor.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) typeAccentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onAccountSelected(acc.id)
                                    if (type == TransactionType.TRANSFER && toAccountId == acc.id) {
                                        visibleAccounts.firstOrNull { it.id != acc.id }?.let { onTargetAccountSelected(it.id) }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) typeAccentColor else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = FormatterUtils.formatCurrency(acc.balance, currencyCode = acc.currency),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) typeAccentColor.copy(alpha = 0.85f) else TextGray,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Target Account (Transfer only)
            if (type == TransactionType.TRANSFER) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "الحساب المستلم",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleAccounts, key = { "to_${it.id}" }) { acc ->
                            val isSelected = toAccountId == acc.id
                            val isDisabled = acc.id == selectedAccountId
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 132.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when {
                                            isSelected -> TransferBlue.copy(alpha = 0.14f)
                                            isDisabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) TransferBlue else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable(enabled = !isDisabled) { onTargetAccountSelected(acc.id) }
                                    .padding(vertical = 10.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = acc.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = when {
                                        isDisabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                        isSelected -> TransferBlue
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = FormatterUtils.formatCurrency(acc.balance, currencyCode = acc.currency),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isDisabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                                        isSelected -> TransferBlue.copy(alpha = 0.85f)
                                        else -> TextGray
                                    },
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
