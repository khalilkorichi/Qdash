package com.qdash.presentation.ai.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelAvailability
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiModelInfo
import com.qdash.domain.ai.AiProviderStatus
import com.qdash.domain.ai.AiProviderType
import com.qdash.ui.designsystem.components.AppBottomSheet
import com.qdash.ui.designsystem.components.AppCircleIconButton
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun AiModelPickerChip(
    selectedModelId: String,
    models: List<AiModelInfo>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val selectedModel = remember(selectedModelId, models) {
        models.firstOrNull { it.id == selectedModelId } ?: AiModelCatalog.resolveModel(selectedModelId)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(if (compact) 12.dp else 18.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = if (compact) 0.08f else 0.06f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 12.dp,
                vertical = if (compact) 5.dp else 7.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (compact) 13.dp else 15.dp)
            )
            Text(
                text = formatModelDisplayName(selectedModel.name),
                style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium)
                    .copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "تغيير النموذج",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(if (compact) 15.dp else 18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiModelPickerSheet(
    selectedModelId: String,
    models: List<AiModelInfo>,
    onModelSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    availability: Map<String, AiModelAvailability> = emptyMap(),
    latencyMs: Map<String, Long> = emptyMap(),
    providerStatuses: Map<AiProviderType, AiProviderStatus> = emptyMap(),
    providerKeySources: Map<AiProviderType, AiKeySource> = emptyMap(),
    isRefreshing: Boolean = false,
    onRefreshCatalog: (() -> Unit)? = null,
    onTestModel: ((String) -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf<AiProviderType?>(null) }
    var freeOnly by remember { mutableStateOf(false) }

    val filteredModels = remember(models, searchQuery, selectedProvider, freeOnly) {
        val q = searchQuery.trim().lowercase()
        models.filter { m ->
            (selectedProvider == null || m.provider == selectedProvider) &&
                (!freeOnly || m.isFreeTier) &&
                (q.isEmpty() || m.name.lowercase().contains(q) ||
                    m.vendor.lowercase().contains(q) ||
                    m.id.lowercase().contains(q) ||
                    m.descriptionAr.lowercase().contains(q))
        }.sortedWith(
            compareBy<AiModelInfo> { it.provider.sortOrder }
                .thenByDescending { it.isRecommended }
                .thenByDescending { it.isFreeTier }
                .thenBy { it.name }
        )
    }

    val grouped = remember(filteredModels) { filteredModels.groupBy { it.provider } }

    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "اختر نموذج الذكاء الاصطناعي",
        subtitle = "النماذج محدّثة ومتصلة بـ ${AiProviderType.entries.size} مزودين — التحديث لا يستهلك من حصتك",
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Search + Refresh row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن نموذج أو مزود...", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "مسح", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodySmall,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (onRefreshCatalog != null) {
                    if (isRefreshing) {
                        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        AppCircleIconButton(
                            icon = Icons.Rounded.Sync,
                            contentDescription = "تحديث حالة المزودين",
                            onClick = onRefreshCatalog,
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val chipColors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surface,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
            )
            val unselectedChipBorder = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = false,
                borderColor = MaterialTheme.colorScheme.outline
            )
            val selectedChipBorder = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = true,
                borderColor = MaterialTheme.colorScheme.outline,
                selectedBorderColor = MaterialTheme.colorScheme.primary,
                selectedBorderWidth = 1.dp
            )

            // Provider + Free filter chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "filter_all") {
                    val isAll = selectedProvider == null
                    FilterChip(
                        selected = isAll,
                        onClick = { selectedProvider = null },
                        colors = chipColors,
                        border = if (isAll) selectedChipBorder else unselectedChipBorder,
                        shape = ShapeTokens.Full,
                        label = { Text("الكل", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                    )
                }
                item(key = "filter_free") {
                    FilterChip(
                        selected = freeOnly,
                        onClick = { freeOnly = !freeOnly },
                        colors = chipColors,
                        border = if (freeOnly) selectedChipBorder else unselectedChipBorder,
                        shape = ShapeTokens.Full,
                        label = { Text("مجاني فقط", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                    )
                }
                items(AiModelCatalog.sortedProviders(), key = { it.name }) { provider ->
                    val isSelected = selectedProvider == provider
                    val dotColor = providerDotColor(providerStatuses[provider], providerKeySources[provider])
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedProvider = if (isSelected) null else provider },
                        colors = chipColors,
                        border = if (isSelected) selectedChipBorder else unselectedChipBorder,
                        shape = ShapeTokens.Full,
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        },
                        label = { Text(provider.displayName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (filteredModels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "لا توجد نماذج مطابقة للبحث.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    grouped.forEach { (provider, providerModels) ->
                        item(key = "header_${provider.name}") {
                            ProviderGroupHeader(
                                provider = provider,
                                count = providerModels.size,
                                status = providerStatuses[provider],
                                keySource = providerKeySources[provider]
                            )
                        }
                        items(providerModels, key = { it.id }) { model ->
                            ModelOptionCard(
                                model = model,
                                isSelected = model.id == selectedModelId,
                                status = availability[model.id] ?: defaultStatusFor(model, providerKeySources[model.provider]),
                                latencyMs = latencyMs[model.id],
                                onSelect = {
                                    onModelSelected(model.id)
                                    onDismiss()
                                },
                                onTest = onTestModel?.let { fn -> { fn(model.id) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderGroupHeader(
    provider: AiProviderType,
    count: Int,
    status: AiProviderStatus?,
    keySource: AiKeySource?
) {
    val dotColor = providerDotColor(status, keySource)
    val hint = when {
        status == AiProviderStatus.AUTH_ERROR -> "المفتاح منتهي أو غير صالح — حدّثه من الإعدادات"
        status == AiProviderStatus.NO_KEY || keySource == AiKeySource.MISSING -> "يتطلب مفتاح API من الإعدادات ← متقدم"
        status == AiProviderStatus.CONNECTED -> "متصل"
        status == AiProviderStatus.NETWORK_ERROR -> "تعذّر الوصول حالياً"
        keySource == AiKeySource.CUSTOM -> "مفتاح خاص مفعّل"
        keySource == AiKeySource.BUILT_IN -> "مفتاح مدمج"
        else -> null
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = formatArabicModelCount(count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = if (status == AiProviderStatus.AUTH_ERROR) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelOptionCard(
    model: AiModelInfo,
    isSelected: Boolean,
    status: AiModelAvailability,
    latencyMs: Long?,
    onSelect: () -> Unit,
    onTest: (() -> Unit)?
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val bgColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModelStatusIndicator(status)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatModelDisplayName(model.name),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (model.descriptionAr.isNotBlank()) {
                        Text(
                            text = model.descriptionAr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onTest != null && status != AiModelAvailability.REQUIRES_KEY) {
                    if (status == AiModelAvailability.CHECKING) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        AppCircleIconButton(
                            icon = Icons.Rounded.PlayArrow,
                            contentDescription = "اختبار النموذج",
                            onClick = onTest,
                            size = 30.dp,
                            iconSize = 16.dp,
                            tint = MaterialTheme.colorScheme.onSurface,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            borderColor = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "محدد",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (model.isRecommended) ModelTagBadge("موصى به", MaterialTheme.colorScheme.primary)
                if (model.isFreeTier) ModelTagBadge("مجاني", ColorTokens.Success)
                else ModelTagBadge("BYOK / مدفوع", ColorTokens.Warning)
                if (model.supportsTools) ModelTagBadge("أدوات", ColorTokens.Info)
                if (model.supportsVision) ModelTagBadge("صور", ColorTokens.Info)
                if (model.supportsThinking) ModelTagBadge("تفكير", MaterialTheme.colorScheme.secondary)
                ModelTagBadge(model.formattedContext, MaterialTheme.colorScheme.onSurfaceVariant)
                if (latencyMs != null && status == AiModelAvailability.AVAILABLE) {
                    ModelTagBadge("${latencyMs}ms", ColorTokens.Success)
                }
            }
        }
    }
}

@Composable
private fun ModelTagBadge(text: String, color: Color) {
    Surface(
        shape = ShapeTokens.Full,
        color = color.copy(alpha = 0.11f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ModelStatusIndicator(status: AiModelAvailability) {
    when (status) {
        AiModelAvailability.CHECKING -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        AiModelAvailability.AVAILABLE -> Icon(Icons.Rounded.CheckCircle, contentDescription = "متوفر", tint = ColorTokens.Success, modifier = Modifier.size(15.dp))
        AiModelAvailability.AUTH_ERROR -> Icon(Icons.Rounded.Key, contentDescription = "خطأ في المفتاح", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
        AiModelAvailability.UNAVAILABLE -> Icon(Icons.Rounded.Cancel, contentDescription = "غير متوفر", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
        AiModelAvailability.REQUIRES_KEY -> Icon(Icons.Rounded.Key, contentDescription = "يتطلب مفتاح", tint = ColorTokens.Warning, modifier = Modifier.size(15.dp))
        AiModelAvailability.UNKNOWN -> Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
}

private fun defaultStatusFor(model: AiModelInfo, keySource: AiKeySource?): AiModelAvailability =
    if (keySource == AiKeySource.MISSING) AiModelAvailability.REQUIRES_KEY else AiModelAvailability.UNKNOWN

@Composable
private fun providerDotColor(status: AiProviderStatus?, keySource: AiKeySource?): Color = when {
    status == AiProviderStatus.CONNECTED -> ColorTokens.Success
    status == AiProviderStatus.AUTH_ERROR -> MaterialTheme.colorScheme.error
    status == AiProviderStatus.NO_KEY || keySource == AiKeySource.MISSING -> ColorTokens.Warning
    status == AiProviderStatus.NETWORK_ERROR -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
    else -> MaterialTheme.colorScheme.outline
}

/**
 * Avoids awkward RTL parenthesis flipping on mixed Latin/Arabic model names
 * such as "Gemini Flash (الأحدث)" by rendering them cleanly with a dot separator.
 */
fun formatModelDisplayName(raw: String): String {
    val open = raw.indexOf('(')
    val close = raw.lastIndexOf(')')
    if (open > 0 && close == raw.lastIndex) {
        val base = raw.substring(0, open).trim()
        val tag = raw.substring(open + 1, close).trim()
        if (base.isNotEmpty() && tag.isNotEmpty()) return "$base · $tag"
    }
    return raw
}

fun formatArabicModelCount(count: Int): String = when {
    count == 1 -> "نموذج واحد"
    count == 2 -> "نموذجان"
    count in 3..10 -> "$count نماذج"
    else -> "$count نموذجاً"
}
