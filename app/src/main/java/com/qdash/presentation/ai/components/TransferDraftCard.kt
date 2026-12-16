package com.qdash.presentation.ai.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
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
import com.qdash.domain.model.Account
import com.qdash.domain.model.TransferDraftState
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.DraftField
import com.qdash.core.utils.FormatterUtils
import com.qdash.ui.designsystem.components.AppDropdownMenu
import com.qdash.ui.designsystem.components.AppDropdownMenuItem
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun TransferDraftCard(
    draft: TransferDraftState,
    message: AiChatMessage,
    accounts: List<Account>,
    onUpdateField: (DraftField, Any) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentAmount = message.editedTransferAmount ?: draft.amount
    val currentFromId = message.editedTransferFromAccountId ?: draft.fromAccountId
    val currentToId = message.editedTransferToAccountId ?: draft.toAccountId
    val currentNote = message.editedTransferNote ?: (draft.note ?: "")
    
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val fromCurrency = accounts.find { it.id == currentFromId }?.currency?.ifBlank { "DZD" } ?: "DZD"

    var amountText by remember(message.id) { mutableStateOf(formatEditableAmount(currentAmount)) }
    LaunchedEffect(currentAmount) {
        if (amountText.isNotEmpty() && !amountText.endsWith('.') && amountText.toDoubleOrNull() != currentAmount) {
            amountText = formatEditableAmount(currentAmount)
        }
    }
    val parsedAmount = amountText.toDoubleOrNull()
    val hasValidFrom = activeAccounts.any { it.id == currentFromId }
    val hasValidTo = activeAccounts.any { it.id == currentToId }
    val isSameAccount = hasValidFrom && hasValidTo && currentFromId == currentToId
    val canConfirm = (parsedAmount != null && parsedAmount > 0.0) && hasValidFrom && hasValidTo && !isSameAccount
    
    var showFromDropdown by remember { mutableStateOf(false) }
    var showToDropdown by remember { mutableStateOf(false) }
    
    val isInteractable = !message.isTransferConfirmed && !message.isTransferCancelled
    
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
                text = "🔵 مسودة تحويل مقترحة",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            
            Text("المبلغ", fontSize = 10.sp, color = TextGray)
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val sanitized = sanitizeDecimalInput(raw)
                        amountText = sanitized
                        onUpdateField(DraftField.TRANSFER_AMOUNT, sanitized.toDoubleOrNull() ?: 0.0)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    suffix = { Text(FormatterUtils.currencySymbol(fromCurrency), fontSize = 11.sp, color = TextGray) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            } else {
                Text(FormatterUtils.formatCurrency(currentAmount, currencyCode = fromCurrency), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            Text("من حساب", fontSize = 10.sp, color = TextGray)
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable && activeAccounts.isNotEmpty()) {
                val selectedName = activeAccounts.find { it.id == currentFromId }?.name ?: "غير محدد"
                Box {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { showFromDropdown = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedName, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.ArrowDropDown, null, tint = TextGray, modifier = Modifier.size(16.dp))
                        }
                    }
                    AppDropdownMenu(expanded = showFromDropdown, onDismissRequest = { showFromDropdown = false }) {
                        activeAccounts.forEach { acc ->
                            AppDropdownMenuItem(
                                text = acc.name,
                                isSelected = acc.id == currentFromId,
                                onClick = {
                                    onUpdateField(DraftField.TRANSFER_FROM_ACCOUNT_ID, acc.id)
                                    showFromDropdown = false
                                }
                            )
                        }
                    }
                }
            } else {
                Text(accounts.find { it.id == currentFromId }?.name ?: "غير محدد", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            Text("إلى حساب", fontSize = 10.sp, color = TextGray)
            Spacer(modifier = Modifier.height(2.dp))
            if (isInteractable && activeAccounts.isNotEmpty()) {
                val selectedName = activeAccounts.find { it.id == currentToId }?.name ?: "غير محدد"
                Box {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { showToDropdown = true },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedName, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.ArrowDropDown, null, tint = TextGray, modifier = Modifier.size(16.dp))
                        }
                    }
                    AppDropdownMenu(expanded = showToDropdown, onDismissRequest = { showToDropdown = false }) {
                        activeAccounts.forEach { acc ->
                            AppDropdownMenuItem(
                                text = acc.name,
                                isSelected = acc.id == currentToId,
                                onClick = {
                                    onUpdateField(DraftField.TRANSFER_TO_ACCOUNT_ID, acc.id)
                                    showToDropdown = false
                                }
                            )
                        }
                    }
                }
            } else {
                Text(accounts.find { it.id == currentToId }?.name ?: "غير محدد", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            
            if (isInteractable) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("ملاحظة", fontSize = 10.sp, color = TextGray)
                Spacer(modifier = Modifier.height(2.dp))
                var noteText by remember(message.id) { mutableStateOf(currentNote) }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { raw ->
                        noteText = raw
                        onUpdateField(DraftField.TRANSFER_NOTE, raw)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    placeholder = { Text("أضف ملاحظة...", fontSize = 11.sp, color = TextGray) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }
            
            Spacer(modifier = Modifier.height(10.dp))
            
            when {
                message.isTransferConfirmed -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorTokens.Success.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تم التحويل بنجاح ✅", color = ColorTokens.Success, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
                    }
                }
                message.isTransferCancelled -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = ColorTokens.Danger.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("تم إلغاء التحويل ❌", color = ColorTokens.Danger, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
                    }
                }
                else -> {
                    if (isSameAccount) {
                        Text(
                            text = "اختر حسابين مختلفين",
                            color = ColorTokens.Danger,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorTokens.Danger),
                            border = BorderStroke(1.dp, ColorTokens.Danger),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("إلغاء", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onConfirm,
                            enabled = canConfirm,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ColorTokens.Success),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("تأكيد", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
