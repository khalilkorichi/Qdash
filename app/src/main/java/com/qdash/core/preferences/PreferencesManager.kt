package com.qdash.core.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.qdash.domain.ai.AiModelCatalog
import com.qdash.domain.ai.AiProviderType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

@Immutable
data class AppSecurityConfig(
    val isScreenPrivacyEnabled: Boolean = false,
    val isAppLockEnabled: Boolean = false,
    val isBiometricUnlockEnabled: Boolean = false
)

/**
 * PreferencesManager wraps all SharedPreferences files used by the application,
 * providing type-safe properties and encapsulating key names and files.
 * It also handles consolidation of duplicated keys (e.g. show_balance_total) and cross-file issues.
 */
class PreferencesManager(context: Context) {
    private val safeContext = context.applicationContext ?: context
    private val mainPrefs: SharedPreferences = safeContext.getSharedPreferences(MAIN_PREFS_NAME, Context.MODE_PRIVATE)
    private val dashboardPrefs: SharedPreferences by lazy(LazyThreadSafetyMode.PUBLICATION) {
        safeContext.getSharedPreferences("fintrack_prefs", Context.MODE_PRIVATE)
    }
    private val searchPrefs: SharedPreferences by lazy(LazyThreadSafetyMode.PUBLICATION) {
        safeContext.getSharedPreferences("fintrack_search_prefs", Context.MODE_PRIVATE)
    }

    enum class ThemeMode {
        LIGHT, DARK, SYSTEM
    }

    val cachedTheme = AtomicReference<ThemeMode>(ThemeMode.SYSTEM)
    private val _appearanceConfig: MutableStateFlow<AppearanceConfig>
    val appearanceConfig: StateFlow<AppearanceConfig>

    private val _securityConfig: MutableStateFlow<AppSecurityConfig>
    val securityConfig: StateFlow<AppSecurityConfig>

    private val _selectedAiModelFlow = MutableStateFlow(AiModelCatalog.DEFAULT_MODEL_ID)
    val selectedAiModelFlow: StateFlow<String> = _selectedAiModelFlow.asStateFlow()

    init {
        val initialMode = loadInitialThemeSync()
        _appearanceConfig = MutableStateFlow(loadAppearanceConfigSync(initialMode))
        appearanceConfig = _appearanceConfig.asStateFlow()
        _securityConfig = MutableStateFlow(
            AppSecurityConfig(
                isScreenPrivacyEnabled = mainPrefs.getBoolean("screen_privacy_enabled", false),
                isAppLockEnabled = !mainPrefs.getString("app_pin_hash", null).isNullOrBlank(),
                isBiometricUnlockEnabled = mainPrefs.getBoolean("biometric_unlock_enabled", false)
            )
        )
        securityConfig = _securityConfig.asStateFlow()
        _selectedAiModelFlow.value = readAndMigrateSelectedAiModel()
    }

    private fun readAndMigrateSelectedAiModel(): String {
        val raw = mainPrefs.getString("selected_ai_model", null)
        val migrated = AiModelCatalog.migrateLegacyModelId(raw)
        if (raw != null && raw != migrated) {
            mainPrefs.edit().putString("selected_ai_model", migrated).apply()
        }
        return migrated
    }

    private fun loadAppearanceConfigSync(fallbackMode: ThemeMode): AppearanceConfig {
        val raw = mainPrefs.getString(KEY_APPEARANCE_CONFIG, null)
        val parsed = if (raw != null) AppearanceConfig.fromJsonString(raw, fallbackMode) else null
        return (parsed ?: AppearanceConfig(themeMode = fallbackMode)).let { cfg ->
            // Keep themeMode aligned with the authoritative theme_mode key if no config existed yet
            if (raw == null) cfg.copy(themeMode = fallbackMode) else cfg
        }
    }

