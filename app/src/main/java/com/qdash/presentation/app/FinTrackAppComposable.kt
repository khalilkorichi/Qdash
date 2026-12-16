package com.qdash.presentation.app

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qdash.core.di.AppContainer
import com.qdash.core.preferences.AppearanceConfig
import com.qdash.core.preferences.PreferencesManager
import com.qdash.presentation.ViewModelFactory
import com.qdash.presentation.settings.SettingsViewModel
import com.qdash.ui.theme.KdachTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Top-level composable that wraps the entire app with theme, RTL direction,
 * and system bar configuration. Extracted from MainActivity.setContent{}.
 *
 * @param container The AppContainer for dependency injection
 * @param factory The ViewModelFactory for creating ViewModels
 * @param startDestination The initial navigation destination (Onboarding or Home)
 * @param isFirstLaunch Whether this is the first app launch (used to skip dark theme during onboarding)
 */
@Composable
fun FinTrackApp(
    container: AppContainer,
    factory: ViewModelFactory,
    startDestination: String,
    isFirstLaunch: Boolean = false,
    pendingDeepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

    // isDarkTheme reacts live to system dark mode when ThemeMode.SYSTEM is selected
    val appearanceConfig = if (isFirstLaunch) AppearanceConfig() else settingsUiState.appearanceConfig
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = if (isFirstLaunch) {
        false
    } else {
        when (appearanceConfig.themeMode) {
            PreferencesManager.ThemeMode.DARK -> true
            PreferencesManager.ThemeMode.LIGHT -> false
            PreferencesManager.ThemeMode.SYSTEM -> systemDark
        }
    }

    // Adjust status bar and navigation bar system icons based on light/dark mode
    val context = LocalContext.current
    LaunchedEffect(settingsUiState.isScreenPrivacyEnabled) {
        val activity = context as? ComponentActivity
        if (settingsUiState.isScreenPrivacyEnabled) {
            activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var isUnlocked by remember { mutableStateOf(!settingsUiState.isAppLockEnabled) }

    LaunchedEffect(isDarkTheme) {
        val activity = context as? ComponentActivity
        activity?.enableEdgeToEdge(
            statusBarStyle = if (isDarkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            },
            navigationBarStyle = if (isDarkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
        )
    }

    KdachTheme(darkTheme = isDarkTheme, appearanceConfig = appearanceConfig) {
        val windowBgArgb = MaterialTheme.colorScheme.background.toArgb()
        LaunchedEffect(windowBgArgb) {
            val activity = context as? ComponentActivity
            activity?.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowBgArgb))
        }
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            if (settingsUiState.isAppLockEnabled && !isUnlocked && !isFirstLaunch) {
                PinLockOverlay(
                    onVerifyPin = { pin -> settingsViewModel.verifyAppPin(pin) },
                    onUnlocked = { isUnlocked = true },
                    isBiometricEnabled = settingsUiState.isBiometricUnlockEnabled
                )
            } else {
                FinTrackAppShell(
                    container = container,
                    factory = factory,
                    settingsViewModel = settingsViewModel,
                    startDestination = startDestination,
                    isFirstLaunch = isFirstLaunch,
                    pendingDeepLinkRoute = pendingDeepLinkRoute,
                    onDeepLinkConsumed = onDeepLinkConsumed
                )
            }
        }
    }
}
