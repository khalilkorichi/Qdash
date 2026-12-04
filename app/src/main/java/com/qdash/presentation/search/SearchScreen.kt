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
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SearchTopBar(
                query = uiState.query,
                onQueryChange = { viewModel.onQueryChange(it) },
                onClear = { viewModel.clearQuery() },
                onBack = onBack,
                focusRequester = focusRequester,
                onSearch = {
                    if (uiState.query.isNotBlank()) {
                        viewModel.saveRecentSearch(uiState.query)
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
                onToggle = { filter -> viewModel.toggleFilter(filter) }
            )

            when {
                uiState.isSearching -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        userScrollEnabled = false
                    ) {
                        item {
                            SearchSectionHeader(title = "البحث عن نتائج...", count = 0)
                        }
                        items(5) {
                            SearchResultItemSkeleton()
                        }
                    }
                }

                uiState.query.isBlank() -> {
                    EmptyQueryState(
                        recentSearches = uiState.recentSearches,
                        suggestedCategories = uiState.suggestedCategories,
                        onSearchClick = { viewModel.onQueryChange(it) },
                        onRemove = { viewModel.removeRecentSearch(it) },
                        onClearAll = { viewModel.clearRecentSearches() }
                    )
                }

                !uiState.hasAnyResult -> {
                    SearchEmptyState(query = uiState.query)
                }

                else -> {
                    SearchResultsList(
                        uiState = uiState,
                        onTransactionClick = { t ->
                            viewModel.saveRecentSearch(uiState.query)
                            onTransactionClick(t.id)
                        },
                        onAccountClick = { acc ->
                            viewModel.saveRecentSearch(uiState.query)
                            onAccountClick(acc.id)
                        },
                        onCategoryClick = { cat ->
                            viewModel.saveRecentSearch(uiState.query)
                            onCategoryClick(cat.id)
                        },
                        onDebtClick = {
                            viewModel.saveRecentSearch(uiState.query)
                            onDebtClick()
                        },
                        onSubscriptionClick = {
                            viewModel.saveRecentSearch(uiState.query)
                            onSubscriptionClick()
                        },
                        onSavingGoalClick = {
                            viewModel.saveRecentSearch(uiState.query)
                            onSavingGoalClick()
                        },
                        onTemplateClick = {
                            viewModel.saveRecentSearch(uiState.query)
                            onTemplateClick()
                        }
                    )
                }
            }
        }
    }
}