    fun updateAppearanceConfig(config: AppearanceConfig) {
        val editor = mainPrefs.edit()
            .putString(KEY_APPEARANCE_CONFIG, config.toJsonString())
            .putString("theme_mode", config.themeMode.name)
            .putBoolean("amoled_dark", config.amoledDark)
        when (config.themeMode) {
            ThemeMode.DARK -> editor.putBoolean("dark_mode_enabled", true)
            ThemeMode.LIGHT -> editor.putBoolean("dark_mode_enabled", false)
            ThemeMode.SYSTEM -> Unit
        }
        editor.apply()
        cachedTheme.set(config.themeMode)
        _appearanceConfig.value = config
    }

    fun exportAppearanceJson(): String = _appearanceConfig.value.toJsonString()

    fun importAppearanceJson(rawJson: String): Boolean {
        val parsed = AppearanceConfig.fromJsonString(rawJson, cachedTheme.get()) ?: return false
        updateAppearanceConfig(parsed)
        return true
    }

    fun resolveStartupBackgroundArgb(isDark: Boolean): Int {
        val cfg = _appearanceConfig.value
        return when {
            isDark && cfg.amoledDark -> 0xFF000000.toInt()
            isDark -> when (cfg.surfaceTint) {
                SurfaceTintStyle.WARM -> 0xFF0C0A09.toInt()
                SurfaceTintStyle.COOL -> 0xFF080C12.toInt()
                else -> 0xFF09090B.toInt()
            }
            else -> when (cfg.surfaceTint) {
                SurfaceTintStyle.WARM -> 0xFFFDFBF7.toInt()
                SurfaceTintStyle.COOL -> 0xFFF7FAFC.toInt()
                else -> 0xFFFBFBFA.toInt()
            }
        }
    }

    fun loadInitialThemeSync(): ThemeMode {
        val themeStr = mainPrefs.getString("theme_mode", null)
        val mode = if (themeStr != null) {
            try {
                ThemeMode.valueOf(themeStr)
            } catch (e: Exception) {
                ThemeMode.SYSTEM
            }
        } else {
            if (mainPrefs.contains("dark_mode_enabled")) {
                val isDark = mainPrefs.getBoolean("dark_mode_enabled", false)
                val migrated = if (isDark) ThemeMode.DARK else ThemeMode.LIGHT
                mainPrefs.edit().putString("theme_mode", migrated.name).apply()
                migrated
            } else {
                mainPrefs.edit().putString("theme_mode", ThemeMode.SYSTEM.name).apply()
                ThemeMode.SYSTEM
            }
        }
        cachedTheme.set(mode)
        return mode
    }

    private val _dashboardConfigUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val dashboardConfigUpdates: SharedFlow<Unit> = _dashboardConfigUpdates.asSharedFlow()

    fun notifyDashboardConfigChanged() {
        _dashboardConfigUpdates.tryEmit(Unit)
    }

    // A) kdach_prefs Keys

    var isFirstLaunch: Boolean
        get() = mainPrefs.getBoolean("is_first_launch", true)
        set(value) = mainPrefs.edit().putBoolean("is_first_launch", value).apply()

    var hideDecimalsEnabled: Boolean
        get() = mainPrefs.getBoolean("hide_decimals_enabled", false)
        set(value) = mainPrefs.edit().putBoolean("hide_decimals_enabled", value).apply()

    var screenPrivacyEnabled: Boolean
        get() = mainPrefs.getBoolean("screen_privacy_enabled", false)
        set(value) {
            mainPrefs.edit().putBoolean("screen_privacy_enabled", value).apply()
            _securityConfig.value = _securityConfig.value.copy(isScreenPrivacyEnabled = value)
        }

    var appPinHash: String?
        get() = mainPrefs.getString("app_pin_hash", null)
        set(value) {
            if (value.isNullOrBlank()) {
                mainPrefs.edit().remove("app_pin_hash").apply()
                _securityConfig.value = _securityConfig.value.copy(isAppLockEnabled = false)
            } else {
                mainPrefs.edit().putString("app_pin_hash", value).apply()
                _securityConfig.value = _securityConfig.value.copy(isAppLockEnabled = true)
            }
        }

