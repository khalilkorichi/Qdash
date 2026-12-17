package com.qdash.ui.designsystem.components.currency

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.ExchangeRate
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens
import com.qdash.ui.designsystem.tokens.SpacingTokens
import com.qdash.ui.theme.LocalIsDarkTheme

/**
 * Currency item for Parallel Market Tab displaying independent buy and sell rates with trend indicators
 * and an official-vs-parallel spread bar for instant Algerian Square context.
 */
@Composable
fun ParallelMarketRateCard(
    rate: ExchangeRate,
    useWesternNumerals: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val secondaryText = if (isDark) ColorTokens.TextSecondaryDark else ColorTokens.TextSecondaryLight
    val buyText = remember(rate.parallelBuyRate, useWesternNumerals) {
        rate.parallelBuyRate?.let {
            FormatterUtils.convertNumerals("${FormatterUtils.formatDecimalTwo(it)} دج", useWesternNumerals)
        } ?: "—"
    }
    val sellText = remember(rate.parallelSellRate, useWesternNumerals) {
        rate.parallelSellRate?.let {
            FormatterUtils.convertNumerals("${FormatterUtils.formatDecimalTwo(it)} دج", useWesternNumerals)
        } ?: "—"
    }
    val officialText = remember(rate.officialBuyRate, useWesternNumerals) {
        FormatterUtils.convertNumerals("${FormatterUtils.formatDecimalTwo(rate.officialBuyRate)} دج", useWesternNumerals)
    }
    val spreadPct = if (rate.officialBuyRate > 0.0 && rate.parallelBuyRate != null && rate.parallelBuyRate > 0.0) {
        (((rate.parallelBuyRate - rate.officialBuyRate) / rate.officialBuyRate) * 100.0).toInt()
    } else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Xxs),
        shape = ShapeTokens.Md,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Flag + Name + Code
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = rate.countryFlagEmoji,
                        fontSize = 28.sp,
                        modifier = Modifier.padding(end = SpacingTokens.Sm)
                    )
                    Column {
                        Text(
                            text = rate.currencyName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${rate.currencyCode} (سوق موازي)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = secondaryText
                        )
                    }
                }

                // Buy / Sell rates with independent trend indicators
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RateDirectionIndicator(trend = rate.parallelBuyTrend, useWesternNumerals = useWesternNumerals)
                        Spacer(Modifier.width(SpacingTokens.Sm))
                        Text(
                            text = "شراء: $buyText",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ColorTokens.Success
                        )
                    }
                    Spacer(Modifier.height(SpacingTokens.Sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RateDirectionIndicator(trend = rate.parallelSellTrend, useWesternNumerals = useWesternNumerals)
                        Spacer(Modifier.width(SpacingTokens.Sm))
                        Text(
                            text = "بيع: $sellText",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Official vs Parallel Spread Mini Bar
            if (spreadPct != null && rate.parallelBuyRate != null) {
                val officialRatio = (rate.officialBuyRate / rate.parallelBuyRate).toFloat().coerceIn(0.1f, 1.0f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الرسمي: $officialText",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                        val spreadLabel = if (spreadPct >= 0) "+$spreadPct% عن الرسمي" else "$spreadPct% عن الرسمي"
                        Text(
                            text = com.qdash.core.utils.FormatterUtils.convertNumerals(spreadLabel, useWesternNumerals),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (spreadPct > 0) ColorTokens.Warning else ColorTokens.Success
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(ColorTokens.Warning.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(officialRatio)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                        )
                    }
                }
            }
        }
    }
}
