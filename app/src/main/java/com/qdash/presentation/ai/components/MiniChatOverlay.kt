package com.qdash.presentation.ai.components

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.model.SavingGoal
import com.qdash.domain.model.RecentActivitySummary
import com.qdash.domain.model.WalletDistributionSuggestion
import com.qdash.domain.model.LowBalanceAlertState
import com.qdash.domain.model.TransferDraftState
import com.qdash.domain.model.SelectedAccountDetailsState
import com.qdash.domain.model.QuickImpactPreviewState
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.DraftField
import com.qdash.ui.theme.TextGray
import kotlinx.coroutines.launch
import com.qdash.core.utils.FormatterUtils
import androidx.compose.ui.text.style.TextOverflow
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*

import com.qdash.presentation.ai.AiModelInfo
import com.qdash.presentation.ai.AiErrorState
import com.qdash.presentation.ai.components.AppErrorBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniChatOverlay(
    messages: List<AiChatMessage>,
    suggestions: List<String>,
    isLoading: Boolean,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onConfirmDraft: (String) -> Unit,
    onCancelDraft: (String) -> Unit,
    onUpdateDraftField: ((String, DraftField, Any) -> Unit)? = null,
    onConfirmTransfer: ((String) -> Unit)? = null,
    onCancelTransfer: ((String) -> Unit)? = null,
    onSaveLowBalanceLimit: ((String, Double) -> Unit)? = null,
    onUpdateLowBalanceLimitField: ((String, Double) -> Unit)? = null,
    onDuplicateTransaction: ((Transaction) -> Unit)? = null,
    onStartEditingTransaction: ((String, Transaction) -> Unit)? = null,
    onFullScreenClick: () -> Unit,
    onCloseClick: () -> Unit,
    selectedModelId: String,
    models: List<AiModelInfo>,
    onModelSelected: (String) -> Unit,
    accounts: List<Account> = emptyList(),
    categories: List<Category> = emptyList(),
    error: AiErrorState? = null,
    onRetryClick: () -> Unit = {},
    onDismissErrorClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val speechHelper = remember { SpeechRecognizerHelper(context) }
    var isListening by remember { mutableStateOf(false) }

    DisposableEffect(speechHelper) {
        onDispose {
            speechHelper.destroy()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                isListening = true
                speechHelper.startListening(
                    onResult = { text ->
                        onInputTextChange(text)
                        isListening = false
                    },
                    onError = { err ->
                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        isListening = false
                    },
                    onReadyForSpeech = {
                        isListening = true
                    }
                )
            } else {
                Toast.makeText(context, "الرجاء منح صلاحية الميكروفون لاستخدام الإدخال الصوتي", Toast.LENGTH_LONG).show()
            }
        }
    )

    // Scroll to bottom when new messages arrive
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            coroutineScope.launch {
                listState.animateScrollToItem(messages.size - 1)
            }
        }
    }

    Card(
        modifier = modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .height(500.dp)
            .shadow(16.dp, shape = RoundedCornerShape(24.dp))
            .border(
                BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline
                ),
                shape = RoundedCornerShape(24.dp)
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "مساعدك المالي الذكي",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )

                IconButton(onClick = onFullScreenClick) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = "ملء الشاشة",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }

                IconButton(onClick = onCloseClick) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إغلاق",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            // Model Selector Pill Row for Overlay
            var isModelDropdownExpanded by remember { mutableStateOf(false) }
            val selectedModel = models.find { it.id == selectedModelId } ?: models.firstOrNull()
            val groupedModels = remember(models) { models.groupBy { it.provider } }
            val sortedProviders = remember(groupedModels) {
                groupedModels.keys.sortedWith { a, b ->
                    when {
                        a == "Google" && b != "Google" -> -1
                        b == "Google" && a != "Google" -> 1
                        a == "Z.ai" && b != "Z.ai" -> -1
                        b == "Z.ai" && a != "Z.ai" -> 1
                        else -> a.compareTo(b)
                    }
                }
            }
            var expandedProviders by remember { mutableStateOf(setOf("Google")) }

            if (selectedModel != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "النموذج النشط:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Box {
                        Surface(
                            onClick = { isModelDropdownExpanded = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = selectedModel.name,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = if (isModelDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isModelDropdownExpanded,
                            onDismissRequest = { isModelDropdownExpanded = false },
                            modifier = Modifier
                                .widthIn(min = 240.dp, max = 280.dp)
                                .heightIn(max = 320.dp)
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            sortedProviders.forEachIndexed { index, provider ->
                                val isProviderExpanded = expandedProviders.contains(provider)
                                val providerModels = groupedModels[provider].orEmpty()
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$provider (${providerModels.size})",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 13.sp
                                            )
                                            Icon(
                                                imageVector = if (isProviderExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        expandedProviders = if (isProviderExpanded) {
                                            expandedProviders - provider
                                        } else {
                                            expandedProviders + provider
                                        }
                                    }
                                )

                                if (isProviderExpanded) {
                                    providerModels.forEach { model ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = model.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (model.id == selectedModelId) FontWeight.Bold else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                onModelSelected(model.id)
                                                isModelDropdownExpanded = false
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = if (model.id == selectedModelId) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            modifier = Modifier.padding(start = 8.dp)
                                        )
                                    }
                                }

                                if (index < sortedProviders.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
            }

            // Messages & Suggestions Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (messages.isEmpty()) {
                    // Welcome placeholder
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            tint = TextGray.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "أنا هنا لمساعدتك! يمكنك إضافة معاملة بسرعة أو الاستفسار عن ميزانيتك.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextGray
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages) { message ->
                            ChatBubbleItem(
                                message = message,
                                accounts = accounts,
                                categories = categories,
                                onConfirmDraft = { onConfirmDraft(message.id) },
                                onCancelDraft = { onCancelDraft(message.id) },
                                onUpdateDraftField = { field, value ->
                                    onUpdateDraftField?.invoke(message.id, field, value)
                                },
                                onConfirmTransfer = { onConfirmTransfer?.invoke(message.id) },
                                onCancelTransfer = { onCancelTransfer?.invoke(message.id) },
                                onSaveLowBalanceLimit = { limit -> onSaveLowBalanceLimit?.invoke(message.id, limit) },
                                onUpdateLowBalanceLimitField = { limit -> onUpdateLowBalanceLimitField?.invoke(message.id, limit) },
                                onDuplicateTransaction = onDuplicateTransaction,
                                onStartEditingTransaction = onStartEditingTransaction,
                                isCompact = true
                            )
                        }

                        if (isLoading) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "جاري التفكير...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextGray
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Suggestions List
            if (suggestions.isNotEmpty() && !isLoading) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    items(suggestions) { suggestion ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                            modifier = Modifier.clickable { onSuggestionClick(suggestion) }
                        ) {
                            Text(
                                text = suggestion,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Error Banner
            if (error != null) {
                AppErrorBanner(
                    errorState = error,
                    onRetryClick = onRetryClick,
                    onDismissClick = onDismissErrorClick,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            // Input Box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppInput(
                    value = inputText,
                    onValueChange = onInputTextChange,
                    placeholder = "اكتب رسالتك هنا...",
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    singleLine = false,
                    leadingIcon = {
                        val micColor = if (isListening) Color.Red else MaterialTheme.colorScheme.primary
                        IconButton(
                            onClick = {
                                if (isListening) {
                                    speechHelper.stopListening()
                                    isListening = false
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "تحدث",
                                tint = micColor
                            )
                        }
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = onSendMessage,
                            enabled = inputText.isNotBlank()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "إرسال",
                                tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary else TextGray.copy(alpha = 0.4f)
                            )
                        }
                    }
                )
            }
        }
    }
}
