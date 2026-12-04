package com.qdash.presentation.debt.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.Account
import com.qdash.domain.model.Debt
import com.qdash.domain.model.DebtPaymentType
import com.qdash.domain.model.InstallmentDebt
import com.qdash.domain.model.RegularDebt
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.theme.ExpenseRed
import com.qdash.ui.theme.TextGray


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordRegularPaymentDialog(
    debt: RegularDebt,
    accounts: List<Account>,
    onDismissRequest: () -> Unit,
    onConfirm: (
        amount: Double,
        note: String?,
        date: Long,
        accountId: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var paymentAmount by remember(debt.id) { mutableStateOf(debt.remainingAmount.toInt().toString()) }
    var paymentNote by remember(debt.id) { mutableStateOf("") }
    var sourceAccountId by remember(debt.id) {
        mutableStateOf<Long?>(
            debt.linkedAccountId?.takeIf { linkedId -> accounts.any { it.id == linkedId } }
                ?: accounts.firstOrNull()?.id
        )
    }
    var paymentDate by remember(debt.id) { mutableStateOf(System.currentTimeMillis()) }
    var showPaymentDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(accounts, debt.linkedAccountId) {
        if (accounts.isNotEmpty() && (sourceAccountId == null || accounts.none { it.id == sourceAccountId })) {
            sourceAccountId = debt.linkedAccountId?.takeIf { linkedId -> accounts.any { it.id == linkedId } }
                ?: accounts.first().id
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("تسديد سلفة", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الدين: ${debt.title}", fontWeight = FontWeight.Medium, color = ExpenseRed)
                Text("المتبقي الكلي: ${com.qdash.core.utils.FormatterUtils.formatCurrency(debt.remainingAmount)}", style = MaterialTheme.typography.bodySmall)

                AppInput(
                    value = paymentAmount,
                    onValueChange = { paymentAmount = it },
                    label = "مبلغ السداد المدفوع (د.ج)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = com.qdash.core.utils.ThousandsSeparatorTransformation()
                )

                AppInput(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = "ملاحظة / رقم الإيصال"
                )

                Text("تاريخ عملية السداد:", style = MaterialTheme.typography.labelSmall)
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    variant = CardVariant.FLAT,
                    onClick = { showPaymentDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DateRange, null, tint = ExpenseRed, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatDate(paymentDate),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(Icons.Default.Edit, null, tint = TextGray, modifier = Modifier.size(16.dp))
                    }
                }

                if (showPaymentDatePicker) {
                    AppDatePickerDialog(
                        initialSelectedDateMillis = paymentDate,
                        onDismissRequest = { showPaymentDatePicker = false },
                        onDateSelected = { paymentDate = it },
                        confirmButtonColor = ExpenseRed
                    )
                }

                Text("الخصم من حساب:", style = MaterialTheme.typography.labelSmall)
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedAccountName = accounts.find { it.id == sourceAccountId }?.name ?: "اختر الحساب"
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = CardVariant.FLAT,
                        onClick = { expanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedAccountName)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        accounts.forEach { account ->
                            DropdownMenuItem(
                                text = { Text("${account.name} (رصيد: ${com.qdash.core.utils.FormatterUtils.formatCurrency(account.balance)})") },
                                onClick = {
                                    sourceAccountId = account.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = {
                    val amount = paymentAmount.toDoubleOrNull() ?: 0.0
                    if (paymentAmount.isBlank() || amount <= 0.0) {
                        Toast.makeText(context, "الرجاء إدخال مبلغ دفع صالح أكبر من الصفر", Toast.LENGTH_SHORT).show()
                    } else if (sourceAccountId == null) {
                        Toast.makeText(context, "الرجاء تحديد الحساب مصدر السداد", Toast.LENGTH_SHORT).show()
                    } else if (amount > debt.remainingAmount) {
                        Toast.makeText(context, "المبلغ المدفوع أكبر من قيمة الدين المتبقية (${com.qdash.core.utils.FormatterUtils.formatCurrency(debt.remainingAmount)})!", Toast.LENGTH_LONG).show()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm(amount, paymentNote.ifBlank { null }, paymentDate, sourceAccountId!!)
                    }
                },
                variant = ButtonVariant.SOLID,
                intent = ButtonIntent.DANGER
            ) {
                Text("تسجيل السداد", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            AppButton(
                onClick = onDismissRequest,
                variant = ButtonVariant.LIGHT,
                intent = ButtonIntent.PRIMARY
            ) {
                Text("إلغاء", fontWeight = FontWeight.Bold)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordInstallmentPaymentDialog(
    debt: InstallmentDebt,
    accounts: List<Account>,
    onDismissRequest: () -> Unit,
    onConfirm: (
        amount: Double,
        paymentType: DebtPaymentType,
        note: String?,
        date: Long,
        accountId: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var paymentAmount by remember(debt.id) {
        mutableStateOf(minOf(debt.minimumPayment, debt.remainingAmount).toInt().toString())
    }
    var paymentType by remember(debt.id) { mutableStateOf(DebtPaymentType.MINIMUM) }
    var paymentNote by remember(debt.id) { mutableStateOf("") }
    var sourceAccountId by remember(debt.id) {
        mutableStateOf<Long?>(
            debt.linkedAccountId?.takeIf { linkedId -> accounts.any { it.id == linkedId } }
                ?: accounts.firstOrNull()?.id
        )
    }
    var paymentDate by remember(debt.id) { mutableStateOf(System.currentTimeMillis()) }
    var showPaymentDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(accounts, debt.linkedAccountId) {
        if (accounts.isNotEmpty() && (sourceAccountId == null || accounts.none { it.id == sourceAccountId })) {
            sourceAccountId = debt.linkedAccountId?.takeIf { linkedId -> accounts.any { it.id == linkedId } }
                ?: accounts.first().id
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text("تسديد قسط", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("الدين: ${debt.title}", fontWeight = FontWeight.Medium, color = ExpenseRed)
                Text("المتبقي الكلي: ${com.qdash.core.utils.FormatterUtils.formatCurrency(debt.remainingAmount)} | القسط الأساسي: ${com.qdash.core.utils.FormatterUtils.formatCurrency(debt.minimumPayment)}", style = MaterialTheme.typography.bodySmall)

                Text("نوع السداد / الدفعة:", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(DebtPaymentType.MINIMUM to "القسط الشهري الأساسي", DebtPaymentType.EXTRA to "سداد مبكر / إضافي").forEach { (type, label) ->
                        val isSelected = paymentType == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) ExpenseRed.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, if (isSelected) ExpenseRed else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { 
                                    paymentType = type 
                                    if (type == DebtPaymentType.MINIMUM) {
                                        paymentAmount = debt.minimumPayment.toInt().toString()
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = label, fontWeight = FontWeight.Bold, color = if (isSelected) ExpenseRed else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                }

                AppInput(
                    value = paymentAmount,
                    onValueChange = { paymentAmount = it },
                    label = "مبلغ القسط (د.ج)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = com.qdash.core.utils.ThousandsSeparatorTransformation()
                )

                AppInput(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = "ملاحظة / رقم الإيصال"
                )

                Text("تاريخ دفعة السداد:", style = MaterialTheme.typography.labelSmall)
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    variant = CardVariant.FLAT,
                    onClick = { showPaymentDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DateRange, null, tint = ExpenseRed, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatDate(paymentDate),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(Icons.Default.Edit, null, tint = TextGray, modifier = Modifier.size(16.dp))
                    }
                }

                if (showPaymentDatePicker) {
                    AppDatePickerDialog(
                        initialSelectedDateMillis = paymentDate,
                        onDismissRequest = { showPaymentDatePicker = false },
                        onDateSelected = { paymentDate = it },
                        confirmButtonColor = ExpenseRed
                    )
                }

                Text("الدفع من حساب:", style = MaterialTheme.typography.labelSmall)
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    val selectedAccountName = accounts.find { it.id == sourceAccountId }?.name ?: "اختر الحساب"
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = CardVariant.FLAT,
                        onClick = { expanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedAccountName)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        accounts.forEach { account ->
                            DropdownMenuItem(
                                text = { Text("${account.name} (رصيد: ${com.qdash.core.utils.FormatterUtils.formatCurrency(account.balance)})") },
                                onClick = {
                                    sourceAccountId = account.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = {
                    val amount = paymentAmount.toDoubleOrNull() ?: 0.0
                    if (paymentAmount.isBlank() || amount <= 0.0) {
                        Toast.makeText(context, "الرجاء إدخال مبلغ دفع صالح أكبر من الصفر", Toast.LENGTH_SHORT).show()
                    } else if (sourceAccountId == null) {
                        Toast.makeText(context, "الرجاء تحديد الحساب مصدر السداد", Toast.LENGTH_SHORT).show()
                    } else if (amount > debt.remainingAmount) {
                        Toast.makeText(context, "المبلغ المدفوع أكبر من قيمة الدين المتبقية (${com.qdash.core.utils.FormatterUtils.formatCurrency(debt.remainingAmount)})!", Toast.LENGTH_LONG).show()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm(amount, paymentType, paymentNote.ifBlank { null }, paymentDate, sourceAccountId!!)
                    }
                },
                variant = ButtonVariant.SOLID,
                intent = ButtonIntent.SUCCESS
            ) {
                Text("تسديد", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            AppButton(
                onClick = onDismissRequest,
                variant = ButtonVariant.LIGHT,
                intent = ButtonIntent.PRIMARY
            ) {
                Text("إلغاء", fontWeight = FontWeight.Bold)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}