    val isAppLockEnabled: Boolean
        get() = !appPinHash.isNullOrBlank()

    var biometricUnlockEnabled: Boolean
        get() = mainPrefs.getBoolean("biometric_unlock_enabled", false)
        set(value) {
            mainPrefs.edit().putBoolean("biometric_unlock_enabled", value).apply()
            _securityConfig.value = _securityConfig.value.copy(isBiometricUnlockEnabled = value)
        }

    fun verifyAppPin(pin: String): Boolean {
        val stored = appPinHash ?: return true
        return stored == hashAppPin(pin.filter { it.isDigit() })
    }

    var daretGroupsJson: String
        get() = mainPrefs.getString("daret_groups_json", "[]") ?: "[]"
        set(value) {
            mainPrefs.edit().putString("daret_groups_json", value).apply()
        }

    var lastBackupDate: String
        get() = mainPrefs.getString("last_backup_date", "غير متوفر") ?: "غير متوفر"
        set(value) = mainPrefs.edit().putString("last_backup_date", value).apply()

    var autoBackupEnabled: Boolean
        get() = mainPrefs.getBoolean("auto_backup_enabled", false)
        set(value) = mainPrefs.edit().putBoolean("auto_backup_enabled", value).apply()

    var backupFolderUri: String?
        get() = mainPrefs.getString("backup_folder_uri", null)
        set(value) = mainPrefs.edit().putString("backup_folder_uri", value).apply()

    var backupScheduleInterval: String
        get() = mainPrefs.getString("backup_schedule_interval", "none") ?: "none"
        set(value) = mainPrefs.edit().putString("backup_schedule_interval", value).apply()

    var keepMaxBackupsCount: Int
        get() = mainPrefs.getInt("keep_max_backups_count", 5)
        set(value) = mainPrefs.edit().putInt("keep_max_backups_count", value).apply()

    var connectedEmail: String?
        get() = mainPrefs.getString("connected_email", null)
        set(value) = mainPrefs.edit().putString("connected_email", value).apply()

    var darkModeEnabled: Boolean
        get() {
            val modeStr = mainPrefs.getString("theme_mode", null)
            val mode = if (modeStr != null) {
                try { ThemeMode.valueOf(modeStr) } catch(e: Exception) { ThemeMode.SYSTEM }
            } else {
                if (mainPrefs.contains("dark_mode_enabled")) {
                    if (mainPrefs.getBoolean("dark_mode_enabled", false)) ThemeMode.DARK else ThemeMode.LIGHT
                } else {
                    ThemeMode.SYSTEM
                }
            }
            return when (mode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> {
                    val uiMode = safeContext.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    uiMode == android.content.res.Configuration.UI_MODE_NIGHT_YES
                }
            }
        }
        set(value) {
            val newMode = if (value) ThemeMode.DARK else ThemeMode.LIGHT
            updateAppearanceConfig(_appearanceConfig.value.copy(themeMode = newMode))
        }

    var amountWordsEnabled: Boolean
        get() = mainPrefs.getBoolean("amount_words_enabled", true)
        set(value) = mainPrefs.edit().putBoolean("amount_words_enabled", value).apply()

    var selectedAiModel: String
        get() = readAndMigrateSelectedAiModel().also { _selectedAiModelFlow.value = it }
        set(value) {
            val normalized = AiModelCatalog.migrateLegacyModelId(value)
            mainPrefs.edit().putString("selected_ai_model", normalized).apply()
            _selectedAiModelFlow.value = normalized
        }

    // Persistent Notification Preferences
    var notifBillingReminder: Boolean
        get() = mainPrefs.getBoolean("notif_billing_reminder", true)
        set(value) = mainPrefs.edit().putBoolean("notif_billing_reminder", value).apply()

