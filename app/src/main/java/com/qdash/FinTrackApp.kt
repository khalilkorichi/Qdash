package com.qdash

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingPeriodicWorkPolicy
import com.qdash.data.update.UpdateCheckWorker
import com.qdash.data.notification.FinancialAlertsWorker
import com.qdash.data.notification.SmartReminderSchedulerWorker
import java.util.concurrent.TimeUnit
import com.qdash.core.di.AppContainer
import com.qdash.core.di.AppContainerImpl
import com.qdash.core.utils.SystemNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FinTrackApp : Application() {
    lateinit var container: AppContainer
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: Context) {
        val lang = com.qdash.core.preferences.PreferencesManager.readAppLanguage(base)
        val locale = java.util.Locale.forLanguageTag(lang)
        java.util.Locale.setDefault(locale)
        val config = android.content.res.Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainerImpl(this)
        val pm = container.preferencesManager
        com.qdash.core.utils.FormatterUtils.hideDecimals = pm.hideDecimalsEnabled
        com.qdash.core.utils.FormatterUtils.useWesternNumerals = pm.useWesternNumerals
        com.qdash.core.utils.FormatterUtils.useAlgerianMonths = pm.useAlgerianMonths
        SystemNotificationHelper.createNotificationChannel(this)
        appScope.launch {
            schedulePeriodicUpdateChecks()
            schedulePeriodicFinancialAlerts()
            schedulePeriodicSmartReminders()
            schedulePeriodicDriveSync()
            scheduleOfficialRatesRefresh()
            scheduleParallelRatesRefresh()
        }
    }

    private fun scheduleParallelRatesRefresh() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val parallelRatesRequest = PeriodicWorkRequestBuilder<com.qdash.data.worker.RefreshParallelRatesWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "PeriodicParallelExchangeRateRefresh",
                ExistingPeriodicWorkPolicy.KEEP,
                parallelRatesRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "RefreshParallelRatesWorker scheduling failed, this is normal in tests.", e)
        }
    }

    private fun schedulePeriodicDriveSync() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val driveSyncRequest = PeriodicWorkRequestBuilder<com.qdash.data.worker.SyncToDriveWorker>(6, java.util.concurrent.TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "PeriodicDriveSync",
                ExistingPeriodicWorkPolicy.KEEP,
                driveSyncRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "SyncToDriveWorker scheduling failed, this is normal in tests.", e)
        }
    }

    private fun schedulePeriodicUpdateChecks() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val updateCheckRequest = PeriodicWorkRequestBuilder<UpdateCheckWorker>(4, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "PeriodicUpdateCheck",
                ExistingPeriodicWorkPolicy.UPDATE,
                updateCheckRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "WorkManager initialization/scheduling failed, this is normal in tests.", e)
        }
    }

    private fun schedulePeriodicFinancialAlerts() {
        try {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val financialAlertsRequest = PeriodicWorkRequestBuilder<FinancialAlertsWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "PeriodicFinancialAlerts",
                ExistingPeriodicWorkPolicy.KEEP,
                financialAlertsRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "FinancialAlertsWorker scheduling failed, this is normal in tests.", e)
        }
    }

    private fun schedulePeriodicSmartReminders() {
        try {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val schedulerRequest = PeriodicWorkRequestBuilder<SmartReminderSchedulerWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "SmartReminderScheduler",
                ExistingPeriodicWorkPolicy.KEEP,
                schedulerRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "SmartReminderSchedulerWorker scheduling failed, this is normal in tests.", e)
        }
    }

    private fun scheduleOfficialRatesRefresh() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val ratesRequest = PeriodicWorkRequestBuilder<com.qdash.data.worker.RefreshOfficialRatesWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "PeriodicExchangeRateRefresh",
                ExistingPeriodicWorkPolicy.KEEP,
                ratesRequest
            )
        } catch (e: Exception) {
            android.util.Log.w("FinTrackApp", "RefreshOfficialRatesWorker scheduling failed, this is normal in tests.", e)
        }
    }
}
