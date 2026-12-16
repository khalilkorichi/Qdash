package com.qdash.presentation.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.qdash.domain.ai.AiProviderType
import com.qdash.domain.model.UserProfile
import com.qdash.domain.repository.AiRepository
import com.qdash.domain.repository.AuthRepository
import com.qdash.domain.repository.DriveSyncRepository
import com.qdash.domain.usecase.settings.ExportSettingsUseCase
import com.qdash.domain.usecase.settings.ResetAppDataUseCase
import com.qdash.domain.usecase.settings.RestoreBackupUseCase
import com.qdash.domain.usecase.settings.CheckForExistingBackupUseCase
import com.qdash.domain.usecase.settings.RestoreFromDriveUseCase
import com.qdash.domain.model.BackupFileMetadata
import com.qdash.core.preferences.*
import com.qdash.core.utils.FormatterUtils
import java.util.UUID
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val exportSettingsUseCase: ExportSettingsUseCase,
    private val resetAppDataUseCase: ResetAppDataUseCase,
    private val restoreBackupUseCase: RestoreBackupUseCase,
    internal val preferencesManager: com.qdash.core.preferences.PreferencesManager,
    private val authRepository: AuthRepository,
    private val driveSyncRepository: DriveSyncRepository,
    private val checkForExistingBackupUseCase: CheckForExistingBackupUseCase,
    private val restoreFromDriveUseCase: RestoreFromDriveUseCase,
    private val context: Context,
    private val aiRepository: AiRepository? = null
) : ViewModel() {

    val backupFoundToRestore: StateFlow<BackupFileMetadata?> = driveSyncRepository.backupFoundToRestore

    private val _isRestoringBackup = MutableStateFlow(false)
    val isRestoringBackup: StateFlow<Boolean> = _isRestoringBackup.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = authRepository.getUserProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    internal val _uiState = MutableStateFlow(
        SettingsUiState(
            isDarkTheme = preferencesManager.darkModeEnabled,
            appearanceConfig = preferencesManager.appearanceConfig.value,
            isHideDecimalsEnabled = preferencesManager.hideDecimalsEnabled,
            isAmountWordsEnabled = preferencesManager.amountWordsEnabled,
            useWesternNumerals = preferencesManager.useWesternNumerals,
            useAlgerianMonths = preferencesManager.useAlgerianMonths,
            notifBillingReminder = preferencesManager.notifBillingReminder,
            notifSalaryReminder = preferencesManager.notifSalaryReminder,
            notifBudgetAlert = preferencesManager.notifBudgetAlert,
            notifWeeklyReport = preferencesManager.notifWeeklyReport,
            notifGoalProgress = preferencesManager.notifGoalProgress,
            notifSmartReminders = preferencesManager.notifSmartReminders,
            selectedAiModel = preferencesManager.selectedAiModel,
            customGeminiApiKey = preferencesManager.customGeminiApiKey,
            customOpenRouterApiKey = preferencesManager.customOpenRouterApiKey,
            customOpenCodeApiKey = preferencesManager.customOpenCodeApiKey,
            customNvidiaApiKey = preferencesManager.customNvidiaApiKey,
            customAgentRouterApiKey = preferencesManager.customAgentRouterApiKey,
            providerKeySources = aiRepository?.getProviderKeySources().orEmpty(),
            lastSyncTimestamp = preferencesManager.lastSyncTimestamp,
            isScreenPrivacyEnabled = preferencesManager.screenPrivacyEnabled,
            isAppLockEnabled = preferencesManager.isAppLockEnabled,
            isBiometricUnlockEnabled = preferencesManager.biometricUnlockEnabled
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadBackupPreferences()
        viewModelScope.launch {
            preferencesManager.selectedAiModelFlow.collectLatest { modelId ->
                _uiState.update { it.copy(selectedAiModel = modelId) }
            }
        }
        viewModelScope.launch {
            preferencesManager.appearanceConfig.collect { config ->
                _uiState.update {
                    it.copy(
                        appearanceConfig = config,
                        isDarkTheme = preferencesManager.darkModeEnabled
                    )
                }
            }
        }
    }

    fun toggleScreenPrivacy(enabled: Boolean) {
        preferencesManager.screenPrivacyEnabled = enabled
        _uiState.update { it.copy(isScreenPrivacyEnabled = enabled) }
    }

    fun setAppPin(pin: String) {
        val cleaned = pin.filter { it.isDigit() }
        if (cleaned.length != 4) return
        preferencesManager.appPinHash = hashPin(cleaned)
        _uiState.update { it.copy(isAppLockEnabled = true) }
    }

    fun clearAppPin() {
        preferencesManager.appPinHash = null
        preferencesManager.biometricUnlockEnabled = false
        _uiState.update { it.copy(isAppLockEnabled = false, isBiometricUnlockEnabled = false) }
    }

    fun toggleBiometricUnlock(enabled: Boolean) {
        preferencesManager.biometricUnlockEnabled = enabled
        _uiState.update { it.copy(isBiometricUnlockEnabled = enabled) }
    }

    fun verifyAppPin(pin: String): Boolean {
        val stored = preferencesManager.appPinHash ?: return true
        return stored == hashPin(pin.filter { it.isDigit() })
    }

    private fun hashPin(pin: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("qdash_pin_salt_v1:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun loadBackupPreferences() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val date = preferencesManager.lastBackupDate
            val autoBackup = preferencesManager.autoBackupEnabled
            val email = preferencesManager.connectedEmail
            val darkTheme = preferencesManager.darkModeEnabled
            val hideDecimals = preferencesManager.hideDecimalsEnabled
            val amountWords = preferencesManager.amountWordsEnabled
            val useWestern = preferencesManager.useWesternNumerals
            val useAlgerian = preferencesManager.useAlgerianMonths

            val sectionsOrder = preferencesManager.dashboardSectionsOrder.split(",")
            val sectionsVisibility = sectionsOrder.associateWith { preferencesManager.isSectionVisible(it) }

            FormatterUtils.hideDecimals = hideDecimals
            FormatterUtils.useWesternNumerals = useWestern
            FormatterUtils.useAlgerianMonths = useAlgerian

            _uiState.update {
                it.copy(
                    lastBackupDate = date,
                    isAutoBackupEnabled = autoBackup,
                    connectedAccountEmail = email,
                    isDarkTheme = darkTheme,
                    isHideDecimalsEnabled = hideDecimals,
                    isAmountWordsEnabled = amountWords,
                    useWesternNumerals = useWestern,
                    useAlgerianMonths = useAlgerian,
                    notifBillingReminder = preferencesManager.notifBillingReminder,
                    notifSalaryReminder = preferencesManager.notifSalaryReminder,
                    notifBudgetAlert = preferencesManager.notifBudgetAlert,
                    notifWeeklyReport = preferencesManager.notifWeeklyReport,
                    notifGoalProgress = preferencesManager.notifGoalProgress,
                    notifSmartReminders = preferencesManager.notifSmartReminders,
                    selectedAiModel = preferencesManager.selectedAiModel,
                    customGeminiApiKey = preferencesManager.customGeminiApiKey,
                    customOpenRouterApiKey = preferencesManager.customOpenRouterApiKey,
                    customOpenCodeApiKey = preferencesManager.customOpenCodeApiKey,
                    customNvidiaApiKey = preferencesManager.customNvidiaApiKey,
                    customAgentRouterApiKey = preferencesManager.customAgentRouterApiKey,
                    providerKeySources = aiRepository?.getProviderKeySources().orEmpty(),
                    dashboardSectionsOrder = sectionsOrder,
                    dashboardSectionsVisibility = sectionsVisibility,
                    lastSyncTimestamp = preferencesManager.lastSyncTimestamp
                )
            }
        }
    }

    fun refreshSyncTimestamp() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val lastSync = preferencesManager.lastSyncTimestamp
            _uiState.update {
                it.copy(lastSyncTimestamp = lastSync)
            }
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        updateThemeMode(if (enabled) PreferencesManager.ThemeMode.DARK else PreferencesManager.ThemeMode.LIGHT)
    }

    fun toggleHideDecimals(enabled: Boolean) {
        preferencesManager.hideDecimalsEnabled = enabled
        FormatterUtils.hideDecimals = enabled
        _uiState.update { it.copy(isHideDecimalsEnabled = enabled) }
    }

    fun toggleAmountWords(enabled: Boolean) {
        preferencesManager.amountWordsEnabled = enabled
        _uiState.update { it.copy(isAmountWordsEnabled = enabled) }
    }

    fun toggleWesternNumerals(enabled: Boolean) {
        preferencesManager.useWesternNumerals = enabled
        FormatterUtils.useWesternNumerals = enabled
        _uiState.update { it.copy(useWesternNumerals = enabled) }
    }

    fun toggleAlgerianMonths(enabled: Boolean) {
        preferencesManager.useAlgerianMonths = enabled
        FormatterUtils.useAlgerianMonths = enabled
        _uiState.update { it.copy(useAlgerianMonths = enabled) }
    }

    fun toggleAutoBackup(enabled: Boolean) {
        preferencesManager.autoBackupEnabled = enabled
        _uiState.update { it.copy(isAutoBackupEnabled = enabled) }
    }

    fun toggleNotifBillingReminder(enabled: Boolean) {
        preferencesManager.notifBillingReminder = enabled
        _uiState.update { it.copy(notifBillingReminder = enabled) }
    }

    fun toggleNotifSalaryReminder(enabled: Boolean) {
        preferencesManager.notifSalaryReminder = enabled
        _uiState.update { it.copy(notifSalaryReminder = enabled) }
    }

    fun toggleNotifBudgetAlert(enabled: Boolean) {
        preferencesManager.notifBudgetAlert = enabled
        _uiState.update { it.copy(notifBudgetAlert = enabled) }
    }

    fun toggleNotifWeeklyReport(enabled: Boolean) {
        preferencesManager.notifWeeklyReport = enabled
        _uiState.update { it.copy(notifWeeklyReport = enabled) }
    }

    fun toggleNotifGoalProgress(enabled: Boolean) {
        preferencesManager.notifGoalProgress = enabled
        _uiState.update { it.copy(notifGoalProgress = enabled) }
    }

    fun toggleNotifSmartReminders(enabled: Boolean) {
        preferencesManager.notifSmartReminders = enabled
        _uiState.update { it.copy(notifSmartReminders = enabled) }
    }

    fun selectAiModel(modelId: String) {
        preferencesManager.selectedAiModel = modelId
        _uiState.update { it.copy(selectedAiModel = preferencesManager.selectedAiModel) }
    }

    fun saveCustomApiKeys(keys: Map<AiProviderType, String>) {
        AiProviderType.entries.forEach { provider ->
            if (keys.containsKey(provider)) {
                preferencesManager.setCustomAiApiKey(provider, keys[provider].orEmpty().trim())
            }
        }
        aiRepository?.clearProviderAuthCache()
        syncAiKeysState()
    }

    fun saveCustomApiKeys(geminiKey: String, openRouterKey: String) {
        saveCustomApiKeys(mapOf(AiProviderType.GEMINI to geminiKey, AiProviderType.OPENROUTER to openRouterKey))
    }

    fun clearCustomApiKeys() {
        preferencesManager.clearCustomAiApiKeys()
        aiRepository?.clearProviderAuthCache()
        syncAiKeysState()
    }

    private fun syncAiKeysState() {
        _uiState.update {
            it.copy(
                customGeminiApiKey = preferencesManager.customGeminiApiKey,
                customOpenRouterApiKey = preferencesManager.customOpenRouterApiKey,
                customOpenCodeApiKey = preferencesManager.customOpenCodeApiKey,
                customNvidiaApiKey = preferencesManager.customNvidiaApiKey,
                customAgentRouterApiKey = preferencesManager.customAgentRouterApiKey,
                providerKeySources = aiRepository?.getProviderKeySources().orEmpty()
            )
        }
    }

    fun connectGoogleDriveAccount(account: GoogleSignInAccount, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري ربط حساب Google والتحقق من النسخ الاحتياطية...") }
            val result = authRepository.signIn(account)
            if (result.isSuccess) {
                preferencesManager.hasPendingBackupRestoreCheck = true
                val checkResult = checkForExistingBackupUseCase(context)
                if (checkResult.isSuccess) {
                    val metadata = checkResult.getOrThrow()
                    if (metadata != null) {
                        driveSyncRepository.setBackupFoundToRestore(metadata)
                        // Do not trigger onSuccess yet, wait for user confirmation/skip.
                    } else {
                        // No backup found: first-time Google user, upload current local database
                        driveSyncRepository.uploadToAppData(context)
                        preferencesManager.hasPendingBackupRestoreCheck = false
                        _uiState.update { it.copy(connectedAccountEmail = account.email) }
                        onSuccess()
                    }
                } else {
                    preferencesManager.hasPendingBackupRestoreCheck = false
                    _uiState.update { it.copy(connectedAccountEmail = account.email) }
                    onSuccess()
                }
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "خطأ غير معروف"
                onFailure(err)
            }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun restoreBackup(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            _isRestoringBackup.value = true
            _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري استعادة البيانات من السحابة...") }
            val result = restoreFromDriveUseCase(context)
            _isRestoringBackup.value = false
            _uiState.update { it.copy(isSyncing = false) }
            if (result.isSuccess) {
                val restored = result.getOrThrow()
                if (restored) {
                    driveSyncRepository.setBackupFoundToRestore(null)
                    preferencesManager.hasPendingBackupRestoreCheck = false
                    _uiState.update { it.copy(connectedAccountEmail = preferencesManager.connectedEmail, backupRestoreStatus = "تم استعادة البيانات السحابية بنجاح!") }
                    onSuccess()
                } else {
                    _uiState.update { it.copy(backupRestoreStatus = "لا توجد نسخة احتياطية على هذا الحساب.") }
                    onFailure("لا توجد نسخة احتياطية سحابية محفوظة.")
                }
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "خطأ غير معروف"
                _uiState.update { it.copy(backupRestoreStatus = "فشلت الاستعادة: $err") }
                onFailure(err)
            }
        }
    }

    fun skipBackupRestore() {
        viewModelScope.launch {
            driveSyncRepository.setBackupFoundToRestore(null)
            preferencesManager.hasPendingBackupRestoreCheck = false
            _uiState.update { it.copy(connectedAccountEmail = preferencesManager.connectedEmail) }
        }
    }

    fun disconnectGoogleDrive(onFinished: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            authRepository.signOut(context)
            _uiState.update { it.copy(connectedAccountEmail = null) }
            _uiState.update { it.copy(isSyncing = false) }
            onFinished()
        }
    }

    fun saveBirthDate(birthDate: String) {
        viewModelScope.launch {
            authRepository.updateBirthDate(birthDate)
        }
    }

    fun triggerDriveSync(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري رفع النسخة الاحتياطية للسحابة...") }
            val result = driveSyncRepository.uploadToAppData(context)
            if (result.isSuccess) {
                _uiState.update { it.copy(backupRestoreStatus = "تمت المزامنة السحابية بنجاح!") }
                onSuccess()
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "خطأ غير معروف"
                _uiState.update { it.copy(backupRestoreStatus = "فشلت المزامنة: $err") }
                onFailure(err)
            }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun triggerDriveRestore(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري استعادة البيانات من السحابة...") }
            val result = driveSyncRepository.downloadFromAppData(context)
            if (result.isSuccess) {
                val hasBackup = result.getOrThrow()
                if (hasBackup) {
                    _uiState.update { it.copy(backupRestoreStatus = "تم استعادة البيانات السحابية بنجاح!") }
                    onSuccess()
                } else {
                    _uiState.update { it.copy(backupRestoreStatus = "لا توجد نسخة احتياطية على هذا الحساب.") }
                    onFailure("لا توجد نسخة احتياطية سحابية محفوظة.")
                }
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: "خطأ غير معروف"
                _uiState.update { it.copy(backupRestoreStatus = "فشلت الاستعادة: $err") }
                onFailure(err)
            }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun runBackup(onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري تحضير النسخة الاحتياطية...") }
        viewModelScope.launch {
            exportSettingsUseCase.backupLocalJson().fold(
                onSuccess = { dateString ->
                    _uiState.update {
                        it.copy(
                            lastBackupDate = dateString,
                            isSyncing = false,
                            backupRestoreStatus = "تم النسخ الاحتياطي بنجاح كملف JSON آمن!"
                        )
                    }
                    onSuccess(dateString)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isSyncing = false, backupRestoreStatus = "فشل النسخ الاحتياطي: ${e.localizedMessage}") }
                    onFailure(e.localizedMessage ?: "خطأ غير معروف")
                }
            )
        }
    }

    fun runRestore(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري قراءة ملف الاستعادة...") }
        viewModelScope.launch {
            restoreBackupUseCase.restoreLocalJson().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            backupRestoreStatus = "تم استعادة البيانات بالكامل بنجاح!"
                        )
                    }
                    onSuccess()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isSyncing = false, backupRestoreStatus = "فشلت الاستعادة: ${e.localizedMessage}") }
                    onFailure(e.localizedMessage ?: "خطأ غير معروف")
                }
            )
        }
    }

    fun resetAllData(onComplete: () -> Unit) {
        _uiState.update { it.copy(isSyncing = true, backupRestoreStatus = "جاري تهيئة قاعدة البيانات...") }
        viewModelScope.launch {
            resetAppDataUseCase().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            backupRestoreStatus = "تم مسح جميع البيانات وتهيئة التطبيق بنجاح!",
                            lastBackupDate = "غير متوفر"
                        )
                    }
                    onComplete()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isSyncing = false, backupRestoreStatus = "فشل تهيئة التطبيق: ${e.localizedMessage}") }
                }
            )
        }
    }

    fun saveDashboardCustomization(order: List<String>, visibility: Map<String, Boolean>) {
        preferencesManager.dashboardSectionsOrder = order.joinToString(",")
        visibility.forEach { (section, isVisible) ->
            preferencesManager.setSectionVisible(section, isVisible)
        }
        _uiState.update {
            it.copy(
                dashboardSectionsOrder = order,
                dashboardSectionsVisibility = visibility
            )
        }
    }

    fun restoreDefaultDashboardCustomization() {
        val defaultOrder = "split_cards,context_templates,templates,quick_actions,accounts,chart,budget,subscriptions,recent_transactions".split(",")
        val defaultVisibility = defaultOrder.associateWith { true }
        saveDashboardCustomization(defaultOrder, defaultVisibility)
    }

    /**
     * DEBUG ONLY — resets onboarding flags so the Onboarding flow replays on next launch.
     * Does NOT delete any user data (accounts, transactions, etc.).
     */
    fun resetOnboardingForDebug() {
        preferencesManager.isFirstLaunch = true
        preferencesManager.walletSetupCompleted = false
        preferencesManager.walletSetupSkipped = false
    }
}