    var notifSalaryReminder: Boolean
        get() = mainPrefs.getBoolean("notif_salary_reminder", true)
        set(value) = mainPrefs.edit().putBoolean("notif_salary_reminder", value).apply()

    var notifBudgetAlert: Boolean
        get() = mainPrefs.getBoolean("notif_budget_alert", true)
        set(value) = mainPrefs.edit().putBoolean("notif_budget_alert", value).apply()

    var notifWeeklyReport: Boolean
        get() = mainPrefs.getBoolean("notif_weekly_report", false)
        set(value) = mainPrefs.edit().putBoolean("notif_weekly_report", value).apply()

    var notifGoalProgress: Boolean
        get() = mainPrefs.getBoolean("notif_goal_progress", true)
        set(value) = mainPrefs.edit().putBoolean("notif_goal_progress", value).apply()

    var notifSmartReminders: Boolean
        get() = mainPrefs.getBoolean("notif_smart_reminders", true)
        set(value) = mainPrefs.edit().putBoolean("notif_smart_reminders", value).apply()

    // Home AI Insights Cache (24h TTL to eliminate startup LLM storms)
    var cachedHomeAiInsightJson: String?
        get() = dashboardPrefs.getString("cached_home_ai_insight_json", null)
        set(value) = dashboardPrefs.edit().putString("cached_home_ai_insight_json", value).apply()

    var cachedHomeAiInsightTime: Long
        get() = dashboardPrefs.getLong("cached_home_ai_insight_time", 0L)
        set(value) = dashboardPrefs.edit().putLong("cached_home_ai_insight_time", value).apply()

    var cachedHomeAiSuggestionBucket: Int
        get() = dashboardPrefs.getInt("cached_home_ai_suggestion_bucket", -1)
        set(value) = dashboardPrefs.edit().putInt("cached_home_ai_suggestion_bucket", value).apply()

    // Optional User-Provided Custom AI API Keys (BYOK)
    var customGeminiApiKey: String
        get() = mainPrefs.getString("custom_gemini_api_key", "") ?: ""
        set(value) = mainPrefs.edit().putString("custom_gemini_api_key", value.trim()).apply()

    var customOpenRouterApiKey: String
        get() = mainPrefs.getString("custom_openrouter_api_key", "") ?: ""
        set(value) = mainPrefs.edit().putString("custom_openrouter_api_key", value.trim()).apply()

    var customOpenCodeApiKey: String
        get() = mainPrefs.getString("custom_opencode_api_key", "") ?: ""
        set(value) = mainPrefs.edit().putString("custom_opencode_api_key", value.trim()).apply()

    var customNvidiaApiKey: String
        get() = mainPrefs.getString("custom_nvidia_api_key", "") ?: ""
        set(value) = mainPrefs.edit().putString("custom_nvidia_api_key", value.trim()).apply()

    var customAgentRouterApiKey: String
        get() = mainPrefs.getString("custom_agentrouter_api_key", "") ?: ""
        set(value) = mainPrefs.edit().putString("custom_agentrouter_api_key", value.trim()).apply()

    fun getCustomAiApiKey(provider: AiProviderType): String = when (provider) {
        AiProviderType.GEMINI -> customGeminiApiKey
        AiProviderType.OPENROUTER -> customOpenRouterApiKey
        AiProviderType.OPENCODE -> customOpenCodeApiKey
        AiProviderType.NVIDIA -> customNvidiaApiKey
        AiProviderType.AGENTROUTER -> customAgentRouterApiKey
    }

    fun setCustomAiApiKey(provider: AiProviderType, value: String) {
        when (provider) {
            AiProviderType.GEMINI -> customGeminiApiKey = value
            AiProviderType.OPENROUTER -> customOpenRouterApiKey = value
            AiProviderType.OPENCODE -> customOpenCodeApiKey = value
            AiProviderType.NVIDIA -> customNvidiaApiKey = value
            AiProviderType.AGENTROUTER -> customAgentRouterApiKey = value
        }
    }

