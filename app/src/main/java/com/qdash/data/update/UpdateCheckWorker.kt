package com.qdash.data.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.qdash.BuildConfig
import com.qdash.FinTrackApp
import com.qdash.core.utils.SystemNotificationHelper
import com.qdash.domain.model.AppNotification
import com.qdash.domain.model.NotificationType

class UpdateCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (runAttemptCount >= 3) return Result.failure()
        val app = applicationContext as? FinTrackApp ?: return Result.failure()
        val container = app.container
        val updateRepository = container.updateRepository
        val notificationRepository = container.notificationRepository
        val prefs = container.preferencesManager

        try {
            val result = updateRepository.checkForUpdates()
            if (result.isSuccess) {
                val updateInfo = result.getOrThrow()
                prefs.lastUpdateCheckTime = System.currentTimeMillis()

                val isNewer = UpdateIntegrityHelper.isUpdateNewer(
                    localVersionCode = BuildConfig.VERSION_CODE,
                    localVersionName = BuildConfig.VERSION_NAME,
                    localIdentity = BuildConfig.UPDATE_IDENTITY,
                    remoteVersionCode = updateInfo.versionCode,
                    remoteVersionName = updateInfo.versionName,
                    remoteIdentity = updateInfo.updateIdentity
                )

                if (updateInfo.hasUpdate && isNewer && prefs.lastNotifiedUpdateVersion != updateInfo.versionName) {
                    prefs.lastNotifiedUpdateVersion = updateInfo.versionName
                    val notification = AppNotification(
                        title = "تحديث جديد متوفر! 🎉",
                        message = "إصدار جديد من التطبيق (${updateInfo.versionName}) متوفر الآن للتحميل.",
                        type = NotificationType.APP_UPDATE,
                        deepLinkRoute = com.qdash.presentation.navigation.Screen.Updates.route
                    )
                    val insertedId = notificationRepository.insertNotification(notification)
                    SystemNotificationHelper.showNotification(
                        applicationContext,
                        notification.copy(id = insertedId)
                    )
                }
                return Result.success()
            } else {
                return if (runAttemptCount >= 3) Result.failure() else Result.retry()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}
