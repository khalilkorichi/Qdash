package com.qdash.presentation.ai.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.LowBalanceAlertState
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun LowBalanceAlertCard(
    state: LowBalanceAlertState,
    messageId: String,
    editedLimit: Double?,
    onLimitFieldChange: (String, Double) -> Unit,
    onSaveLimitClick: (String, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLimit = editedLimit ?: state.limit
    var inputVal by remember(messageId) { mutableStateOf(formatEditableAmount(currentLimit)) }
    LaunchedEffect(currentLimit) {
        if (inputVal.isNotEmpty() && inputVal.toDoubleOrNull() != currentLimit) {
            inputVal = formatEditableAmount(currentLimit)
        }
    }

    AiSmartCardShell(
        title = "تنبيه الرصيد المنخفض",
        subtitle = if (state.accountsUnderLimit.isEmpty()) "جميع الحسابات ضمن الحد الآمن" else "${state.accountsUnderLimit.size} حساب تحت الحد",
        icon = Icons.Default.WarningAmber,
        accentColor = ColorTokens.Danger,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputVal,
                    onValueChange = { raw ->
                        val sanitized = sanitizeDecimalInput(raw, allowDecimal = false)
                        inputVal = sanitized
                        onLimitFieldChange(messageId, sanitized.toDoubleOrNull() ?: 0.0)
                    },
                    label = { Text("الحد الأدنى", fontSize = 11.sp) },
                    suffix = { Text("دج", fontSize = 11.sp, color = TextGray) },
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = { onSaveLimitClick(messageId, inputVal.toDoubleOrNull() ?: 5000.0) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text("حفظ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (state.accountsUnderLimit.isEmpty()) {
                Text(
                    text = "كل الحسابات فوق الحد المضبوط حالياً.",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = ColorTokens.Success
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.accountsUnderLimit.forEach { alert ->
                        val colorHex = alert.color.let { if (it.startsWith("#")) it else "#$it" }
                        val parsedColor = remember(alert.color) {
                            try { Color(android.graphics.Color.parseColor(colorHex)) } catch (_: Exception) { ColorTokens.Danger }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(parsedColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = alert.accountName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = FormatterUtils.formatCurrency(
                                    alert.currentBalance,
                                    currencyCode = alert.currency.ifBlank { "DZD" }
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = ColorTokens.Danger,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