    fun clearCustomAiApiKeys() {
        mainPrefs.edit()
            .remove("custom_gemini_api_key")
            .remove("custom_openrouter_api_key")
            .remove("custom_opencode_api_key")
            .remove("custom_nvidia_api_key")
            .remove("custom_agentrouter_api_key")
            .apply()
    }

    var lastActiveAiSessionTitle: String
        get() = mainPrefs.getString("last_active_ai_session_title", "") ?: ""
        set(value) = mainPrefs.edit().putString("last_active_ai_session_title", value.trim()).apply()

    var voiceAutoContinue: Boolean
        get() = mainPrefs.getBoolean("voice_auto_continue", true)
        set(value) = mainPrefs.edit().putBoolean("voice_auto_continue", value).apply()

    var voiceName: String
        get() = mainPrefs.getString("voice_name", "Kore") ?: "Kore"
        set(value) = mainPrefs.edit().putString("voice_name", value.ifBlank { "Kore" }).apply()

    var voiceSpeed: Float
        get() = mainPrefs.getFloat("voice_speed", 1.0f).coerceIn(0.75f, 1.4f)
        set(value) = mainPrefs.edit().putFloat("voice_speed", value.coerceIn(0.75f, 1.4f)).apply()

    var voicePreferCloudHd: Boolean
        get() = mainPrefs.getBoolean("voice_prefer_cloud_hd", true)
        set(value) = mainPrefs.edit().putBoolean("voice_prefer_cloud_hd", value).apply()

    var voicePreferCloudStt: Boolean
        get() = mainPrefs.getBoolean("voice_prefer_cloud_stt", false)
        set(value) = mainPrefs.edit().putBoolean("voice_prefer_cloud_stt", value).apply()

    var voiceRecognitionMode: String
        get() = mainPrefs.getString("voice_recognition_mode", "") ?: ""
        set(value) = mainPrefs.edit().putString("voice_recognition_mode", value.trim()).apply()

    var voiceSmartReader: Boolean
        get() = mainPrefs.getBoolean("voice_smart_reader", true)
        set(value) = mainPrefs.edit().putBoolean("voice_smart_reader", value).apply()

    var voiceCurrencyMode: String
        get() = mainPrefs.getString("voice_currency_mode", "CENTIME") ?: "CENTIME"
        set(value) = mainPrefs.edit().putString("voice_currency_mode", value.ifBlank { "CENTIME" }).apply()

    var voiceDialectStyle: String
        get() = mainPrefs.getString("voice_dialect_style", "ALGERIAN_AUTO") ?: "ALGERIAN_AUTO"
        set(value) = mainPrefs.edit().putString("voice_dialect_style", value.ifBlank { "ALGERIAN_AUTO" }).apply()

    var notificationPermissionHandled: Boolean
        get() = mainPrefs.getBoolean("notification_permission_handled", false)
        set(value) = mainPrefs.edit().putBoolean("notification_permission_handled", value).apply()

    var notificationPermissionGranted: Boolean
        get() = mainPrefs.getBoolean("notification_permission_granted", false)
        set(value) = mainPrefs.edit().putBoolean("notification_permission_granted", value).apply()

    var walletSetupCompleted: Boolean
        get() = mainPrefs.getBoolean("wallet_setup_completed", false)
        set(value) = mainPrefs.edit().putBoolean("wallet_setup_completed", value).apply()

    var appLanguage: String
        get() = mainPrefs.getString("app_language", "ar") ?: "ar"
        set(value) = mainPrefs.edit().putString("app_language", value).apply()

    var useWesternNumerals: Boolean
        get() = mainPrefs.getBoolean("use_western_numerals", true)
        set(value) = mainPrefs.edit().putBoolean("use_western_numerals", value).apply()

