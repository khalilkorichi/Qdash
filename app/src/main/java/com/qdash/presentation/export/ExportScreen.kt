package com.qdash.presentation.export

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.qdash.core.ui.components.FinTrackTopBar
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    viewModel: ExportViewModel,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    
    // User choices
    var selectedReportType by remember { mutableStateOf("MONTHLY") }
    var selectedFormat by remember { mutableStateOf("PDF") }
    var customStartDate by remember { mutableStateOf<Long?>(null) }
    var customEndDate by remember { mutableStateOf<Long?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    val selectedAccounts = remember { mutableStateListOf<Long>() }
    val selectedCategories = remember { mutableStateListOf<Long>() }
    var includeDebtSection by remember { mutableStateOf(true) }
    var includeSavingsSection by remember { mutableStateOf(true) }

    if (showStartDatePicker) {
        com.qdash.ui.designsystem.components.AppDatePickerDialog(
            initialSelectedDateMillis = customStartDate ?: System.currentTimeMillis(),
            onDateSelected = {
                customStartDate = it
                showStartDatePicker = false
            },
            onDismissRequest = { showStartDatePicker = false }
        )
    }

    if (showEndDatePicker) {
        com.qdash.ui.designsystem.components.AppDatePickerDialog(
            initialSelectedDateMillis = customEndDate ?: System.currentTimeMillis(),
            onDateSelected = {
                customEndDate = it
                showEndDatePicker = false
            },
            onDismissRequest = { showEndDatePicker = false }
        )
    }

    LaunchedEffect(uiState.accounts) {
        if (uiState.accounts.isNotEmpty() && selectedAccounts.isEmpty()) {
            selectedAccounts.addAll(uiState.accounts.map { it.id })
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("export_screen"),
        topBar = {
            FinTrackTopBar(
                title = "تصدير التقارير المالية",
                showBackButton = true,
                onBackClick = onBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (uiState.exportResult != null) {
                ExportSuccessView(
                    result = uiState.exportResult!!,
                    onClearResult = { viewModel.clearResult() }
                )
            } else if (uiState.isLoading) {
                ExportLoadingView(
                    progressText = uiState.progressText
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp)
                ) {
                    item {
                        ReportTypeSelectorSection(
                            selectedReportType = selectedReportType,
                            onReportTypeSelected = { selectedReportType = it }
                        )
                    }

                    // ── Format Selector (PDF vs CSV/Excel) + Custom Date Range ──
                    item {
                        com.qdash.ui.designsystem.components.AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            variant = com.qdash.ui.designsystem.components.CardVariant.SOLID,
                            shape = com.qdash.ui.designsystem.tokens.ShapeTokens.Xl,
                            backgroundColor = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "صيغة الملف والنطاق الزمني",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedFormat == "PDF",
                                        onClick = { selectedFormat = "PDF" },
                                        label = { Text("PDF (تقرير للطباعة)") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = selectedFormat == "CSV",
                                        onClick = { selectedFormat = "CSV" },
                                        label = { Text("CSV (جداول Excel)") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showStartDatePicker = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = customStartDate?.let { "من: ${com.qdash.core.utils.FormatterUtils.formatDate(it)}" } ?: "تاريخ البداية (اختياري)",
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showEndDatePicker = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = customEndDate?.let { "إلى: ${com.qdash.core.utils.FormatterUtils.formatDate(it)}" } ?: "تاريخ النهاية (اختياري)",
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (customStartDate != null || customEndDate != null) {
                                    TextButton(
                                        onClick = {
                                            customStartDate = null
                                            customEndDate = null
                                        }
                                    ) {
                                        Text("إعادة تعيين النطاق الزمني للافتراضي")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        AccountSelectorSection(
                            accounts = uiState.accounts,
                            selectedAccounts = selectedAccounts,
                            onToggleAccount = { id ->
                                if (selectedAccounts.contains(id)) {
                                    selectedAccounts.remove(id)
                                } else {
                                    selectedAccounts.add(id)
                                }
                            }
                        )
                    }

                    if (uiState.categories.isNotEmpty()) {
                        item {
                            com.qdash.ui.designsystem.components.AppCard(
                                modifier = Modifier.fillMaxWidth(),
                                variant = com.qdash.ui.designsystem.components.CardVariant.SOLID,
                                shape = com.qdash.ui.designsystem.tokens.ShapeTokens.Xl,
                                backgroundColor = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (selectedCategories.isEmpty()) "الفئات المشمولة (الكل)" else "الفئات المحددة (${selectedCategories.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (selectedCategories.isNotEmpty()) {
                                            TextButton(onClick = { selectedCategories.clear() }) {
                                                Text("تضمين الكل")
                                            }
                                        }
                                    }
                                    androidx.compose.foundation.lazy.LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(uiState.categories.size, key = { uiState.categories[it].id }) { idx ->
                                            val cat = uiState.categories[idx]
                                            val isSelected = selectedCategories.contains(cat.id)
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    if (isSelected) selectedCategories.remove(cat.id)
                                                    else selectedCategories.add(cat.id)
                                                },
                                                label = { Text(cat.name) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        ExportOptionsSection(
                            includeSavingsSection = includeSavingsSection,
                            onIncludeSavingsChanged = { includeSavingsSection = it },
                            includeDebtSection = includeDebtSection,
                            onIncludeDebtChanged = { includeDebtSection = it },
                            isExportEnabled = selectedAccounts.isNotEmpty(),
                            onExportClick = {
                                val resolvedDateRange = if (customStartDate != null && customEndDate != null) {
                                    minOf(customStartDate!!, customEndDate!!) to maxOf(customStartDate!!, customEndDate!!)
                                } else null
                                viewModel.generateReport(
                                    reportType = selectedReportType,
                                    accounts = selectedAccounts.toList(),
                                    includeDebt = includeDebtSection,
                                    includeSavings = includeSavingsSection,
                                    format = selectedFormat,
                                    dateRange = resolvedDateRange,
                                    selectedCategories = selectedCategories.toList()
                                )
                            },
                            error = uiState.error
                        )
                    }
                }
            }
        }
    }
}
