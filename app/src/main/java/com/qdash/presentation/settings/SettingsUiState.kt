package com.qdash.presentation.settings

import androidx.compose.runtime.Immutable
import com.qdash.core.preferences.AppearanceConfig
import com.qdash.domain.ai.AiKeySource
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType

@Immutable
data class SettingsUiState(
    val lastBackupDate: String = "غير متوفر",
    val isAutoBackupEnabled: Boolean = false,
    val connectedAccountEmail: String? = null,
    val backupRestoreStatus: String? = null,
    val isSyncing: Boolean = false,
    val isLoading: Boolean = false,
    val isDarkTheme: Boolean = false,
    val appearanceConfig: AppearanceConfig = AppearanceConfig(),
    val isHideDecimalsEnabled: Boolean = true,
    val isAmountWordsEnabled: Boolean = true,
    val useWesternNumerals: Boolean = true,
    val useAlgerianMonths: Boolean = true,
    val notifBillingReminder: Boolean = true,
    val notifSalaryReminder: Boolean = true,
    val notifBudgetAlert: Boolean = true,
    val notifWeeklyReport: Boolean = false,
    val notifGoalProgress: Boolean = true,
    val notifSmartReminders: Boolean = true,
    val selectedAiModel: String = AiModelCatalog.DEFAULT_MODEL_ID,
    val customGeminiApiKey: String = "",
    val customOpenRouterApiKey: String = "",
    val customOpenCodeApiKey: String = "",
    val customNvidiaApiKey: String = "",
    val customAgentRouterApiKey: String = "",
    val providerKeySources: Map<AiProviderType, AiKeySource> = emptyMap(),
    val dashboardSectionsOrder: List<String> = emptyList(),
    val dashboardSectionsVisibility: Map<String, Boolean> = emptyMap(),
    val lastSyncTimestamp: Long = 0L,
    val isScreenPrivacyEnabled: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val isBiometricUnlockEnabled: Boolean = false
) {
    val customAiApiKeys: Map<AiProviderType, String>
        get() = mapOf(
            AiProviderType.GEMINI to customGeminiApiKey,
            AiProviderType.OPENROUTER to customOpenRouterApiKey,
            AiProviderType.OPENCODE to customOpenCodeApiKey,
            AiProviderType.NVIDIA to customNvidiaApiKey,
            AiProviderType.AGENTROUTER to customAgentRouterApiKey
        )
}
