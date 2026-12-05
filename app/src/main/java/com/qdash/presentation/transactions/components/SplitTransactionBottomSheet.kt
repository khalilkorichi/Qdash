package com.qdash.presentation.transactions.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Category
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.IncomeGreen

data class SplitTransactionEntry(
    val categoryId: Long,
    val amount: Double,
    val noteSuffix: String
)

private data class MutableSplitDraft(
    val id: Int,
    val categoryId: Long?,
    val amountText: String
)

/**
 * Notion-sleek bottom sheet allowing users to split a single expense bill across
 * multiple categories (e.g. supermarket receipt split into groceries + household).
 * Saves as linked individual transactions with zero Room schema changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTransactionBottomSheet(
    totalAmount: Double,
    expenseCategories: List<Category>,
    onDismiss: () -> Unit,
    onConfirmSplit: (List<SplitTransactionEntry>) -> Unit
) {
    val defaultCat1 = expenseCategories.firstOrNull()?.id
    val defaultCat2 = expenseCategories.getOrNull(1)?.id ?: defaultCat1
    var nextId by remember { mutableIntStateOf(3) }

    val halfFormatted = remember(totalAmount) {
        if (totalAmount > 0.0) {
            val half = kotlin.math.round(totalAmount / 2.0 * 100.0) / 100.0
            if (half == half.toLong().toDouble()) half.toLong().toString() else half.toString()
        } else ""
    }

    var drafts by remember {
        mutableStateOf(
            listOf(
                MutableSplitDraft(1, defaultCat1, halfFormatted),
                MutableSplitDraft(2, defaultCat2, halfFormatted)
            )
        )
    }

    val allocatedSum = drafts.sumOf { it.amountText.replace(",", ".").toDoubleOrNull() ?: 0.0 }
    val remaining = if (totalAmount > 0.0) totalAmount - allocatedSum else 0.0
    val isBalanced = allocatedSum > 0.0 &&
        drafts.all { it.categoryId != null && (it.amountText.replace(",", ".").toDoubleOrNull() ?: 0.0) > 0.0 } &&
        (totalAmount <= 0.0 || kotlin.math.abs(remaining) < 0.01)

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "تقسيم العملية على عدة فئات",
        subtitle = if (totalAmount > 0.0) {
            "المبلغ الإجمالي: ${FormatterUtils.formatCurrency(totalAmount)}"
        } else {
            "أدخل مبلغ وفئة كل جزء لتسجيلها كعمليات مرتبطة"
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // Balance status banner
            if (totalAmount > 0.0) {
                val statusColor = when {
                    kotlin.math.abs(remaining) < 0.01 -> IncomeGreen
                    remaining > 0.0 -> ColorTokens.Warning
                    else -> ExpenseRed
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                kotlin.math.abs(remaining) < 0.01 -> "التوزيع متطابق تماماً ✓"
                                remaining > 0.0 -> "المتبقي للتوزيع:"
                                else -> "تجاوزت الإجمالي بـ:"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        if (kotlin.math.abs(remaining) >= 0.01) {
                            Text(
                                text = FormatterUtils.formatCurrency(kotlin.math.abs(remaining)),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = statusColor
                            )
                        }
                    }
                }
            }

            drafts.forEachIndexed { idx, draft ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "الجزء ${idx + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (drafts.size > 2) {
                                IconButton(
                                    onClick = { drafts = drafts.filterNot { it.id == draft.id } },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "حذف الجزء",
                                        tint = ExpenseRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(expenseCategories, key = { "${draft.id}_${it.id}" }) { cat ->
                                val selected = draft.categoryId == cat.id
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        drafts = drafts.map {
                                            if (it.id == draft.id) it.copy(categoryId = cat.id) else it
                                        }
                                    },
                                    label = { Text(cat.name, maxLines = 1) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = draft.amountText,
                            onValueChange = { input ->
                                val filtered = input.filter { it.isDigit() || it == '.' || it == ',' }
                                drafts = drafts.map {
                                    if (it.id == draft.id) it.copy(amountText = filtered) else it
                                }
                            },
                            label = { Text("المبلغ (دج)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val rem = if (remaining > 0.0) {
                        if (remaining == remaining.toLong().toDouble()) remaining.toLong().toString()
                        else String.format(java.util.Locale.US, "%.2f", remaining)
                    } else ""
                    drafts = drafts + MutableSplitDraft(
                        id = nextId++,
                        categoryId = expenseCategories.getOrNull(drafts.size % expenseCategories.size.coerceAtLeast(1))?.id,
                        amountText = rem
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة جزء", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إضافة فئة أخرى للتقسيم")
            }
            }

            Button(
                onClick = {
                    val entries = drafts.mapIndexedNotNull { index, item ->
                        val catId = item.categoryId ?: return@mapIndexedNotNull null
                        val amt = item.amountText.replace(",", ".").toDoubleOrNull() ?: return@mapIndexedNotNull null
                        if (amt <= 0.0) return@mapIndexedNotNull null
                        SplitTransactionEntry(
                            categoryId = catId,
                            amount = amt,
                            noteSuffix = "(تقسيم ${index + 1}/${drafts.size})"
                        )
                    }
                    if (entries.isNotEmpty()) {
                        onConfirmSplit(entries)
                    }
                },
                enabled = isBalanced,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("حفظ ${drafts.size} عمليات مقسّمة", fontWeight = FontWeight.Bold)
            }
        }
    }
}
