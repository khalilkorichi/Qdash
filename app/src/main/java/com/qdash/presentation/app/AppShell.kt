package com.qdash.presentation.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.qdash.core.di.AppContainer
import com.qdash.domain.model.AiVoiceMode
import com.qdash.presentation.ViewModelFactory
import com.qdash.presentation.ai.*
import com.qdash.presentation.ai.components.FloatingAiBubble
import com.qdash.presentation.ai.components.MiniChatOverlay
import com.qdash.presentation.components.radialmenu.AddActionFabContainer
import com.qdash.presentation.navigation.FinTrackNavGraph
import com.qdash.presentation.navigation.LocalBottomBarPadding
import com.qdash.presentation.navigation.LocalNavController
import com.qdash.presentation.navigation.Screen
import com.qdash.presentation.navigation.mainBottomNavScreens
import com.qdash.presentation.update.UpdateBottomBar
import com.qdash.presentation.update.UpdateUiState
import com.qdash.presentation.update.UpdatesViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val MainBottomNavRoutes: Set<String> = mainBottomNavScreens.mapTo(HashSet()) { it.route }

/**
 * FinTrackAppShell — isolated composable that owns the NavController and
 * observes currentBackStackEntry. Keeps frequently changing state (update progress,
 * AI chat state, scroll delta accumulation) scoped to leaf overlays so scrolling and
 * typing never recompose the NavHost or root theme.
 */
