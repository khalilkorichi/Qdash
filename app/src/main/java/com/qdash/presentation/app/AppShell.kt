package com.qdash.presentation.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.qdash.core.di.AppContainer
import com.qdash.presentation.ViewModelFactory
import com.qdash.presentation.components.radialmenu.AddActionFabContainer
import com.qdash.presentation.navigation.FinTrackNavGraph
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import com.qdash.domain.model.Transaction
import com.qdash.presentation.navigation.mainBottomNavScreens
import com.qdash.presentation.settings.SettingsViewModel
import com.qdash.presentation.update.UpdatesViewModel
import com.qdash.presentation.update.UpdateUiState
import com.qdash.presentation.update.UpdateBottomBar
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.qdash.presentation.ai.components.FloatingAiBubble
import com.qdash.presentation.ai.components.MiniChatOverlay
import com.qdash.presentation.ai.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle


/**
 * FinTrackAppShell — isolated composable that owns the NavController and
 * observes currentBackStackEntry. This prevents any recomposition 
 * propagating up to MainActivity's setContent or KdachTheme.
 */
@Composable
internal fun FinTrackAppShell(
    container: AppContainer,
    factory: ViewModelFactory,
    settingsViewModel: SettingsViewModel,
    startDestination: String,
    isFirstLaunch: Boolean,
    pendingDeepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    // Shared Updates View Model for global background updating
    val updatesViewModel: UpdatesViewModel = viewModel(factory = factory)
    val updateUiState by updatesViewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                updatesViewModel.checkForUpdatesThrottled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val aiChatViewModel: com.qdash.presentation.ai.AiChatViewModel = viewModel(factory = factory)
    var isUpdateDismissed by remember(updateUiState) { mutableStateOf(false) }
    val showUpdateBar = remember(updateUiState) {
        updateUiState !is UpdateUiState.Idle &&
        updateUiState !is UpdateUiState.Checking &&
        updateUiState !is UpdateUiState.NoUpdate
    }
    val isUpdateBarVisible = showUpdateBar && !isUpdateDismissed

    // currentRoute is now observed INSIDE the shell, not at root level.
    // Only the shell and its children recompose on navigation changes.
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isBottomScreen = remember(currentRoute) {
        mainBottomNavScreens.any { it.route == currentRoute }
    }

    var scrollDeltaAccumulator by remember { mutableFloatStateOf(0f) }
    var isBottomControlsVisible by remember { mutableStateOf(true) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0) { // Scrolling down
                    scrollDeltaAccumulator += delta
                    if (scrollDeltaAccumulator < -100f) { // Significant scroll down to hide
                        isBottomControlsVisible = false
                    }
                } else if (delta > 0) { // Scrolling up
                    if (delta > 10f) { // Small threshold to avoid noise
                        isBottomControlsVisible = true
                        scrollDeltaAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(currentRoute) {
        isBottomControlsVisible = true
        scrollDeltaAccumulator = 0f
    }

    LaunchedEffect(pendingDeepLinkRoute) {
        val route = pendingDeepLinkRoute
        if (!route.isNullOrBlank() && !isFirstLaunch) {
            runCatching {
                if (route == Screen.Home.route) {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                } else {
                    navController.navigate(route) { launchSingleTop = true }
                }
            }
            onDeepLinkConsumed()
        }
    }

    val dynamicBottomPadding by animateDpAsState(
        targetValue = if (isBottomScreen && isBottomControlsVisible) 96.dp else 16.dp,
        animationSpec = tween(250),
        label = "dynamic_bottom_bar_padding"
    )

    CompositionLocalProvider(
        LocalNavController provides navController,
        com.qdash.presentation.navigation.LocalBottomBarPadding provides dynamicBottomPadding
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier.fillMaxSize()
            ) { _ ->
                FinTrackNavGraph(
                    navController = navController,
                    factory = factory,
                    container = container,
                    settingsViewModel = settingsViewModel,
                    startDestination = startDestination,
                    updatesViewModel = updatesViewModel,
                    aiChatViewModel = aiChatViewModel,
                    scope = scope,
                    isFirstLaunch = isFirstLaunch
                )
            }

            // ── Global In-App Update Top Banner (eliminates bottom congestion) ──
            val context = LocalContext.current
            AnimatedVisibility(
                visible = isBottomScreen && isUpdateBarVisible,
                enter = slideInVertically(initialOffsetY = { -it }, animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(300)) + fadeOut(animationSpec = tween(300)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
            ) {
                UpdateBottomBar(
                    uiState = updateUiState,
                    onUpdateClick = { updatesViewModel.downloadUpdate(it) },
                    onPauseClick = { updatesViewModel.pauseDownload(it) },
                    onResumeClick = { updatesViewModel.resumeDownload(it) },
                    onInstallClick = { info, file ->
                        updatesViewModel.triggerSafetyBackupAndInstall(context, info, file)
                    },
                    onDismiss = { isUpdateDismissed = true },
                    onNavigateToUpdates = { navController.navigate(Screen.Updates.route) }
                )
            }

            // ── Notched Bottom Navigation Bar ────────────────────────────────
            FinTrackBottomNavBar(
                navController = navController,
                currentRoute = currentRoute,
                isVisible = isBottomScreen && isBottomControlsVisible,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // ── Global FAB Overlay ────────────────────────────────────────────
            AnimatedVisibility(
                visible = isBottomScreen && isBottomControlsVisible,
                enter = fadeIn(animationSpec = tween(200)) + slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(200)
                ),
                exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(200)
                )
            ) {
                AddActionFabContainer(
                    onAddExpense = {
                        navController.navigate(Screen.AddTransaction.createRoute("EXPENSE"))
                    },
                    onAddIncome = {
                        navController.navigate(Screen.AddTransaction.createRoute("INCOME"))
                    },
                    onTransfer = { navController.navigate(Screen.Transfer.route) },
                    onAddSaving = { navController.navigate(Screen.Savings.route) },
                    onDebtPayment = { navController.navigate(Screen.Debts.route) },
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                )
            }

            // ── Global AI Chat Floating Bubble Overlay (Bottom-Left) ──────────
            val aiChatState by aiChatViewModel.uiState.collectAsStateWithLifecycle()

            val aiBubbleBottomPadding by animateDpAsState(
                targetValue = if (isBottomScreen && isBottomControlsVisible) 96.dp else 16.dp,
                animationSpec = tween(300),
                label = "ai_bubble_bottom_padding"
            )
            var isAiBubbleDocked by remember { mutableStateOf(false) }

            AnimatedVisibility(
                visible = isBottomScreen,
                enter = fadeIn(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(200))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(
                            bottom = aiBubbleBottomPadding,
                            start = if (isAiBubbleDocked) 0.dp else 16.dp,
                            end = if (isAiBubbleDocked) 0.dp else 16.dp
                        ),
                    contentAlignment = Alignment.BottomEnd // Left side in RTL
                ) {
                    if (!aiChatState.isMiniChatOpen) {
                        com.qdash.presentation.ai.components.FloatingAiBubble(
                            isDocked = isAiBubbleDocked,
                            onToggleDock = { isAiBubbleDocked = !isAiBubbleDocked },
                            onClick = {
                                if (isAiBubbleDocked) {
                                    isAiBubbleDocked = false
                                } else {
                                    aiChatViewModel.toggleMiniChat()
                                }
                            }
                        )
                    } else {
                        com.qdash.presentation.ai.components.MiniChatOverlay(
                            messages = aiChatState.messages,
                            suggestions = aiChatState.suggestions,
                            isLoading = aiChatState.isLoading,
                            inputText = aiChatState.inputText,
                            onInputTextChange = { aiChatViewModel.setInputText(it) },
                            onSendMessage = { aiChatViewModel.sendMessage() },
                            onSuggestionClick = { aiChatViewModel.selectSuggestion(it) },
                            onConfirmDraft = { aiChatViewModel.confirmDraft(it) },
                            onCancelDraft = { aiChatViewModel.cancelDraft(it) },
                            onUpdateDraftField = { msgId, field, value ->
                                aiChatViewModel.updateDraftField(msgId, field, value)
                            },
                            onConfirmTransfer = { aiChatViewModel.confirmTransfer(it) },
                            onCancelTransfer = { aiChatViewModel.cancelTransfer(it) },
                            onSaveLowBalanceLimit = { msgId, limit -> aiChatViewModel.saveLowBalanceLimit(msgId, limit) },
                            onUpdateLowBalanceLimitField = { msgId, limit -> aiChatViewModel.updateLowBalanceLimitField(msgId, limit) },
                            onDuplicateTransaction = { aiChatViewModel.duplicateTransaction(it) },
                            onStartEditingTransaction = { msgId, tx -> aiChatViewModel.startEditingTransaction(msgId, tx) },
                            onFullScreenClick = {
                                aiChatViewModel.toggleMiniChat()
                                navController.navigate(Screen.AiChat.route) {
                                    launchSingleTop = true
                                }
                            },
                            onCloseClick = { aiChatViewModel.toggleMiniChat() },
                            selectedModelId = aiChatState.selectedModelId,
                            models = aiChatState.models,
                            onModelSelected = { aiChatViewModel.selectModel(it) },
                            accounts = aiChatState.accounts,
                            categories = aiChatState.categories,
                            error = aiChatState.error,
                            onRetryClick = { aiChatViewModel.retryLastMessage() },
                            onDismissErrorClick = { aiChatViewModel.dismissError() }
                        )
                    }
                }
            }
        }
    }
}