    var useAlgerianMonths: Boolean
        get() = mainPrefs.getBoolean("use_algerian_months", true)
        set(value) = mainPrefs.edit().putBoolean("use_algerian_months", value).apply()

    var lastNotifiedUpdateVersion: String
        get() = mainPrefs.getString("last_notified_update_version", "") ?: ""
        set(value) = mainPrefs.edit().putString("last_notified_update_version", value).apply()

    var lastUpdateCheckTime: Long
        get() = mainPrefs.getLong("last_update_check_time", 0L)
        set(value) = mainPrefs.edit().putLong("last_update_check_time", value).apply()

    var lastPostalPlace: String
        get() = mainPrefs.getString("last_postal_place", "") ?: ""
        set(value) = mainPrefs.edit().putString("last_postal_place", value.trim()).apply()

    fun getShowBalanceAcc(accountId: Long): Boolean {
        return mainPrefs.getBoolean("show_balance_acc_$accountId", true)
    }

    fun setShowBalanceAcc(accountId: Long, visible: Boolean) {
        mainPrefs.edit().putBoolean("show_balance_acc_$accountId", visible).apply()
        notifyDashboardConfigChanged()
    }


    // B) fintrack_prefs Keys

    var walletSetupReminderDismissed: Boolean
        get() = dashboardPrefs.getBoolean("wallet_setup_reminder_dismissed", false)
        set(value) {
            dashboardPrefs.edit().putBoolean("wallet_setup_reminder_dismissed", value).apply()
            notifyDashboardConfigChanged()
        }

    var dashboardSectionsOrder: String
        get() = dashboardPrefs.getString("dashboard_sections_order", "split_cards,context_templates,templates,quick_actions,accounts,chart,budget,subscriptions,recent_transactions") ?: "split_cards,context_templates,templates,quick_actions,accounts,chart,budget,subscriptions,recent_transactions"
        set(value) {
            dashboardPrefs.edit().putString("dashboard_sections_order", value).apply()
            notifyDashboardConfigChanged()
        }

    fun isSectionVisible(section: String): Boolean {
        return dashboardPrefs.getBoolean("dashboard_show_$section", true)
    }

    fun setSectionVisible(section: String, visible: Boolean) {
        dashboardPrefs.edit().putBoolean("dashboard_show_$section", visible).apply()
        notifyDashboardConfigChanged()
    }

    /**
     * Atomically writes dashboard section order and all visibility flags in a single
     * SharedPreferences commit and emits only one config-update notification.
     */
    fun updateDashboardCustomization(order: List<String>, visibility: Map<String, Boolean>) {
        val editor = dashboardPrefs.edit()
        editor.putString("dashboard_sections_order", order.joinToString(","))
        visibility.forEach { (section, isVisible) ->
            editor.putBoolean("dashboard_show_$section", isVisible)
        }
        editor.apply()
        notifyDashboardConfigChanged()
    }

    var smartCategorySortEnabled: Boolean
        get() = dashboardPrefs.getBoolean("smart_category_sort_enabled", false)
        set(value) = dashboardPrefs.edit().putBoolean("smart_category_sort_enabled", value).apply()


    // C) fintrack_search_prefs Keys

    var recentSearches: String
        get() = searchPrefs.getString("recent_searches", "") ?: ""
        set(value) = searchPrefs.edit().putString("recent_searches", value).apply()


    // D) Consolidating show_balance_total to mainPrefs (kdach_prefs)
    var showBalanceTotal: Boolean
        get() {
            return if (mainPrefs.contains("show_balance_total")) {
                mainPrefs.getBoolean("show_balance_total", true)
            } else if (dashboardPrefs.contains("show_balance_total")) {
                val legacyVal = dashboardPrefs.getBoolean("show_balance_total", true)
                mainPrefs.edit().putBoolean("show_balance_total", legacyVal).apply()
                dashboardPrefs.edit().remove("show_balance_total").apply()
                legacyVal
            } else {
                true
            }
        }
        set(value) {
            mainPrefs.edit().putBoolean("show_balance_total", value).apply()
            if (dashboardPrefs.contains("show_balance_total")) {
                dashboardPrefs.edit().remove("show_balance_total").apply()
            }
            notifyDashboardConfigChanged()
        }

