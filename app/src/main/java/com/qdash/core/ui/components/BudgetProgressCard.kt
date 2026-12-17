package com.qdash.core.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.*
import com.qdash.ui.theme.*
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*


@Composable
fun BudgetProgressCard(
    category: Category,
    currentUsage: Double,
    modifier: Modifier = Modifier
) {
    val limit = category.budgetLimit ?: return
    val ratio = currentUsage / limit
    val progress = ratio.coerceIn(0.0, 1.0).toFloat()
    val percentValue = (ratio * 100).toInt()

    val fallbackPrimary = MaterialTheme.colorScheme.primary
    val catColor = remember(category.color, fallbackPrimary) {
        com.qdash.presentation.components.safeParseColor(category.color, fallbackPrimary)
    }
    val barColor = if (ratio >= 0.8) ExpenseRed else catColor

    AppCard(
        modifier = modifier.fillMaxWidth(),
        variant = CardVariant.OUTLINED,
        shape = ShapeTokens.Lg,
        backgroundColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(catColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ميزانية ${category.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "$percentValue%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = barColor
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val cal = remember { java.util.Calendar.getInstance() }
            val monthElapsedFraction = remember(cal) {
                val day = cal.get(java.util.Calendar.DAY_OF_MONTH).toFloat()
                val totalDays = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH).coerceAtLeast(1).toFloat()
                (day / totalDays).coerceIn(0.02f, 0.98f)
            }
            val isFastBurnRate = ratio > monthElapsedFraction + 0.12 && ratio < 1.0

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                )
                // Burn-rate time-pace marker
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * monthElapsedFraction - 1.5.dp)
                        .width(3.dp)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "المستهلك: ${FormatterUtils.formatCurrency(currentUsage)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "الأقصى: ${FormatterUtils.formatCurrency(limit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (ratio >= 1.0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "تجاوز الميزانية",
                        tint = ExpenseRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "لقد تجاوزت الحد المسموح به لهذه الميزانية!",
                        style = MaterialTheme.typography.labelSmall,
                        color = ExpenseRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (ratio >= 0.8) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "تحذير الميزانية",
                        tint = SavingsAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "انتباه: لقد استهلكت أكثر من 80% من ميزانيتك!",
                        style = MaterialTheme.typography.labelSmall,
                        color = SavingsAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (isFastBurnRate) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = "وتيرة صرف سريعة",
                        tint = SavingsAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "وتيرة الصرف ($percentValue%) أسرع من انقضاء الشهر (${(monthElapsedFraction * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SavingsAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
