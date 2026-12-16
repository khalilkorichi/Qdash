package com.qdash.presentation.ai.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.QuickImpactPreviewState
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.TextGray

@Composable
fun QuickImpactPreviewCard(
    state: QuickImpactPreviewState,
    modifier: Modifier = Modifier
) {
    // Guard against rendering an empty shell if no impact metrics exist
    if (state.budgetLimit == null && state.goalName == null && state.debtName == null) return

    AiSmartCardShell(
        title = "معاينة التأثير المالي للعملية",
        icon = Icons.Default.Bolt,
        accentColor = ColorTokens.Warning,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.budgetLimit != null && state.budgetLimit > 0.0) {
                val isOverBudget = state.budgetSpentAfter > state.budgetLimit
                val progress = (state.budgetSpentAfter / state.budgetLimit).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "التأثير على الميزانية",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextGray
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "قبل: ${FormatterUtils.formatCurrency(state.budgetSpentBefore)}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "بعد: ${FormatterUtils.formatCurrency(state.budgetSpentAfter)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isOverBudget) ColorTokens.Danger else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (isOverBudget) ColorTokens.Danger else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "الحد الأقصى: ${FormatterUtils.formatCurrency(state.budgetLimit)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextGray
                    )
                }
            }

            if (state.goalName != null && state.goalTarget > 0.0) {
                val progress = (state.goalSavedAfter / state.goalTarget).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "الهدف: ${state.goalName}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("قبل: ${FormatterUtils.formatCurrency(state.goalSavedBefore)}", style = MaterialTheme.typography.labelSmall)
                        val goalColor = if (state.goalSavedAfter >= state.goalSavedBefore) ColorTokens.Success else ColorTokens.Danger
                        Text(
                            text = "بعد: ${FormatterUtils.formatCurrency(state.goalSavedAfter)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = goalColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (state.goalSavedAfter >= state.goalSavedBefore) ColorTokens.Success else ColorTokens.Danger,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            if (state.debtName != null && state.debtTotal > 0.0) {
                val progress = (state.debtRemainingAfter / state.debtTotal).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "الدين: ${state.debtName}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("المتبقي قبل: ${FormatterUtils.formatCurrency(state.debtRemainingBefore)}", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = "المتبقي بعد: ${FormatterUtils.formatCurrency(state.debtRemainingAfter)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (state.debtRemainingAfter < state.debtRemainingBefore) ColorTokens.Success else ColorTokens.Danger
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = ColorTokens.Danger,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}
