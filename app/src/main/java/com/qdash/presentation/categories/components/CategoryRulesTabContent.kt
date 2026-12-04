package com.qdash.presentation.categories.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qdash.core.ui.components.EmptyStateView
import com.qdash.data.local.entities.CategoryRuleEntity
import com.qdash.domain.model.Category
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun CategoryRulesTabContent(
    rules: List<CategoryRuleEntity>,
    categories: List<Category>,
    onAddRule: (keyword: String, categoryId: Long) -> Unit,
    onToggleRule: (CategoryRuleEntity, Boolean) -> Unit,
    onDeleteRule: (CategoryRuleEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppButton(
            onClick = { showAddRuleDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            variant = ButtonVariant.SOLID,
            intent = ButtonIntent.PRIMARY,
            shape = ShapeTokens.Lg,
            leadingIcon = { Icon(Icons.Default.Add, contentDescription = "إضافة قاعدة") }
        ) {
            Text(
                text = "إضافة قاعدة تصنيف تلقائي",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (rules.isEmpty()) {
            EmptyStateView(
                title = "لا توجد قواعد تصنيف تلقائي بعد",
                description = "أضف كلمات مفتاحية (مثل: ياسير، سونلغاز، فليكسي، كراء) ليقوم التطبيق باقتراح الفئة المناسبة تلقائياً عند تسجيل أي معاملة.",
                icon = Icons.Default.AutoAwesome,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                items(rules, key = { it.id }) { rule ->
                    val catName = categoriesById[rule.categoryId]?.name ?: "فئة محذوفة"
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        variant = CardVariant.SOLID,
                        shape = ShapeTokens.Xl,
                        backgroundColor = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(primary.copy(alpha = 0.12f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "قاعدة تلقائية",
                                        tint = primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "«${rule.keyword}»",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "الفئة: $catName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Switch(
                                    checked = rule.isActive,
                                    onCheckedChange = { onToggleRule(rule, it) },
                                    modifier = Modifier.scale(0.8f)
                                )
                                AppCircleIconButton(
                                    icon = Icons.Default.Delete,
                                    contentDescription = "حذف القاعدة",
                                    tint = ColorTokens.Danger,
                                    containerColor = ColorTokens.Danger.copy(alpha = 0.10f),
                                    size = 34.dp,
                                    iconSize = 17.dp,
                                    onClick = { onDeleteRule(rule) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        var keyword by remember { mutableStateOf("") }
        var selectedCategoryId by remember(categories) {
            mutableStateOf(categories.firstOrNull()?.id)
        }

        AppCustomDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = "قاعدة تصنيف تلقائي جديدة",
            subtitle = "عندما يحتوي وصف المعاملة على هذه الكلمة، سيتم ربطها بالفئة المختارة",
            icon = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "قاعدة جديدة",
                    tint = primary
                )
            },
            confirmButtonText = "حفظ القاعدة",
            confirmEnabled = keyword.isNotBlank() && selectedCategoryId != null,
            onConfirm = {
                selectedCategoryId?.let { catId ->
                    onAddRule(keyword.trim(), catId)
                    showAddRuleDialog = false
                }
            },
            dismissButtonText = "إلغاء"
        ) {
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                label = { Text("الكلمة المفتاحية (مثال: ياسير، سونلغاز)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "اختر الفئة المرتبطة:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(categories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name, maxLines = 1) }
                    )
                }
            }
        }
    }
}
