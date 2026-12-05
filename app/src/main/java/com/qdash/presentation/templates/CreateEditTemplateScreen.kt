package com.qdash.presentation.templates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.core.ui.components.FinTrackTopBar
import com.qdash.core.utils.AmountConversionEngine
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.*
import com.qdash.presentation.templates.components.*
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.*
import java.math.BigDecimal

private val QUICK_TEMPLATE_AMOUNTS = listOf(100, 500, 1000, 2000, 5000)

private fun formatTemplateEditableAmount(amount: Double): String {
    if (!amount.isFinite() || amount == 0.0) return ""
    val stripped = BigDecimal.valueOf(amount).stripTrailingZeros()
    return if (stripped.scale() <= 0) stripped.toBigInteger().toString() else stripped.toPlainString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEditTemplateScreen(
    viewModel: TemplatesViewModel,
    templateId: Long? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val isDark = LocalIsDarkTheme.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var iconEmoji by remember { mutableStateOf("☕") }
    var isPinned by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }

    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var subcategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var toAccountId by remember { mutableStateOf<Long?>(null) }

    var showEmojiPicker by remember { mutableStateOf(false) }
    var hasLoadedTemplate by remember(templateId) { mutableStateOf(false) }

    val nonArchivedAccounts = remember(uiState.accounts) {
        uiState.accounts.filter { !it.isArchived }
    }

    // Load template details safely if in edit mode (fixing decimal x10 corruption bug)
    LaunchedEffect(uiState.templates, uiState.categories, templateId) {
        if (!hasLoadedTemplate && templateId != null && uiState.templates.isNotEmpty()) {
            val template = uiState.templates.find { it.id == templateId }
            if (template != null) {
                name = template.name
                amountText = formatTemplateEditableAmount(template.amount)
                note = template.notes ?: ""
                iconEmoji = template.iconEmoji ?: "☕"
                isPinned = template.isPinned
                type = template.transactionType

                val matchedCat = template.categoryId?.let { id -> uiState.categories.find { it.id == id } }
                if (template.subcategoryId != null) {
                    selectedCategoryId = if (matchedCat?.parentId != null) matchedCat.parentId else template.categoryId
                    subcategoryId = template.subcategoryId
                } else if (matchedCat?.parentId != null) {
                    selectedCategoryId = matchedCat.parentId
                    subcategoryId = matchedCat.id
                } else {
                    selectedCategoryId = template.categoryId
                    subcategoryId = null
                }
                selectedAccountId = template.accountId
                toAccountId = template.targetAccountId
                hasLoadedTemplate = true
            }
        }
    }

    // Auto-select sensible defaults on create
    LaunchedEffect(uiState.categories, nonArchivedAccounts, type) {
        if (templateId != null) return@LaunchedEffect
        if (selectedCategoryId == null && uiState.categories.isNotEmpty()) {
            selectedCategoryId = uiState.categories.firstOrNull {
                it.parentId == null && when (type) {
                    TransactionType.INCOME -> it.type == CategoryType.INCOME
                    else -> it.type == CategoryType.EXPENSE
                }
            }?.id
        }
        if (selectedAccountId == null && nonArchivedAccounts.isNotEmpty()) {
            selectedAccountId = nonArchivedAccounts.find { it.isDefault }?.id ?: nonArchivedAccounts.first().id
        }
        if (toAccountId == null && nonArchivedAccounts.size > 1) {
            toAccountId = nonArchivedAccounts.lastOrNull { it.id != selectedAccountId }?.id ?: nonArchivedAccounts.first().id
        }
    }

    val typeAccentColor = when (type) {
        TransactionType.EXPENSE -> ExpenseRed
        TransactionType.INCOME -> IncomeGreen
        TransactionType.TRANSFER -> TransferBlue
    }

    val selectedAccount = remember(nonArchivedAccounts, selectedAccountId) {
        nonArchivedAccounts.find { it.id == selectedAccountId }
    }
    val selectedCurrency = selectedAccount?.currency ?: "DZD"
    val parsedFormAmount = remember(amountText) {
        AmountConversionEngine.parseFlexibleAmount(amountText) ?: 0.0
    }
    val isTransferValid = type != TransactionType.TRANSFER || (toAccountId != null && toAccountId != selectedAccountId)
    val canSave = name.isNotBlank() && parsedFormAmount > 0.0 && isTransferValid

    val previewSubtitle = remember(type, selectedAccountId, toAccountId, selectedCategoryId, subcategoryId, uiState.accounts, uiState.categories) {
        val accName = uiState.accounts.find { it.id == selectedAccountId }?.name
        val targetName = uiState.accounts.find { it.id == toAccountId }?.name
        val catName = uiState.categories.find { it.id == selectedCategoryId }?.name
        val subName = uiState.categories.find { it.id == subcategoryId }?.name
        when {
            type == TransactionType.TRANSFER && accName != null && targetName != null -> "$accName ← $targetName"
            subName != null && catName != null && subName != catName -> "$catName ($subName) • ${accName.orEmpty()}"
            catName != null && accName != null -> "$catName • $accName"
            else -> accName.orEmpty()
        }
    }

    val cardBg = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface
    val hairlineBorder = if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val scrollState = rememberScrollState()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            FinTrackTopBar(
                title = if (templateId != null) "تعديل القالب" else "إنشاء قالب جديد",
                subtitle = if (templateId != null) "حدّث بيانات الاختصار السريع" else "احفظ معاملتك المتكررة لتسجيلها بضغطة واحدة",
                showBackButton = true,
                onBackClick = onBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, hairlineBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            val parsedAmt = AmountConversionEngine.parseFlexibleAmount(amountText) ?: 0.0
                            if (name.isNotBlank() && parsedAmt > 0 && isTransferValid) {
                                val existingTemplate = templateId?.let { id -> uiState.templates.find { it.id == id } }
                                val now = System.currentTimeMillis()
                                val template = TransactionTemplate(
                                    id = templateId ?: 0L,
                                    name = name.trim(),
                                    amount = parsedAmt,
                                    transactionType = type,
                                    accountId = selectedAccountId ?: nonArchivedAccounts.firstOrNull()?.id ?: 1L,
                                    targetAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                                    categoryId = if (type == TransactionType.TRANSFER) null else selectedCategoryId,
                                    subcategoryId = if (type == TransactionType.TRANSFER) null else subcategoryId,
                                    notes = note.ifBlank { null },
                                    iconEmoji = iconEmoji,
                                    colorHex = String.format("#%06X", 0xFFFFFF and typeAccentColor.toArgb()),
                                    isPinned = isPinned,
                                    usageCount = existingTemplate?.usageCount ?: 0,
                                    lastUsedAt = existingTemplate?.lastUsedAt,
                                    createdAt = existingTemplate?.createdAt ?: now,
                                    updatedAt = now
                                )
                                if (templateId == null) {
                                    viewModel.onCreateTemplate(template, onSaved = onBack)
                                } else {
                                    viewModel.onUpdateTemplate(template, onSaved = onBack)
                                }
                            }
                        },
                        enabled = canSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (templateId != null) "حفظ التعديلات" else "حفظ القالب",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── 1. Live Charcoal Preview Card ────────────────────────────────
            TemplateLivePreviewCard(
                name = name,
                iconEmoji = iconEmoji,
                amount = parsedFormAmount,
                currency = selectedCurrency,
                type = type,
                subtitle = previewSubtitle,
                isPinned = isPinned
            )

            // ── 2. Transaction Type Segmented Selector ───────────────────────
            TransactionTypeSelector(
                selectedType = type,
                onTypeSelected = { selected ->
                    type = selected
                    selectedCategoryId = uiState.categories.firstOrNull {
                        it.parentId == null && when (selected) {
                            TransactionType.INCOME -> it.type == CategoryType.INCOME
                            else -> it.type == CategoryType.EXPENSE
                        }
                    }?.id
                    subcategoryId = null
                }
            )

            // ── 3. Name + Emoji Picker Bento Card ────────────────────────────
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(typeAccentColor.copy(alpha = 0.11f))
                            .border(1.dp, typeAccentColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                            .clickable { showEmojiPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = iconEmoji, fontSize = 24.sp)
                            Text(
                                text = "تغيير",
                                fontSize = 9.sp,
                                color = typeAccentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم القالب (مثال: قهوة الصباح)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = primary,
                            unfocusedBorderColor = hairlineBorder
                        )
                    )
                }
            }

            // ── 4. Amount + Colloquial Equivalent + Quick Chips Card ─────────
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val currencySuffix = if (selectedCurrency == "DZD") "دج" else selectedCurrency
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            amountText = input.filter { it.isDigit() || it == '.' || it == ',' }
                        },
                        label = { Text("المبلغ ($currencySuffix)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = com.qdash.core.utils.ThousandsSeparatorTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = typeAccentColor,
                            unfocusedBorderColor = hairlineBorder
                        ),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = null,
                                tint = typeAccentColor
                            )
                        }
                    )

                    if (selectedCurrency == "DZD" && parsedFormAmount > 0.0) {
                        val colloquial = remember(parsedFormAmount) {
                            FormatterUtils.formatColloquialAlgerian(parsedFormAmount)
                        }
                        if (colloquial != null) {
                            Text(
                                text = "أي ما يعادل: $colloquial",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextGray
                            )
                        }
                    }

                    // One-tap quick amount chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QUICK_TEMPLATE_AMOUNTS, key = { it }) { quickAmt ->
                            val isSelected = parsedFormAmount == quickAmt.toDouble()
                            Surface(
                                onClick = { amountText = quickAmt.toString() },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) typeAccentColor.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) typeAccentColor else hairlineBorder
                                )
                            ) {
                                Text(
                                    text = FormatterUtils.convertNumerals("$quickAmt $currencySuffix"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) typeAccentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── 5. Category & Subcategory Bento Card ─────────────────────────
            CategoryPickerSection(
                categories = uiState.categories,
                type = type,
                selectedCategoryId = selectedCategoryId,
                subcategoryId = subcategoryId,
                onCategorySelected = {
                    selectedCategoryId = it
                    subcategoryId = null
                },
                onSubcategorySelected = { subcategoryId = it }
            )

            // ── 6. Account Picker Bento Card ─────────────────────────────────
            AccountPickerSection(
                accounts = uiState.accounts,
                type = type,
                selectedAccountId = selectedAccountId,
                toAccountId = toAccountId,
                onAccountSelected = { selectedAccountId = it },
                onTargetAccountSelected = { toAccountId = it },
                typeAccentColor = typeAccentColor
            )

            // ── 7. Notes + Pin to Home Bento Card ────────────────────────────
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة افتراضية (اختياري)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Notes,
                                contentDescription = null,
                                tint = TextGray,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = typeAccentColor,
                            unfocusedBorderColor = hairlineBorder
                        )
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(primary.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "تثبيت في الصفحة الرئيسية",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "يظهر القالب كاختصار سريع في لوحة الرئيسية",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextGray
                                )
                            }
                        }
                        Switch(
                            checked = isPinned,
                            onCheckedChange = { isPinned = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = primary)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Duplicate Detection warning Dialog (migrated to AppDialog)
    val dupWarning = uiState.duplicateWarningTemplate
    if (dupWarning != null) {
        AppDialog(
            onDismissRequest = { viewModel.clearDuplicateWarning() },
            title = "تنبيه بتكرار القالب",
            text = "يوجد قالب آخر يحمل نفس الاسم أو نفس القيم المالية بالكامل. هل تريد حفظ هذا القالب على أي حال؟",
            confirmButtonText = "نعم، حفظ القالب",
            onConfirm = { viewModel.forceCreateTemplate(dupWarning, onSaved = onBack) },
            dismissButtonText = "إلغاء",
            icon = {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    tint = ColorTokens.Warning
                )
            }
        )
    }

    if (showEmojiPicker) {
        EmojiIconPicker(
            selectedEmoji = iconEmoji,
            onEmojiSelected = { iconEmoji = it },
            onDismissRequest = { showEmojiPicker = false }
        )
    }
}
