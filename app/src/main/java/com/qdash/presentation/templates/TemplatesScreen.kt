package com.qdash.presentation.templates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.core.ui.components.FinTrackTopBar
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.*
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import com.qdash.presentation.templates.components.*
import com.qdash.ui.designsystem.components.AppDialog
import com.qdash.ui.designsystem.tokens.ColorTokens
import com.qdash.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(
    viewModel: TemplatesViewModel,
    onNavigateToCreate: () -> Unit,
    onNavigateToEdit: (Long) -> Unit,
    onNavigateToPreFill: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val isDark = LocalIsDarkTheme.current
    val navController = LocalNavController.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing = uiState.isRefreshing
    val pullRefreshState = rememberPullToRefreshState()

    // Handle ViewModel navigation event channel
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TemplatesEvent.NavigateToPreFill -> {
                    if (navController != null) {
                        navController.navigate(
                            Screen.AddTransaction.createRoute(
                                type = event.transactionType,
                                draft = event.draftJson
                            )
                        )
                    } else {
                        onNavigateToPreFill(event.draftJson)
                    }
                }
                TemplatesEvent.NavigateBack -> onBack()
            }
        }
    }

    var selectedSortMode by remember { mutableStateOf("usage") } // "usage", "recent", "name"
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    val sortLabel = when (selectedSortMode) {
        "name" -> "الأبجدي"
        "recent" -> "الأحدث"
        else -> "الأكثر استخداماً"
    }

    val totalUsages = remember(uiState.templates) {
        uiState.templates.sumOf { it.usageCount }
    }

    val filteredPinnedTemplates = remember(uiState.pinnedTemplates, selectedTypeFilter) {
        if (selectedTypeFilter != null) {
            uiState.pinnedTemplates.filter { it.transactionType == selectedTypeFilter }
        } else {
            uiState.pinnedTemplates
        }
    }

    val showPinnedSection = filteredPinnedTemplates.isNotEmpty() && !uiState.isSearching

    val displayedTemplates = remember(
        uiState.templates,
        uiState.searchResults,
        uiState.isSearching,
        selectedSortMode,
        selectedTypeFilter,
        showPinnedSection
    ) {
        val baseList = if (uiState.isSearching) uiState.searchResults else uiState.templates
        val filtered = baseList.filter { tpl ->
            (selectedTypeFilter == null || tpl.transactionType == selectedTypeFilter) &&
                (!showPinnedSection || !tpl.isPinned)
        }
        when (selectedSortMode) {
            "name" -> filtered.sortedBy { it.name }
            "recent" -> filtered.sortedByDescending { it.updatedAt }
            else -> filtered.sortedByDescending { it.usageCount }
        }
    }

    val typeCounts = remember(uiState.templates) {
        mapOf(
            null to uiState.templates.size,
            TransactionType.EXPENSE to uiState.templates.count { it.transactionType == TransactionType.EXPENSE },
            TransactionType.INCOME to uiState.templates.count { it.transactionType == TransactionType.INCOME },
            TransactionType.TRANSFER to uiState.templates.count { it.transactionType == TransactionType.TRANSFER }
        )
    }

    val accountsById = remember(uiState.accounts) { uiState.accounts.associateBy { it.id } }

    Scaffold(
        topBar = {
            FinTrackTopBar(
                title = "قوالب المعاملات",
                subtitle = "اختصارات ذكية لتسجيل معاملاتك المتكررة",
                showBackButton = true,
                onBackClick = onBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateToCreate,
                containerColor = primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("قالب جديد", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            state = pullRefreshState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ── 1. Signature Charcoal Hero Card ──────────────────────────────
                item(key = "templates_hero") {
                    TemplatesHeroSummaryCard(
                        totalCount = uiState.templates.size,
                        pinnedCount = uiState.pinnedTemplates.size,
                        totalUsages = totalUsages,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // ── 2. Search Bar + Sort Pill ────────────────────────────────────
                item(key = "search_and_sort") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.onSearchQueryChange(it) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("ابحث في القوالب…", color = TextGray, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "بحث",
                                    tint = TextGray,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            trailingIcon = {
                                AnimatedVisibility(
                                    visible = uiState.searchQuery.isNotEmpty(),
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "مسح البحث",
                                            tint = TextGray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
                                focusedBorderColor = primary,
                                unfocusedBorderColor = if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant
                            )
                        )

                        Box {
                            Surface(
                                onClick = { showSortMenu = true },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.height(56.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sort,
                                        contentDescription = "ترتيب القوالب",
                                        tint = primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = sortLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                listOf(
                                    "usage" to "الأكثر استخداماً",
                                    "recent" to "الأحدث تعديلاً",
                                    "name" to "الترتيب الأبجدي"
                                ).forEach { (mode, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontWeight = if (selectedSortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                                color = if (selectedSortMode == mode) primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            if (selectedSortMode == mode) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                                            }
                                        },
                                        onClick = {
                                            selectedSortMode = mode
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // ── 3. Type Filter Pills with Live Counters ──────────────────────
                item(key = "type_filters") {
                    val typeFilters = listOf(
                        null to "الكل",
                        TransactionType.EXPENSE to "مصاريف",
                        TransactionType.INCOME to "مداخيل",
                        TransactionType.TRANSFER to "تحويلات"
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(typeFilters, key = { it.second }) { (type, label) ->
                            val isSelected = selectedTypeFilter == type
                            val count = typeCounts[type] ?: 0
                            val chipAccent = when (type) {
                                TransactionType.EXPENSE -> ExpenseRed
                                TransactionType.INCOME -> IncomeGreen
                                TransactionType.TRANSFER -> TransferBlue
                                null -> primary
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedTypeFilter = type },
                                label = {
                                    Text(
                                        text = "$label (${FormatterUtils.convertNumerals(count.toString())})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipAccent,
                                    selectedLabelColor = if (type == null) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color.White,
                                    containerColor = if (isDark) ColorTokens.SurfaceDark else MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = if (isDark) ColorTokens.BorderDark else MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = chipAccent
                                )
                            )
                        }
                    }
                }

                // ── 4. Frequently Used Horizontal Strip ──────────────────────────
                if (uiState.frequentTemplates.isNotEmpty() && !uiState.isSearching && selectedTypeFilter == null) {
                    item(key = "frequent_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TemplatesSectionHeader(
                                title = "الأكثر استخداماً",
                                count = uiState.frequentTemplates.size,
                                icon = Icons.Default.LocalFireDepartment
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(uiState.frequentTemplates, key = { "freq_${it.id}" }) { template ->
                                    val accCurrency = accountsById[template.accountId]?.currency ?: "DZD"
                                    FrequentTemplateChip(
                                        template = template,
                                        currency = accCurrency,
                                        onClick = { viewModel.onUseTemplate(template.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                // ── 5. Pinned Templates Group ────────────────────────────────────
                if (showPinnedSection) {
                    item(key = "pinned_header") {
                        TemplatesSectionHeader(
                            title = "مثبّتة في الصفحة الرئيسية",
                            count = filteredPinnedTemplates.size,
                            icon = Icons.Default.PushPin
                        )
                    }
                    items(filteredPinnedTemplates, key = { "pinned_${it.id}" }) { template ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            TemplateItemCard(
                                template = template,
                                categories = uiState.categories,
                                accounts = uiState.accounts,
                                onClick = { viewModel.onUseTemplate(template.id) },
                                onEdit = { onNavigateToEdit(template.id) },
                                onDelete = { viewModel.showDeleteConfirmation(template) },
                                onTogglePin = { viewModel.onTogglePin(template.id, !template.isPinned) }
                            )
                        }
                    }
                }

                // ── 6. All / Remaining Templates Section ─────────────────────────
                if (displayedTemplates.isNotEmpty()) {
                    item(key = "all_header") {
                        TemplatesSectionHeader(
                            title = when {
                                uiState.isSearching -> "نتائج البحث"
                                showPinnedSection -> "بقية القوالب"
                                else -> "جميع القوالب"
                            },
                            count = displayedTemplates.size,
                            icon = Icons.Default.ReceiptLong
                        )
                    }
                    items(displayedTemplates, key = { it.id }) { template ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            TemplateItemCard(
                                template = template,
                                categories = uiState.categories,
                                accounts = uiState.accounts,
                                onClick = { viewModel.onUseTemplate(template.id) },
                                onEdit = { onNavigateToEdit(template.id) },
                                onDelete = { viewModel.showDeleteConfirmation(template) },
                                onTogglePin = { viewModel.onTogglePin(template.id, !template.isPinned) }
                            )
                        }
                    }
                } else if (!showPinnedSection) {
                    item(key = "empty_state") {
                        val isFiltered = uiState.isSearching || selectedTypeFilter != null
                        TemplatesEmptyState(
                            isFilteredOrSearching = isFiltered,
                            onResetFilters = {
                                viewModel.onSearchQueryChange("")
                                selectedTypeFilter = null
                            },
                            onCreateCustomClick = onNavigateToCreate,
                            onQuickAddStarter = { starter ->
                                val defaultAcc = uiState.accounts.firstOrNull { !it.isArchived && it.isDefault }
                                    ?: uiState.accounts.firstOrNull { !it.isArchived }
                                val matchedCat = uiState.categories.firstOrNull {
                                    it.parentId == null && it.type == CategoryType.EXPENSE &&
                                        it.name.contains(starter.categoryHint, ignoreCase = true)
                                } ?: uiState.categories.firstOrNull { it.parentId == null && it.type == CategoryType.EXPENSE }
                                val now = System.currentTimeMillis()
                                viewModel.forceCreateTemplate(
                                    TransactionTemplate(
                                        name = starter.name,
                                        amount = starter.amount,
                                        transactionType = starter.type,
                                        accountId = defaultAcc?.id ?: 1L,
                                        categoryId = matchedCat?.id,
                                        iconEmoji = starter.emoji,
                                        colorHex = String.format("#%06X", 0xFFFFFF and com.qdash.ui.designsystem.tokens.ColorTokens.Danger.toArgb()),
                                        isPinned = uiState.pinnedTemplates.size < 4,
                                        createdAt = now,
                                        updatedAt = now
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    val deleteConfirm = uiState.showDeleteConfirmation
    if (deleteConfirm != null) {
        AppDialog(
            onDismissRequest = { viewModel.showDeleteConfirmation(null) },
            title = "حذف قالب المعاملة",
            text = "هل أنت متأكد من رغبتك في حذف قالب \"${deleteConfirm.name}\"؟ لا يمكن التراجع عن هذا الإجراء.",
            confirmButtonText = "حذف نهائي",
            onConfirm = { viewModel.onDeleteTemplate(deleteConfirm.id) },
            dismissButtonText = "إلغاء",
            isDestructive = true,
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = ColorTokens.Danger
                )
            }
        )
    }
}
