package com.qdash.presentation.transactions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.qdash.core.ui.components.FinTrackTopBar
import com.qdash.domain.model.TransactionType
import com.qdash.ui.theme.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    viewModel: TransactionsViewModel,
    addTxViewModel: AddTransactionViewModel = run {
        val ctx = LocalContext.current
        val rememberedFactory = remember(ctx) {
            com.qdash.presentation.ViewModelFactory(
                (ctx.applicationContext as com.qdash.FinTrackApp).container,
                ctx
            )
        }
        androidx.lifecycle.viewmodel.compose.viewModel(factory = rememberedFactory)
    },
    initialType: String = "EXPENSE",
    transactionId: Long? = null,
    initialDate: Long? = null,
    draftJson: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val showAmountWords = uiState.isAmountWordsEnabled

    var rawAmountValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue("0", selection = TextRange(1)))
    }
    val rawAmount = rawAmountValue.text
    var showAddCategoryDialog by rememberSaveable { mutableStateOf(false) }
    var isAddingSubcategory by rememberSaveable { mutableStateOf(false) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var subcategoryId by rememberSaveable { mutableStateOf<Long?>(null) }

    var note by rememberSaveable { mutableStateOf("") }
    var isRecurring by rememberSaveable { mutableStateOf(false) }
    var recurringPeriod by rememberSaveable { mutableStateOf("MONTHLY") }
    var selectedTags by rememberSaveable(saver = Saver<MutableState<List<String>>, String>(
        save = { it.value.joinToString(",") },
        restore = { mutableStateOf(it.split(",").filter { tag -> tag.isNotBlank() }) }
    )) { mutableStateOf<List<String>>(emptyList()) }
    var isKeypadExpanded by rememberSaveable { mutableStateOf(true) }
    var transactionDate by rememberSaveable { mutableStateOf(initialDate ?: System.currentTimeMillis()) }
    var occurredAt by rememberSaveable { mutableStateOf<Long?>(System.currentTimeMillis()) }

    var type by rememberSaveable(saver = Saver<MutableState<TransactionType>, String>(
        save = { it.value.name },
        restore = { mutableStateOf(TransactionType.valueOf(it)) }
    )) {
        mutableStateOf(
            when (initialType) {
                "INCOME"   -> TransactionType.INCOME
                "TRANSFER" -> TransactionType.TRANSFER
                else       -> TransactionType.EXPENSE
            }
        )
    }

    var selectedAccountId   by rememberSaveable { mutableStateOf<Long?>(null) }
    var toAccountId         by rememberSaveable { mutableStateOf<Long?>(null) }

    var isSalaryAutomation by rememberSaveable { mutableStateOf(false) }
    var showSavingsConfirmDialog by remember { mutableStateOf(false) }
    var showSplitSheet by remember { mutableStateOf(false) }
    var isScanningReceipt by remember { mutableStateOf(false) }

    val receiptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isScanningReceipt = true
            try {
                val base64 = withContext(Dispatchers.IO) {
                    val maxDim = 1024
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                    var sampleSize = 1
                    while (bounds.outWidth / (sampleSize * 2) >= maxDim || bounds.outHeight / (sampleSize * 2) >= maxDim) {
                        sampleSize *= 2
                    }
                    val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@withContext null
                    val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
                        val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
                        android.graphics.Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * ratio).toInt().coerceAtLeast(1),
                            (bitmap.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else bitmap
                    try {
                        val out = java.io.ByteArrayOutputStream()
                        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
                        android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                    } finally {
                        if (scaled !== bitmap) scaled.recycle()
                        bitmap.recycle()
                    }
                }
                if (base64.isNullOrBlank()) {
                    android.widget.Toast.makeText(context, "تعذّر قراءة صورة الفاتورة", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    val container = (context.applicationContext as com.qdash.FinTrackApp).container
                    val typedCategories = uiState.categories.filter { it.type.name == type.name }
                    val catNames = typedCategories.map { it.name }
                    val scanOutcome = container.aiRepository.scanReceiptDetailed(
                        imageBase64 = base64,
                        mimeType = "image/jpeg",
                        availableCategoryNames = catNames
                    )
                    scanOutcome.onSuccess { result ->
                        result.amount?.let { amt ->
                            val formatted = formatEditableAmount(amt)
                            rawAmountValue = TextFieldValue(formatted, selection = TextRange(formatted.length))
                        }
                        result.merchantOrNote?.let { merchant ->
                            note = merchant
                        }
                        result.suggestedCategoryName?.let { suggested ->
                            val matched = typedCategories.firstOrNull {
                                it.name.equals(suggested, ignoreCase = true) ||
                                    it.name.contains(suggested, ignoreCase = true) ||
                                    suggested.contains(it.name, ignoreCase = true)
                            }
                            if (matched != null) {
                                if (matched.parentId != null) {
                                    selectedCategoryId = matched.parentId
                                    subcategoryId = matched.id
                                } else {
                                    selectedCategoryId = matched.id
                                    subcategoryId = null
                                }
                            }
                        }
                        android.widget.Toast.makeText(
                            context,
                            result.rawSummary ?: "تمت قراءة الفاتورة وتعبئة الحقول بنجاح",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        val msg = when (err) {
                            is com.qdash.domain.model.AiFailureException.NetworkFailure ->
                                "تعذّر مسح الفاتورة: تحقق من اتصال الإنترنت."
                            is com.qdash.domain.model.AiFailureException.AuthFailure,
                            is com.qdash.domain.model.AiFailureException.ConfigurationFailure ->
                                "تعذّر مسح الفاتورة: ${err.message}"
                            else ->
                                err.message?.takeIf { it.isNotBlank() } ?: "لم يتم استخراج بيانات من الفاتورة."
                        }
                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "خطأ في مسح الفاتورة: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
            } finally {
                isScanningReceipt = false
            }
        }
    }

    var hasLoadedInitialData by rememberSaveable { mutableStateOf(false) }
    var hasLoadedDraft by rememberSaveable { mutableStateOf(false) }

    val parsedAmount = remember(rawAmount) {
        com.qdash.core.utils.CalculatorParser.evaluate(rawAmount)
    }

    val expectedBalances = remember(
        uiState.accounts, selectedAccountId, toAccountId, type, parsedAmount,
        addTxViewModel.isEditMode, addTxViewModel.originalAmount, addTxViewModel.originalType,
        addTxViewModel.originalAccountId, addTxViewModel.originalToAccountId
    ) {
        addTxViewModel.calculatePreviewBalances(
            accounts = uiState.accounts,
            selectedAccountId = selectedAccountId,
            toAccountId = toAccountId,
            type = type,
            parsedAmount = parsedAmount
        )
    }

    val activeBudget = remember(selectedCategoryId, uiState.budgetGoals, type) {
        if (type == TransactionType.EXPENSE) {
            uiState.budgetGoals.find { it.linkedCategoryId == selectedCategoryId }
        } else {
            null
        }
    }

    val effectiveCategoryId = subcategoryId ?: selectedCategoryId
    val nonArchivedAccounts = remember(uiState.accounts) {
        uiState.accounts.filter { !it.isArchived }
    }
    val effectiveAccountId = selectedAccountId
        ?: nonArchivedAccounts.find { it.isDefault }?.id
        ?: nonArchivedAccounts.firstOrNull()?.id
    val canSaveTransaction = parsedAmount > 0.0 &&
        (type == TransactionType.TRANSFER || effectiveCategoryId != null) &&
        effectiveAccountId != null &&
        (type != TransactionType.TRANSFER || (toAccountId != null && effectiveAccountId != toAccountId)) &&
        !uiState.isSaving

    AddTransactionEffects(
        uiState = uiState,
        transactionId = transactionId,
        draftJson = draftJson,
        type = type,
        selectedCategoryId = selectedCategoryId,
        selectedAccountId = selectedAccountId,
        toAccountId = toAccountId,
        onBack = onBack,
        viewModel = viewModel,
        context = context,
        onRawAmountChange = { rawAmountValue = it },
        onNoteChange = { note = it },
        onRecurringChange = { isRecurring = it },
        onRecurringPeriodChange = { recurringPeriod = it },
        onTagsChange = { selectedTags = it },
        onTypeChange = { type = it },
        onSelectedCategoryIdChange = { selectedCategoryId = it },
        onSubcategoryIdChange = { subcategoryId = it },
        onSelectedAccountIdChange = { selectedAccountId = it },
        onToAccountIdChange = { toAccountId = it },
        onTransactionDateChange = { transactionDate = it },
        onOccurredAtChange = { occurredAt = it },
        onSalaryAutomationChange = { isSalaryAutomation = it },
        onKeypadExpandedChange = { isKeypadExpanded = it },
        hasLoadedInitialData = hasLoadedInitialData,
        onLoadedInitialDataChange = { hasLoadedInitialData = it },
        hasLoadedDraft = hasLoadedDraft,
        onLoadedDraftChange = { hasLoadedDraft = it },
        onInitEditMode = { amt, tp, accId, toAccId ->
            addTxViewModel.initEditMode(amt, tp, accId, toAccId)
        }
    )

    var showSaveTemplateDialog by remember { mutableStateOf(false) }

    val operatorsList = ADD_TX_FORMULA_OPERATORS

    val displayAmount: String = remember(rawAmount) {
        getFormattedDisplayAmount(rawAmount, operatorsList)
    }

    val hasOperators = remember(rawAmount) {
        operatorsList.any { rawAmount.contains(it) }
    }
    val livePreviewAmount: String = remember(rawAmount) {
        getLivePreviewAmount(rawAmount, hasOperators)
    }

    val typeAccentColor = when (type) {
        TransactionType.EXPENSE  -> ExpenseRed
        TransactionType.INCOME   -> IncomeGreen
        TransactionType.TRANSFER -> TransferBlue
    }

    val scrollState = rememberScrollState()
    val latestKeypadExpanded by rememberUpdatedState(isKeypadExpanded)

    LaunchedEffect(scrollState) {
        var wasScrolledPastThreshold = false
        snapshotFlow { scrollState.isScrollInProgress && scrollState.value > 36 }
            .collect { scrolledPast ->
                if (scrolledPast && !wasScrolledPastThreshold && latestKeypadExpanded) {
                    isKeypadExpanded = false
                }
                wasScrolledPastThreshold = scrolledPast
            }
    }

    val onSaveClick = {
        performSaveTransaction(
            rawAmount = rawAmount,
            activeBudget = activeBudget,
            type = type,
            effectiveCategoryId = effectiveCategoryId,
            effectiveAccountId = effectiveAccountId,
            toAccountId = toAccountId,
            isSalaryAutomation = isSalaryAutomation,
            isRecurring = isRecurring,
            recurringPeriod = recurringPeriod,
            selectedTags = selectedTags,
            transactionDate = transactionDate,
            occurredAt = occurredAt,
            transactionId = transactionId,
            note = note,
            viewModel = viewModel,
            uiState = uiState,
            haptic = haptic,
            scope = scope,
            context = context,
            onSavingsConfirmRequired = { showSavingsConfirmDialog = true }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .testTag("add_transaction_screen")
    ) {
        FinTrackTopBar(
            title = if (transactionId != null) "تعديل العملية المالية" else "إضافة عملية مالية",
            showBackButton = true,
            onBackClick = onBack,
            actions = {
                if (transactionId == null && type != TransactionType.TRANSFER) {
                    if (isScanningReceipt) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        IconButton(onClick = { receiptPickerLauncher.launch("image/*") }) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = "مسح فاتورة بالذكاء الاصطناعي",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                if (transactionId == null && type == TransactionType.EXPENSE) {
                    IconButton(onClick = { showSplitSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.CallSplit,
                            contentDescription = "تقسيم العملية على فئات",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )

        // Form content
        AddTransactionFormContent(
            type = type,
            onTypeChange = { newType ->
                type = newType
                if (newType == TransactionType.TRANSFER) {
                    viewModel.clearSuggestion()
                    if (toAccountId == null || toAccountId == effectiveAccountId) {
                        toAccountId = nonArchivedAccounts.firstOrNull { it.id != effectiveAccountId }?.id
                    }
                } else {
                    val currentCat = uiState.categories.find { it.id == (subcategoryId ?: selectedCategoryId) }
                    if (currentCat != null && currentCat.type.name != newType.name) {
                        val firstForType = uiState.categories.firstOrNull { it.parentId == null && it.type.name == newType.name }
                        selectedCategoryId = firstForType?.id
                        subcategoryId = null
                    }
                    if (note.isNotBlank()) {
                        viewModel.onNoteChanged(note, parsedAmount, effectiveAccountId, forceAi = false, transactionType = newType)
                    } else {
                        viewModel.clearSuggestion()
                    }
                }
            },
            rawAmountValue = rawAmountValue,
            onAmountValueChange = { rawAmountValue = it },
            displayAmount = displayAmount,
            livePreviewAmount = livePreviewAmount,
            showAmountWords = showAmountWords,
            note = note,
            onNoteChange = { newNote ->
                note = newNote
                if (type != TransactionType.TRANSFER) {
                    viewModel.onNoteChanged(newNote, parsedAmount, effectiveAccountId, forceAi = false, transactionType = type)
                } else {
                    viewModel.clearSuggestion()
                }
            },
            selectedTags = selectedTags,
            onTagsChange = { selectedTags = it },
            activeBudget = activeBudget,
            uiState = uiState,
            selectedCategoryId = selectedCategoryId,
            onSelectedCategoryIdChange = { selectedCategoryId = it },
            subcategoryId = subcategoryId,
            onSubcategoryIdChange = { subcategoryId = it },
            selectedAccountId = selectedAccountId,
            onSelectedAccountIdChange = { selectedAccountId = it },
            toAccountId = toAccountId,
            onToAccountIdChange = { toAccountId = it },
            transactionDate = transactionDate,
            onTransactionDateChange = { transactionDate = it },
            occurredAt = occurredAt,
            onOccurredAtChange = { occurredAt = it },
            isRecurring = isRecurring,
            onRecurringChange = { isRecurring = it },
            recurringPeriod = recurringPeriod,
            onRecurringPeriodChange = { recurringPeriod = it },
            isSalaryAutomation = isSalaryAutomation,
            onSalaryAutomationChange = { isSalaryAutomation = it },
            onAddMainCategory = {
                isAddingSubcategory = false
                showAddCategoryDialog = true
            },
            onAddSubCategory = {
                isAddingSubcategory = true
                showAddCategoryDialog = true
            },
            onSmartSortToggle = { viewModel.toggleSmartCategorySort() },
            onAiSuggest = {
                if (note.isBlank() && parsedAmount <= 0.0) {
                    android.widget.Toast.makeText(
                        context,
                        "أدخل ملاحظة أو مبلغاً أولاً ليقترح المساعد الذكي الفئة الأنسب",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    viewModel.onNoteChanged(
                        note = note,
                        amount = parsedAmount,
                        accountId = effectiveAccountId,
                        forceAi = true,
                        transactionType = type
                    )
                }
            },
            onAcceptSuggestion = { catId ->
                val cat = uiState.categories.find { it.id == catId }
                if (cat?.parentId != null) {
                    selectedCategoryId = cat.parentId
                    subcategoryId = cat.id
                } else {
                    selectedCategoryId = catId
                    subcategoryId = null
                }
                viewModel.learnMapping(note, catId)
                viewModel.clearSuggestion()
            },
            onAcceptAndCreateSuggestion = {
                val newSuggestion = uiState.currentSuggestion
                if (newSuggestion != null && newSuggestion.newCategoryName != null) {
                    viewModel.createCategoryAndSelect(
                        name = newSuggestion.newCategoryName,
                        typeStr = newSuggestion.newCategoryType ?: type.name,
                        color = newSuggestion.newCategoryColor ?: "#7f7f7f",
                        icon = newSuggestion.newCategoryIcon ?: "category",
                        onCreated = { id ->
                            selectedCategoryId = id
                            subcategoryId = null
                            viewModel.learnMapping(note, id)
                            viewModel.clearSuggestion()
                        }
                    )
                }
            },
            onDismissSuggestion = { viewModel.clearSuggestion() },
            expectedBalances = expectedBalances,
            parsedAmount = parsedAmount,
            typeAccentColor = typeAccentColor,
            primaryColor = primaryColor,
            onNoteFocused = { isKeypadExpanded = false },
            onAmountTap = { isKeypadExpanded = true },
            onCategoryPickerOpened = { isKeypadExpanded = false },
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
        )

        // Bottom bar keypad & save actions
        AddTransactionBottomBar(
            isKeypadExpanded = isKeypadExpanded,
            onKeypadExpandedChange = { isKeypadExpanded = it },
            displayAmount = displayAmount,
            rawAmountValue = rawAmountValue,
            onAmountValueChange = { rawAmountValue = it },
            type = type,
            transactionId = transactionId,
            hasPositiveAmount = parsedAmount > 0.0,
            canSaveTransaction = canSaveTransaction,
            typeAccentColor = typeAccentColor,
            onSaveClick = onSaveClick,
            onShowSaveTemplateDialog = { showSaveTemplateDialog = true }
        )

        if (showSplitSheet) {
            val expenseCats = remember(uiState.categories) {
                uiState.categories.filter { it.type == com.qdash.domain.model.CategoryType.EXPENSE && it.parentId == null }
            }
            com.qdash.presentation.transactions.components.SplitTransactionBottomSheet(
                totalAmount = parsedAmount,
                expenseCategories = expenseCats,
                onDismiss = { showSplitSheet = false },
                onConfirmSplit = { entries ->
                    val accId = effectiveAccountId ?: nonArchivedAccounts.firstOrNull()?.id
                    if (accId == null) {
                        android.widget.Toast.makeText(context, "يرجى اختيار حساب أولاً", android.widget.Toast.LENGTH_SHORT).show()
                        return@SplitTransactionBottomSheet
                    }
                    val baseNote = note.ifBlank { "عملية مقسّمة" }
                    val tagsWithSplit = (selectedTags + "تقسيم").distinct().joinToString(",")
                    entries.forEach { entry ->
                        viewModel.addTransaction(
                            amount = entry.amount,
                            type = TransactionType.EXPENSE,
                            categoryId = entry.categoryId,
                            accountId = accId,
                            toAccountId = null,
                            note = "$baseNote ${entry.noteSuffix}",
                            date = transactionDate,
                            isRecurring = false,
                            recurringPeriod = null,
                            tags = tagsWithSplit,
                            kind = com.qdash.domain.model.TransactionKind.EXPENSE,
                            occurredAt = occurredAt
                        )
                    }
                    showSplitSheet = false
                    android.widget.Toast.makeText(
                        context,
                        "تم حفظ ${entries.size} عمليات مقسّمة بنجاح",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    onBack()
                }
            )
        }

        // Dialogs Container
        AddTransactionDialogsContainer(
            showAddCategoryDialog = showAddCategoryDialog,
            onDismissAddCategory = { showAddCategoryDialog = false },
            showSavingsConfirmDialog = showSavingsConfirmDialog,
            onDismissSavingsConfirm = { showSavingsConfirmDialog = false },
            showSaveTemplateDialog = showSaveTemplateDialog,
            onDismissSaveTemplate = { showSaveTemplateDialog = false },
            type = type,
            typeAccentColor = typeAccentColor,
            isAddingSubcategory = isAddingSubcategory,
            selectedCategoryId = selectedCategoryId,
            selectedAccountId = selectedAccountId,
            toAccountId = toAccountId,
            subcategoryId = subcategoryId,
            rawAmount = rawAmount,
            note = note,
            transactionDate = transactionDate,
            isRecurring = isRecurring,
            recurringPeriod = recurringPeriod,
            selectedTags = selectedTags,
            transactionId = transactionId,
            uiState = uiState,
            viewModel = viewModel,
            onConfirmSavingsAction = { kind ->
                performConfirmedSavingsTransaction(
                    rawAmount = rawAmount,
                    transactionId = transactionId,
                    type = type,
                    effectiveCategoryId = effectiveCategoryId,
                    effectiveAccountId = effectiveAccountId,
                    note = note,
                    transactionDate = transactionDate,
                    isRecurring = isRecurring,
                    recurringPeriod = recurringPeriod,
                    selectedTags = selectedTags,
                    kind = kind,
                    occurredAt = occurredAt,
                    viewModel = viewModel
                )
            }
        )
    }
}
