package com.qdash.presentation.app

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qdash.core.di.AppContainer
import com.qdash.core.preferences.AppearanceConfig
import com.qdash.core.preferences.PreferencesManager
import com.qdash.presentation.ViewModelFactory
import com.qdash.ui.theme.KdachTheme

/**
 * Top-level composable that wraps the entire app with theme and system bar configuration.
 * Observes only granular [PreferencesManager.appearanceConfig] and [PreferencesManager.securityConfig]
 * streams so unrelated settings edits never trigger root recompositions and [SettingsViewModel]
 * is instantiated lazily when the Settings screen is opened.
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
    val prefs = container.preferencesManager
    val storedAppearance by prefs.appearanceConfig.collectAsStateWithLifecycle()
    val securityConfig by prefs.securityConfig.collectAsStateWithLifecycle()

    // isDarkTheme reacts live to system dark mode when ThemeMode.SYSTEM is selected
    val appearanceConfig = if (isFirstLaunch) DefaultFirstLaunchAppearance else storedAppearance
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

    val context = LocalContext.current
    LaunchedEffect(securityConfig.isScreenPrivacyEnabled) {
        val activity = context as? ComponentActivity
        if (securityConfig.isScreenPrivacyEnabled) {
            activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var isUnlocked by remember { mutableStateOf(!securityConfig.isAppLockEnabled) }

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
        if (securityConfig.isAppLockEnabled && !isUnlocked && !isFirstLaunch) {
            PinLockOverlay(
                onVerifyPin = prefs::verifyAppPin,
                onUnlocked = { isUnlocked = true },
                isBiometricEnabled = securityConfig.isBiometricUnlockEnabled
            )
        } else {
            FinTrackAppShell(
                container = container,
                factory = factory,
                startDestination = startDestination,
                isFirstLaunch = isFirstLaunch,
                pendingDeepLinkRoute = pendingDeepLinkRoute,
                onDeepLinkConsumed = onDeepLinkConsumed
            )
        }
    }
}

private val DefaultFirstLaunchAppearance = AppearanceConfig()
