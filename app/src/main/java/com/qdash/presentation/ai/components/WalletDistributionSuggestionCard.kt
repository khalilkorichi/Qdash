package com.qdash.presentation.ai.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.WalletDistributionSuggestion
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun WalletDistributionSuggestionCard(
    suggestion: WalletDistributionSuggestion,
    modifier: Modifier = Modifier
) {
    AiSmartCardShell(
        title = "مقترح توزيع أرصدة المحفظة",
        subtitle = "توزيع متوازن لتخفيف مخاطر السيولة بين الحسابات الفعالة",
        icon = Icons.Default.PieChart,
        accentColor = ColorTokens.Info,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            suggestion.items.forEach { item ->
                val colorHex = item.color.let { if (it.startsWith("#")) it else "#$it" }
                val parsedColor = remember(item.color) {
                    try { Color(android.graphics.Color.parseColor(colorHex)) } catch (_: Exception) { ColorTokens.Info }
                }
                val progress = (item.suggestedPercentage / 100.0).toFloat().coerceIn(0f, 1f)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.accountName,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val itemCurrency = item.currency.ifBlank { "DZD" }
                        Text(
                            text = "${FormatterUtils.formatCurrency(item.currentBalance, currencyCode = itemCurrency)} ← ${FormatterUtils.formatCurrency(item.suggestedBalance, currencyCode = itemCurrency)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = TextGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = parsedColor,
                        trackColor = parsedColor.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}
