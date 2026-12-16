package com.qdash.presentation.ai.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.DraftField
import com.qdash.ui.designsystem.components.AppDropdownMenu
import com.qdash.ui.designsystem.components.AppDropdownMenuItem
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDraftCard(
    draft: Transaction,
    message: AiChatMessage,
    accounts: List<Account>,
    categories: List<Category>,
    onUpdateDraftField: ((DraftField, Any) -> Unit)?,
    onConfirmDraft: () -> Unit,
    onCancelDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentAmount = message.editedAmount ?: draft.amount
    val currentType = message.editedType ?: draft.type
    val currentNote = message.editedNote ?: (draft.note ?: "")
    val currentCategoryId = message.editedCategoryId ?: draft.categoryId
    val currentAccountId = message.editedAccountId ?: draft.accountId

    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val filteredCategories = remember(categories, currentType) {
        val target = if (currentType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        categories.filter { it.type == target }
    }
    val selectedAccount = accounts.find { it.id == currentAccountId }
    val accountCurrency = selectedAccount?.currency?.ifBlank { "DZD" } ?: "DZD"

    var amountText by remember(message.id) { mutableStateOf(formatEditableAmount(currentAmount)) }
    LaunchedEffect(currentAmount) {
        if (amountText.isNotEmpty() && !amountText.endsWith('.') && amountText.toDoubleOrNull() != currentAmount) {
            amountText = formatEditableAmount(currentAmount)
        }
    }
    val parsedAmount = amountText.toDoubleOrNull()
    val hasValidAccount = activeAccounts.any { it.id == currentAccountId }
    val canConfirm = (parsedAmount != null && parsedAmount > 0.0) && hasValidAccount

    var showCategoryDropdown by remember { mutableStateOf(false) }
    var showAccountDropdown by remember { mutableStateOf(false) }

    val isInteractable = !message.isConfirmed && !message.isCancelled

    val cardBg = if (com.qdash.ui.theme.LocalIsDarkTheme.current) {
        com.qdash.ui.theme.ElevatedSurfaceDark
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "📝 مسودة معاملة مقترحة",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "المبلغ",
                fontSize = 11.sp,
                color = TextGray,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val sanitized = sanitizeDecimalInput(raw)
                        amountText = sanitized
                        onUpdateDraftField?.invoke(DraftField.AMOUNT, sanitized.toDoubleOrNull() ?: 0.0)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    suffix = { Text(FormatterUtils.currencySymbol(accountCurrency), fontSize = 12.sp, color = TextGray) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            } else {
                Text(
                    text = FormatterUtils.formatCurrency(currentAmount, currencyCode = accountCurrency),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "النوع",
                fontSize = 11.sp,
                color = TextGray,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (isInteractable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple(TransactionType.EXPENSE, "مصاريف", com.qdash.ui.theme.ExpenseRed),
                        Triple(TransactionType.INCOME, "دخل", com.qdash.ui.theme.IncomeGreen)
                    ).forEach { (type, label, color) ->
                        val isSelected = currentType == type
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onUpdateDraftField?.invoke(DraftField.TYPE, type)
                                    val newTarget = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
                                    val matching = categories.filter { it.type == newTarget }
                                    if (matching.none { it.id == currentCategoryId }) {
                                        matching.firstOrNull()?.let { first ->
                                            onUpdateDraftField?.invoke(DraftField.CATEGORY_ID, first.id)
                                        }
                                    }
                                },
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) color else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) color else TextGray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                            )
                        }
                    }
                }
            } else {
                val typeStr = when (currentType) {
                    TransactionType.EXPENSE -> "مصاريف 🔴"
                    TransactionType.INCOME -> "دخل 🟢"
                    TransactionType.TRANSFER -> "تحويل 🔵"
                }
                Text(text = typeStr, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "الفئة",
                fontSize = 11.sp,
                color = TextGray,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable && filteredCategories.isNotEmpty()) {
                val selectedCatName = filteredCategories.find { it.id == currentCategoryId }?.name
                    ?: categories.find { it.id == currentCategoryId }?.name
                    ?: message.categoryName ?: "غير محدد"
                Box {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCategoryDropdown = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedCatName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = TextGray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    AppDropdownMenu(
                        expanded = showCategoryDropdown,
                        onDismissRequest = { showCategoryDropdown = false }
                    ) {
                        filteredCategories.forEach { cat ->
                            AppDropdownMenuItem(
                                text = cat.name,
                                isSelected = cat.id == currentCategoryId,
                                onClick = {
                                    onUpdateDraftField?.invoke(DraftField.CATEGORY_ID, cat.id)
                                    showCategoryDropdown = false
                                }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = categories.find { it.id == currentCategoryId }?.name
                        ?: message.categoryName ?: "غير محدد",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "الحساب",
                fontSize = 11.sp,
                color = TextGray,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable && activeAccounts.isNotEmpty()) {
                val selectedAccName = activeAccounts.find { it.id == currentAccountId }?.name
                    ?: message.accountName ?: "غير محدد"
                Box {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAccountDropdown = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedAccName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = TextGray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    AppDropdownMenu(
                        expanded = showAccountDropdown,
                        onDismissRequest = { showAccountDropdown = false }
                    ) {
                        activeAccounts.forEach { acc ->
                            AppDropdownMenuItem(
                                text = acc.name,
                                isSelected = acc.id == currentAccountId,
                                onClick = {
                                    onUpdateDraftField?.invoke(DraftField.ACCOUNT_ID, acc.id)
                                    showAccountDropdown = false
                                }
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = accounts.find { it.id == currentAccountId }?.name
                        ?: message.accountName ?: "غير محدد",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            if (isInteractable) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ملاحظة",
                    fontSize = 11.sp,
                    color = TextGray,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                var noteText by remember(message.id) { mutableStateOf(currentNote) }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { raw ->
                        noteText = raw
                        onUpdateDraftField?.invoke(DraftField.NOTE, raw)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    placeholder = { Text("أضف ملاحظة...", fontSize = 12.sp, color = TextGray) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                message.isConfirmed -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorTokens.Success.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "تمت الإضافة بنجاح ✅",
                            color = ColorTokens.Success,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }
                message.isCancelled -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorTokens.Danger.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "تم إلغاء المسودة ❌",
                            color = ColorTokens.Danger,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancelDraft,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorTokens.Danger),
                            border = BorderStroke(1.dp, ColorTokens.Danger),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("إلغاء", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = onConfirmDraft,
                            enabled = canConfirm,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ColorTokens.Success),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("تأكيد", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

internal fun formatEditableAmount(amount: Double): String {
    if (amount <= 0.0) return ""
    return if (amount == amount.toLong().toDouble()) amount.toLong().toString() else amount.toString()
}

internal fun sanitizeDecimalInput(raw: String, allowDecimal: Boolean = true): String {
    val sb = StringBuilder(raw.length)
    var seenDot = false
    for (ch in raw) {
        val normalized = when (ch) {
            in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
            in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
            '\u066B', ',' -> '.'
            else -> ch
        }
        when {
            normalized in '0'..'9' -> sb.append(normalized)
            allowDecimal && normalized == '.' && !seenDot -> {
                seenDot = true
                sb.append('.')
            }
        }
    }
    return sb.toString()
}
