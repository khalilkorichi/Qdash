package com.qdash.presentation.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.qdash.presentation.search.components.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
private fun IsolatedSearchTopBar(
    queryFlow: StateFlow<String>,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
    onSearch: (String) -> Unit
) {
    val query by queryFlow.collectAsStateWithLifecycle()
    SearchTopBar(
        query = query,
        onQueryChange = onQueryChange,
        onClear = onClear,
        onBack = onBack,
        focusRequester = focusRequester,
        onSearch = { onSearch(query) }
    )
}

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onTransactionClick: (Long) -> Unit,
    onAccountClick: (Long) -> Unit = {},
    onCategoryClick: (Long) -> Unit = {},
    onDebtClick: () -> Unit = {},
    onSubscriptionClick: () -> Unit = {},
    onSavingGoalClick: () -> Unit = {},
    onTemplateClick: () -> Unit = {},
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isQueryBlankFlow = remember(viewModel) {
        viewModel.query.map { it.isBlank() }.distinctUntilChanged()
    }
    val isQueryBlank by isQueryBlankFlow.collectAsStateWithLifecycle(initialValue = viewModel.query.value.isBlank())
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            IsolatedSearchTopBar(
                queryFlow = viewModel.query,
                onQueryChange = viewModel::onQueryChange,
                onClear = viewModel::clearQuery,
                onBack = onBack,
                focusRequester = focusRequester,
                onSearch = { currentQuery ->
                    if (currentQuery.isNotBlank()) {
                        viewModel.saveRecentSearch(currentQuery)
                        keyboardController?.hide()
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AdvancedFiltersRow(
                selectedFilters = uiState.selectedFilters,
                onToggle = viewModel::toggleFilter
            )

            when {
                uiState.isSearching -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        userScrollEnabled = false
                    ) {
                        item(key = "search_loading_header") {
                            SearchSectionHeader(title = "البحث عن نتائج...", count = 0)
                        }
                        items(5, key = { "search_skeleton_$it" }) {
                            SearchResultItemSkeleton()
                        }
                    }
                }

                isQueryBlank -> {
                    EmptyQueryState(
                        recentSearches = uiState.recentSearches,
                        suggestedCategories = uiState.suggestedCategories,
                        onSearchClick = viewModel::onQueryChange,
                        onRemove = viewModel::removeRecentSearch,
                        onClearAll = viewModel::clearRecentSearches
                    )
                }

                !uiState.hasAnyResult -> {
                    SearchEmptyState(query = uiState.query)
                }

                else -> {
                    val saveCurrent: () -> Unit = { viewModel.saveRecentSearch(viewModel.query.value) }
                    SearchResultsList(
                        uiState = uiState,
                        onTransactionClick = { t ->
                            saveCurrent()
                            onTransactionClick(t.id)
                        },
                        onAccountClick = { acc ->
                            saveCurrent()
                            onAccountClick(acc.id)
                        },
                        onCategoryClick = { cat ->
                            saveCurrent()
                            onCategoryClick(cat.id)
                        },
                        onDebtClick = {
                            saveCurrent()
                            onDebtClick()
                        },
                        onSubscriptionClick = {
                            saveCurrent()
                            onSubscriptionClick()
                        },
                        onSavingGoalClick = {
                            saveCurrent()
                            onSavingGoalClick()
                        },
                        onTemplateClick = {
                            saveCurrent()
                            onTemplateClick()
                        }
                    )
                }
            }
        }
    }
}
