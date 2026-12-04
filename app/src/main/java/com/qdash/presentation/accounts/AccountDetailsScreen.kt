package com.qdash.presentation.accounts

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.core.ui.components.UnifiedScreenHeader
import com.qdash.domain.model.Transaction
import com.qdash.presentation.transactions.DeleteTransactionDialog


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailsScreen(
    viewModel: AccountDetailsViewModel,
    onBack: () -> Unit,
    onEditAccount: (Long) -> Unit,
    onEditTransaction: (String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddAmanaSheet by remember { mutableStateOf(false) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it, "حسناً", duration = SnackbarDuration.Short)
            viewModel.clearError()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            modifier = modifier,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            floatingActionButton = {
                val account = uiState.account
                if (account != null) {
                    val activeTab = if (account.isAmanaEnabled) selectedTab else 0
                    if (account.isAmanaEnabled && activeTab == 1) { // Amana tab
                        ExtendedFloatingActionButton(
                            onClick = { showAddAmanaSheet = true },
                            containerColor = primaryColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("إضافة أمانة") }
                        )
                    } else {
                        FloatingActionButton(
                            onClick = { onEditAccount(account.id) },
                            containerColor = primaryColor,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "تعديل الحساب")
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                UnifiedScreenHeader(
                    title = uiState.account?.name ?: "تفاصيل الحساب",
                    subtitle = "تفاصيل الرصيد والمعاملات والأمانات",
                    showBackButton = true,
                    onBackClick = onBack
                )

                if (uiState.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = primaryColor)
                    }
                    return@Scaffold
                }

                val account = uiState.account ?: return@Scaffold
                val activeTab = if (account.isAmanaEnabled) selectedTab else 0

                AccountBalanceCard(
                    balance = account.balance,
                    isActive = account.isActive,
                    totalAmana = if (account.isAmanaEnabled) uiState.totalAmanaForAccount else 0.0,
                    realBalance = if (account.isAmanaEnabled) uiState.realBalance else account.balance,
                    isAmanaEnabled = account.isAmanaEnabled,
                    currencyCode = account.currency
                )

                if (account.isAmanaEnabled) {
                    // --- Custom Premium Tabs ---
                    val tabs = listOf("المعاملات", "الأمانات")
                    AccountDetailsTabSelector(
                        tabs = tabs,
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it }
                    )
                }

                // --- Tab content with transition animation ---
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInHorizontally { width -> width } + fadeIn()).togetherWith(
                                slideOutHorizontally { width -> -width } + fadeOut()
                            )
                        } else {
                            (slideInHorizontally { width -> -width } + fadeIn()).togetherWith(
                                slideOutHorizontally { width -> width } + fadeOut()
                            )
                        }
                    },
                    label = "TabContentAnimation",
                    modifier = Modifier.weight(1f)
                ) { targetTab ->
                    when (targetTab) {
                        0 -> TransactionsTab(
                            transactions = uiState.transactions,
                            categories = uiState.categories,
                            accounts = uiState.accounts,
                            currentAccountId = uiState.account?.id,
                            onEditTransaction = { tx -> onEditTransaction(tx.type.name, tx.id) },
                            onDeleteTransaction = { tx -> transactionToDelete = tx }
                        )
                        1 -> AmanasTab(
                            amanas = uiState.amanas,
                            onDeleteAmana = { viewModel.deleteAmana(it) }
                        )
                    }
                }
            }
        }
    }

    // --- Delete Transaction Confirmation Dialog ---
    transactionToDelete?.let { tx ->
        DeleteTransactionDialog(
            transaction = tx,
            onDismiss = { transactionToDelete = null },
            onConfirm = {
                viewModel.deleteTransaction(tx)
                transactionToDelete = null
            }
        )
    }

    // --- Add Amana Bottom Sheet ---
    if (showAddAmanaSheet) {
        AddAmanaBottomSheet(
            currency = uiState.account?.currency ?: "DZD",
            isSaving = uiState.isSavingAmana,
            onDismiss = { showAddAmanaSheet = false },
            onConfirm = { name, ownerName, amount, notes ->
                viewModel.addAmana(name, ownerName, amount, notes)
                showAddAmanaSheet = false
            }
        )
    }
}