    // E) Consolidating wallet_setup_skipped to mainPrefs (kdach_prefs)
    var walletSetupSkipped: Boolean
        get() {
            return if (mainPrefs.contains("wallet_setup_skipped")) {
                mainPrefs.getBoolean("wallet_setup_skipped", false)
            } else if (dashboardPrefs.contains("wallet_setup_skipped")) {
                val legacyVal = dashboardPrefs.getBoolean("wallet_setup_skipped", false)
                mainPrefs.edit().putBoolean("wallet_setup_skipped", legacyVal).apply()
                dashboardPrefs.edit().remove("wallet_setup_skipped").apply()
                legacyVal
            } else {
                false
            }
        }
        set(value) {
            mainPrefs.edit().putBoolean("wallet_setup_skipped", value).apply()
            if (dashboardPrefs.contains("wallet_setup_skipped")) {
                dashboardPrefs.edit().remove("wallet_setup_skipped").apply()
            }
            notifyDashboardConfigChanged()
        }

    /**
     * Marks onboarding as fully complete by atomically setting both
     * [isFirstLaunch] = false and [walletSetupCompleted] = true.
     * This is the single canonical call for completing onboarding.
     */
    fun markOnboardingCompleted() {
        mainPrefs.edit()
            .putBoolean("is_first_launch", false)
            .putBoolean("wallet_setup_completed", true)
            .apply()
    }

    var lowBalanceLimit: Double
        get() {
            val exact = mainPrefs.getString("low_balance_limit_exact", null)?.toDoubleOrNull()
            return exact ?: mainPrefs.getFloat("low_balance_limit", 5000.0f).toDouble()
        }
        set(value) {
            mainPrefs.edit()
                .putString("low_balance_limit_exact", value.toString())
                .putFloat("low_balance_limit", value.toFloat())
                .apply()
        }

    var isGoogleLinked: Boolean
        get() = mainPrefs.getBoolean("is_google_linked", false)
        set(value) = mainPrefs.edit().putBoolean("is_google_linked", value).apply()

    var lastSyncTimestamp: Long
        get() = mainPrefs.getLong("last_sync_timestamp", 0L)
        set(value) = mainPrefs.edit().putLong("last_sync_timestamp", value).apply()

    var hasPendingBackupRestoreCheck: Boolean
        get() = mainPrefs.getBoolean("has_pending_backup_restore_check", false)
        set(value) = mainPrefs.edit().putBoolean("has_pending_backup_restore_check", value).apply()

    var guestBirthdate: String?
        get() = mainPrefs.getString("guest_birthdate", null)
        set(value) = mainPrefs.edit().putString("guest_birthdate", value).apply()

    fun clearAll() {
        mainPrefs.edit().clear().apply()
        dashboardPrefs.edit().clear().apply()
        searchPrefs.edit().clear().apply()
        cachedTheme.set(ThemeMode.SYSTEM)
        _selectedAiModelFlow.value = AiModelCatalog.DEFAULT_MODEL_ID
        _appearanceConfig.value = AppearanceConfig()
        _securityConfig.value = AppSecurityConfig()
    }

    companion object {
        const val MAIN_PREFS_NAME = "kdach_prefs"
        const val KEY_APPEARANCE_CONFIG = "appearance_config_json"

        fun readAppLanguage(context: Context): String {
            return context.getSharedPreferences(MAIN_PREFS_NAME, Context.MODE_PRIVATE)
                .getString("app_language", "ar")
                ?.ifBlank { "ar" }
                ?: "ar"
        }

        fun hashAppPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest("qdash_pin_salt_v1:$pin".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
