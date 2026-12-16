package com.qdash.presentation.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiProviderType
import com.qdash.ui.designsystem.components.AppCustomDialog
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun CustomAiApiKeysDialog(
    initialKeys: Map<AiProviderType, String>,
    providerKeySources: Map<AiProviderType, AiKeySource>,
    onDismiss: () -> Unit,
    onSave: (Map<AiProviderType, String>) -> Unit,
    onClear: () -> Unit
) {
    val providers = remember { AiProviderType.entries.sortedBy { it.sortOrder } }
    val inputs = remember(initialKeys) {
        mutableStateMapOf<AiProviderType, String>().apply {
            providers.forEach { put(it, initialKeys[it].orEmpty()) }
        }
    }
    var visibleProviders by remember { mutableStateOf(emptySet<AiProviderType>()) }
    val hasAnySavedKey = initialKeys.values.any { it.isNotBlank() }

    AppCustomDialog(
        onDismissRequest = onDismiss,
        title = "مفاتيح الذكاء الاصطناعي",
        subtitle = "تُحفظ مفاتيحك محلياً وتُعطى الأولوية عند الاتصال. اترك الحقل فارغاً لاستخدام المفتاح المدمج إن وُجد.",
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        confirmButtonText = "حفظ",
        onConfirm = { onSave(inputs.toMap()) },
        dismissButtonText = "إلغاء",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            providers.forEach { provider ->
                val currentVal = inputs[provider].orEmpty()
                val isVisible = provider in visibleProviders
                val source = providerKeySources[provider] ?: AiKeySource.MISSING

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = provider.displayName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        KeySourceBadge(source = source)
                    }
                    OutlinedTextField(
                        value = currentVal,
                        onValueChange = { inputs[provider] = it },
                        placeholder = { Text(provider.keyPlaceholder, fontSize = 12.sp) },
                        singleLine = true,
                        shape = ShapeTokens.Lg,
                        visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    visibleProviders = if (isVisible) {
                                        visibleProviders - provider
                                    } else {
                                        visibleProviders + provider
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (isVisible) "إخفاء المفتاح" else "إظهار المفتاح"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (hasAnySavedKey) {
                TextButton(
                    onClick = onClear,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("مسح جميع المفاتيح المحفوظة")
                }
            }
        }
    }
}

@Composable
private fun KeySourceBadge(source: AiKeySource) {
    val (label, color) = when (source) {
        AiKeySource.CUSTOM -> "خاص" to ColorTokens.Success
        AiKeySource.BUILT_IN -> "مدمج" to MaterialTheme.colorScheme.primary
        AiKeySource.MISSING -> "غير مضبوط" to ColorTokens.Warning
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(0.6.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