@Composable
internal fun FinTrackAppShell(
    container: AppContainer,
    factory: ViewModelFactory,
    startDestination: String,
    isFirstLaunch: Boolean,
    pendingDeepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val sharedViewModelOwner = checkNotNull(LocalViewModelStoreOwner.current)

    // Shared Updates ViewModel for global background updating
    val updatesViewModel: UpdatesViewModel = viewModel(
        viewModelStoreOwner = sharedViewModelOwner,
        factory = factory
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, updatesViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updatesViewModel.checkForUpdatesThrottled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Lazily acquire AiChatViewModel on demand so cold startup does not parse
    // chat history, scan transactions, or load the full AI model catalog.
    var isAiViewModelActivated by remember { mutableStateOf(false) }
    val getOrCreateAiViewModel = remember(sharedViewModelOwner, factory) {
        {
            isAiViewModelActivated = true
            ViewModelProvider(sharedViewModelOwner, factory)[AiChatViewModel::class.java]
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isBottomScreen = currentRoute != null && currentRoute in MainBottomNavRoutes

    var isBottomControlsVisible by remember { mutableStateOf(true) }

    // Plain mutable variable avoids Compose snapshot write-observer overhead on every scroll pixel.
    val scrollAccumulator = remember { FloatArray(1) }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f) {
                    val next = scrollAccumulator[0] + delta
                    scrollAccumulator[0] = next
                    if (next < -100f && isBottomControlsVisible) {
                        isBottomControlsVisible = false
                    }
                } else if (delta > 10f) {
                    scrollAccumulator[0] = 0f
                    if (!isBottomControlsVisible) {
                        isBottomControlsVisible = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(currentRoute) {
        isBottomControlsVisible = true
        scrollAccumulator[0] = 0f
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

    // Constant per-route bottom clearance avoids 30-frame LazyColumn re-layouts
    // across all 19 consumers whenever the floating bottom bar hides on scroll.
    val bottomBarPadding = if (isBottomScreen) 96.dp else 16.dp

    CompositionLocalProvider(
        LocalNavController provides navController,
        LocalBottomBarPadding provides bottomBarPadding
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
                    sharedViewModelOwner = sharedViewModelOwner,
                    startDestination = startDestination,
                    updatesViewModel = updatesViewModel,
                    scope = scope,
                    isFirstLaunch = isFirstLaunch
                )
            }

            UpdateBannerOverlay(
                updatesViewModel = updatesViewModel,
                isBottomScreen = isBottomScreen,
                navController = navController,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
            )

            FinTrackBottomNavBar(
                navController = navController,
                currentRoute = currentRoute,
                isVisible = isBottomScreen && isBottomControlsVisible,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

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

            if (isBottomScreen) {
                FloatingAiOverlayContainer(
                    isAiViewModelActivated = isAiViewModelActivated,
                    getOrCreateAiViewModel = getOrCreateAiViewModel,
                    isBottomControlsVisible = isBottomControlsVisible,
                    onNavigateToFullScreen = {
                        navController.navigate(Screen.AiChat.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToVoiceAssistant = {
                        getOrCreateAiViewModel().setVoiceMode(AiVoiceMode.CONVERSATION)
                        navController.navigate(Screen.AiVoice.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun UpdateBannerOverlay(
    updatesViewModel: UpdatesViewModel,
    isBottomScreen: Boolean,
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val updateUiState by updatesViewModel.uiState.collectAsStateWithLifecycle()
    var isUpdateDismissed by remember(updateUiState) { mutableStateOf(false) }
    val showUpdateBar = remember(updateUiState) {
        updateUiState !is UpdateUiState.Idle &&
            updateUiState !is UpdateUiState.Checking &&
            updateUiState !is UpdateUiState.NoUpdate
    }
    val context = LocalContext.current

    AnimatedVisibility(
        visible = isBottomScreen && showUpdateBar && !isUpdateDismissed,
        enter = slideInVertically(initialOffsetY = { -it }, animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
        exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(300)) + fadeOut(animationSpec = tween(300)),
        modifier = modifier
    ) {
        UpdateBottomBar(
            uiState = updateUiState,
            onUpdateClick = updatesViewModel::downloadUpdate,
            onPauseClick = updatesViewModel::pauseDownload,
            onResumeClick = updatesViewModel::resumeDownload,
            onInstallClick = { info, file ->
                updatesViewModel.triggerSafetyBackupAndInstall(context, info, file)
            },
            onDismiss = { isUpdateDismissed = true },
            onNavigateToUpdates = { navController.navigate(Screen.Updates.route) }
        )
    }
}

@Composable
private fun FloatingAiOverlayContainer(
    isAiViewModelActivated: Boolean,
    getOrCreateAiViewModel: () -> AiChatViewModel,
    isBottomControlsVisible: Boolean,
    onNavigateToFullScreen: () -> Unit,
    onNavigateToVoiceAssistant: () -> Unit
) {
    val activeViewModel = remember(isAiViewModelActivated, getOrCreateAiViewModel) {
        if (isAiViewModelActivated) getOrCreateAiViewModel() else null
    }
    val isMiniChatOpenFlow = remember(activeViewModel) {
        activeViewModel?.uiState?.map { it.isMiniChatOpen }?.distinctUntilChanged()
            ?: kotlinx.coroutines.flow.flowOf(false)
    }
    val isMiniChatOpen by isMiniChatOpenFlow.collectAsStateWithLifecycle(
        initialValue = activeViewModel?.uiState?.value?.isMiniChatOpen == true
    )

    val aiBubbleBottomPaddingState = animateDpAsState(
        targetValue = if (isBottomControlsVisible && !isMiniChatOpen) 96.dp else 12.dp,
        animationSpec = tween(300),
        label = "ai_bubble_bottom_padding"
    )
    var isAiBubbleDocked by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = isMiniChatOpen,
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
                        onClick = { activeViewModel?.toggleMiniChat() }
                    )
            )
        }

        if (!isMiniChatOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = if (isAiBubbleDocked) 0.dp else 16.dp)
                    .offset { IntOffset(0, -aiBubbleBottomPaddingState.value.roundToPx()) },
                contentAlignment = Alignment.BottomEnd
            ) {
                FloatingAiBubble(
                    isDocked = isAiBubbleDocked,
                    onToggleDock = { isAiBubbleDocked = !isAiBubbleDocked },
                    onClick = {
                        if (isAiBubbleDocked) {
                            isAiBubbleDocked = false
                        } else {
                            getOrCreateAiViewModel().toggleMiniChat()
                        }
                    }
                )
            }
        } else if (activeViewModel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                MiniChatOverlayHost(
                    aiChatViewModel = activeViewModel,
                    onNavigateToFullScreen = onNavigateToFullScreen,
                    onNavigateToVoiceAssistant = onNavigateToVoiceAssistant
                )
            }
        }
    }
}

@Composable
private fun MiniChatOverlayHost(
    aiChatViewModel: AiChatViewModel,
    onNavigateToFullScreen: () -> Unit,
    onNavigateToVoiceAssistant: () -> Unit
) {
    val aiChatState by aiChatViewModel.uiState.collectAsStateWithLifecycle()
    MiniChatOverlay(
        messages = aiChatState.messages,
        suggestions = aiChatState.suggestions,
        isLoading = aiChatState.isLoading || aiChatState.isAiTyping,
        inputTextFlow = aiChatViewModel.inputText,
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
        onTranscribeAudioStream = { b64, onPartial -> aiChatViewModel.transcribeAudioClipStream(b64, onPartialTranscript = onPartial) },
        onSynthesizeSpeech = { spoken, voice -> aiChatViewModel.synthesizeVoiceReply(spoken, voice) },
        onSynthesizeSpeechStream = aiChatViewModel::synthesizeVoiceReplyStream,
        streamingTextFlow = aiChatViewModel.streamingText,
        preferCloudStt = aiChatState.voicePreferCloudStt,
        voiceName = aiChatState.voiceName,
        voiceSpeed = aiChatState.voiceSpeed,
        preferCloudHdTts = aiChatState.voicePreferCloudHd,
        readingMode = if (aiChatState.voiceSmartReader) com.qdash.domain.ai.AiSpeechReadingMode.FOCUSED else com.qdash.domain.ai.AiSpeechReadingMode.FULL,
        currencyMode = aiChatState.voiceCurrencyMode,
        currentSessionTitle = aiChatState.currentSessionTitle.takeIf { it != AiChatViewModel.NEW_SESSION_TITLE }
    )
}
