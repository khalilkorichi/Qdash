package com.qdash.presentation.export

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qdash.domain.model.*
import com.qdash.domain.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Immutable
data class ExportUiState(
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = false,
    val progressText: String = "",
    val exportResult: ExportResult? = null,
    val error: String? = null
)

class ExportViewModel(
    private val exportRepository: ExportRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    init {
        loadExportData()
    }

    private fun loadExportData() {
        viewModelScope.launch {
            accountRepository.getAllAccounts().collect { accounts ->
                _uiState.update { it.copy(accounts = accounts) }
            }
        }
        categoryRepository?.let { repo ->
            viewModelScope.launch {
                repo.getAllCategories().collect { categories ->
                    _uiState.update { it.copy(categories = categories) }
                }
            }
        }
    }

    fun generateReport(
        reportType: String,
        accounts: List<Long>,
        includeDebt: Boolean,
        includeSavings: Boolean,
        format: String = "PDF",
        dateRange: Pair<Long, Long>? = null,
        selectedCategories: List<Long> = emptyList()
    ) {
        viewModelScope.launch {
            val isCsv = format.equals("CSV", ignoreCase = true)
            _uiState.update {
                it.copy(
                    isLoading = true,
                    progressText = if (isCsv) "جاري تصدير جدول المعاملات بصيغة CSV (Excel)..." else "جاري إنشاء ملف التقرير بصيغة PDF...",
                    exportResult = null,
                    error = null
                )
            }

            val request = ExportReportRequest(
                reportType = reportType,
                dateRange = dateRange,
                selectedAccounts = accounts,
                selectedCategories = selectedCategories,
                includeDebtSection = includeDebt,
                includeSavingsSection = includeSavings,
                language = "AR"
            )
            val result = if (isCsv) {
                exportRepository.exportCsvReport(request)
            } else {
                exportRepository.exportPdfReport(request)
            }
            if (result.success) {
                _uiState.update { it.copy(isLoading = false, progressText = "", exportResult = result) }
            } else {
                _uiState.update { it.copy(isLoading = false, progressText = "", error = result.message) }
            }
        }
    }

    fun clearResult() {
        _uiState.update { it.copy(exportResult = null, error = null, isLoading = false) }
    }
}
