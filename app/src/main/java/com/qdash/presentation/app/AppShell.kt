package com.qdash.presentation.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import com.qdash.domain.model.AiVoiceMode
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
            FloatingAiOverlayContainer(
                aiChatViewModel = aiChatViewModel,
                isBottomScreen = isBottomScreen,
                isBottomControlsVisible = isBottomControlsVisible,
                onNavigateToFullScreen = {
                    navController.navigate(Screen.AiChat.route) {
                        launchSingleTop = true
                    }
                },
                onNavigateToVoiceAssistant = {
                    aiChatViewModel.setVoiceMode(AiVoiceMode.CONVERSATION)
                    navController.navigate(Screen.AiVoice.route) {
                        launchSingleTop = true
                    }
                }
            )
        }
    }
}

@Composable
private fun FloatingAiOverlayContainer(
    aiChatViewModel: AiChatViewModel,
    isBottomScreen: Boolean,
    isBottomControlsVisible: Boolean,
    onNavigateToFullScreen: () -> Unit,
    onNavigateToVoiceAssistant: () -> Unit
) {
    val aiChatState by aiChatViewModel.uiState.collectAsStateWithLifecycle()
    val aiBubbleBottomPadding by animateDpAsState(
        targetValue = if (isBottomScreen && isBottomControlsVisible && !aiChatState.isMiniChatOpen) 96.dp else 12.dp,
        animationSpec = tween(300),
        label = "ai_bubble_bottom_padding"
    )
    var isAiBubbleDocked by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = isBottomScreen,
        enter = fadeIn(animationSpec = tween(200)),
        exit = fadeOut(animationSpec = tween(200))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = aiChatState.isMiniChatOpen,
                enter = fadeIn(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(180))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = aiChatViewModel::toggleMiniChat
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .then(if (aiChatState.isMiniChatOpen) Modifier.imePadding() else Modifier)
                    .padding(
                        bottom = aiBubbleBottomPadding,
                        start = when {
                            aiChatState.isMiniChatOpen -> 12.dp
                            isAiBubbleDocked -> 0.dp
                            else -> 16.dp
                        },
                        end = when {
                            aiChatState.isMiniChatOpen -> 12.dp
                            isAiBubbleDocked -> 0.dp
                            else -> 16.dp
                        }
                    ),
                contentAlignment = if (aiChatState.isMiniChatOpen) Alignment.BottomCenter else Alignment.BottomEnd
            ) {
                if (!aiChatState.isMiniChatOpen) {
                    FloatingAiBubble(
                        isDocked = isAiBubbleDocked,
                        onToggleDock = { isAiBubbleDocked = !isAiBubbleDocked },
                        onClick = {
                            if (isAiBubbleDocked) isAiBubbleDocked = false
                            else aiChatViewModel.toggleMiniChat()
                        }
                    )
                } else {
                    MiniChatOverlay(
                        messages = aiChatState.messages,
                        suggestions = aiChatState.suggestions,
                        isLoading = aiChatState.isLoading || aiChatState.isAiTyping,
                        inputText = aiChatState.inputText,
                        onInputTextChange = aiChatViewModel::setInputText,
                        onSendMessage = { aiChatViewModel.sendMessage() },
                        onSuggestionClick = aiChatViewModel::selectSuggestion,
                        onConfirmDraft = aiChatViewModel::confirmDraft,
                        onCancelDraft = aiChatViewModel::cancelDraft,
                        onUpdateDraftField = aiChatViewModel::updateDraftField,
                        onConfirmTransfer = aiChatViewModel::confirmTransfer,
                        onCancelTransfer = aiChatViewModel::cancelTransfer,
                        onSaveLowBalanceLimit = aiChatViewModel::saveLowBalanceLimit,
                        onUpdateLowBalanceLimitField = aiChatViewModel::updateLowBalanceLimitField,
                        onDuplicateTransaction = aiChatViewModel::duplicateTransaction,
                        onStartEditingTransaction = aiChatViewModel::startEditingTransaction,
                        onFullScreenClick = {
                            aiChatViewModel.toggleMiniChat()
                            onNavigateToFullScreen()
                        },
                        onCloseClick = aiChatViewModel::toggleMiniChat,
                        selectedModelId = aiChatState.selectedModelId,
                        models = aiChatState.models,
                        onModelSelected = aiChatViewModel::selectModel,
                        accounts = aiChatState.accounts,
                        categories = aiChatState.categories,
                        error = aiChatState.error,
                        onRetryClick = aiChatViewModel::retryLastMessage,
                        onDismissErrorClick = aiChatViewModel::dismissError,
                        availability = aiChatState.modelAvailability,
                        latencyMs = aiChatState.modelLatencyMs,
                        providerStatuses = aiChatState.providerStatuses,
                        providerKeySources = aiChatState.providerKeySources,
                        isRefreshingModels = aiChatState.isRefreshingModels,
                        onRefreshModels = aiChatViewModel::checkModelAvailability,
                        onTestModel = aiChatViewModel::testSingleModel,
                        onStopGenerating = aiChatViewModel::stopGenerating,
                        onNewChatClick = aiChatViewModel::createNewSession,
                        onVoiceAssistantClick = {
                            aiChatViewModel.toggleMiniChat()
                            onNavigateToVoiceAssistant()
                        },
                        onTranscribeAudio = { b64 -> aiChatViewModel.transcribeAudioClip(b64) },
                        onSynthesizeSpeech = { spoken, voice -> aiChatViewModel.synthesizeVoiceReply(spoken, voice) },
                        preferCloudStt = aiChatState.voicePreferCloudStt,
                        voiceName = aiChatState.voiceName,
                        voiceSpeed = aiChatState.voiceSpeed,
                        preferCloudHdTts = aiChatState.voicePreferCloudHd,
                        currentSessionTitle = aiChatState.currentSessionTitle.takeIf { it != AiChatViewModel.NEW_SESSION_TITLE }
                    )
                }
            }
        }
    }
}
