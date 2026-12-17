package com.qdash.presentation.home

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.core.ui.components.*
import androidx.compose.ui.res.painterResource
import com.qdash.R
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.CategoryType
import com.qdash.domain.model.Account
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.AccountType
import com.qdash.domain.model.TransactionType
import com.qdash.ui.theme.*
import com.qdash.presentation.components.radialmenu.AddActionFabContainer
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.lifecycle.compose.collectAsStateWithLifecycle


private data class ContextTemplateData(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val suggestionText: String,
    val targetKeyword: String,
    val defaultAmount: Double,
    val note: String,
    val title: String
)

@Composable
fun ContextAwareTemplateCard(
    categories: List<com.qdash.domain.model.Category>,
    aiTimeSuggestion: com.qdash.domain.model.ContextAwareSuggestion? = null,
    onSelectTemplate: (String) -> Unit
) {
    val currentHour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val templateData = remember(currentHour) {
        when (currentHour) {
            in 6..11 -> ContextTemplateData(
                icon = Icons.Default.LightMode,
                suggestionText = "صباح الخير! هل دفعت ثمن مواصلات العمل اليوم؟",
                targetKeyword = "مواصلات",
                defaultAmount = 150.0,
                note = "تاكسي / حافلة العمل",
                title = "مواصلات الصباح"
            )
            in 12..16 -> ContextTemplateData(
                icon = Icons.Default.Coffee,
                suggestionText = "وقت الاستراحة! هل ترغب في تسجيل وجبة الغداء أو قهوة؟",
                targetKeyword = "طعام",
                defaultAmount = 450.0,
                note = "غداء / قهوة استراحة",
                title = "وجبة الغداء"
            )
            in 17..21 -> ContextTemplateData(
                icon = Icons.Default.ShoppingCart,
                suggestionText = "مساء الخير! هل قمت بشراء البقالة ومستلزمات المنزل؟",
                targetKeyword = "طعام",
                defaultAmount = 1200.0,
                note = "مشتريات البقالة المنزلية",
                title = "عشاء / بقالة المساء"
            )
            else -> ContextTemplateData(
                icon = Icons.Default.NightsStay,
                suggestionText = "سهرة سعيدة! هل قمت بتعبئة رصيد هاتف أو إنترنت؟",
                targetKeyword = "منزلي",
                defaultAmount = 500.0,
                note = "تعبئة رصيد إنترنت / هاتف",
                title = "رصيد إنترنت / مكالمات"
            )
        }
    }
    
    val icon = if (aiTimeSuggestion != null) {
        when (aiTimeSuggestion.iconName) {
            "LightMode" -> Icons.Default.LightMode
            "Coffee" -> Icons.Default.Coffee
            "ShoppingCart" -> Icons.Default.ShoppingCart
            "NightsStay" -> Icons.Default.NightsStay
            "AutoAwesome" -> Icons.Default.AutoAwesome
            else -> Icons.Default.AutoAwesome
        }
    } else {
        templateData.icon
    }
    
    val titleLabel = if (aiTimeSuggestion != null) "اقتراح ذكي بالذكاء الاصطناعي ✨" else "اقتراح ذكي حسب الوقت"
    val suggestionText = aiTimeSuggestion?.suggestionText ?: templateData.suggestionText
    val targetKeyword = aiTimeSuggestion?.targetKeyword ?: templateData.targetKeyword
    val defaultAmount = aiTimeSuggestion?.defaultAmount ?: templateData.defaultAmount
    val note = aiTimeSuggestion?.note ?: templateData.note

    val targetCategory = categories.find { it.name.contains(targetKeyword, ignoreCase = true) }
    val categoryId = targetCategory?.id

    val Primary = MaterialTheme.colorScheme.primary
    val Secondary = MaterialTheme.colorScheme.secondary
    val tintColor = if (aiTimeSuggestion != null) Secondary else Primary
    val cardBgColor = if (aiTimeSuggestion != null) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)
    }
    val borderColor = if (aiTimeSuggestion != null) {
        Secondary.copy(alpha = 0.2f)
    } else {
        Primary.copy(alpha = 0.15f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardBgColor
        ),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(tintColor.copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = tintColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = suggestionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val onTintColor = if (aiTimeSuggestion != null) {
                    MaterialTheme.colorScheme.onSecondary
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }
                Button(
                    onClick = {
                        val draft = org.json.JSONObject().apply {
                            put("amount", defaultAmount)
                            put("type", "EXPENSE")
                            if (categoryId != null) put("categoryId", categoryId) else put("categoryId", org.json.JSONObject.NULL)
                            put("notes", note)
                        }.toString()
                        onSelectTemplate(draft)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tintColor,
                        contentColor = onTintColor
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = onTintColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "سجل الآن (${FormatterUtils.formatCurrency(defaultAmount)})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = onTintColor
                    )
                }
            }
        }
    }
}

@Composable
fun AiProactiveInsightsSection(
    insights: List<String>,
    modifier: Modifier = Modifier
) {
    if (insights.isEmpty()) return
    
    val Secondary = MaterialTheme.colorScheme.secondary
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "تحليلات وتوقعات ذكية",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            items(insights.size, key = { "${it}_${insights[it]}" }) { idx ->
                val insight = insights[idx]
                Card(
                    modifier = Modifier.width(284.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(Secondary.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Insights,
                                contentDescription = null,
                                tint = Secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = FormatterUtils.convertNumerals(insight),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
