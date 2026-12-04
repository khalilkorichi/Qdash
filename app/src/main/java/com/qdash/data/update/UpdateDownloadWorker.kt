package com.qdash.data.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.qdash.BuildConfig
import com.qdash.MainActivity
import com.qdash.R
import com.qdash.core.utils.FormatterUtils
import com.qdash.domain.model.UpdateInfo
import com.qdash.domain.model.DownloadState
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.LinkedList
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class UpdateDownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val CHANNEL_ID = "kdach_downloads"
        const val NOTIFICATION_ID = 8827
        
        // Thread-safe map to store paused state per APK URL
        private val pausedUrls = ConcurrentHashMap<String, Boolean>()

        fun setPaused(url: String, paused: Boolean) {
            pausedUrls[url] = paused
            Log.d("UpdateDownloadWorker", "Set paused for URL: $url to $paused")
        }

        fun isPaused(url: String): Boolean {
            return pausedUrls[url] == true
        }

        fun clearPaused(url: String) {
            pausedUrls.remove(url)
        }
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private sealed class StreamDownloadOutcome {
        object Completed : StreamDownloadOutcome()
        object Paused : StreamDownloadOutcome()
        object Stopped : StreamDownloadOutcome()
        object RangeInvalid : StreamDownloadOutcome()
        data class HttpError(val code: Int) : StreamDownloadOutcome()
    }

    override suspend fun doWork(): Result {
        if (runAttemptCount >= 3) return Result.failure()

        val apkUrl = inputData.getString("apkUrl") ?: return Result.failure()
        val rawSha = inputData.getString("apkSha256")
        val apkSha256 = UpdateIntegrityHelper.normalizeSha256(rawSha)
        val versionName = inputData.getString("versionName") ?: "1.0.0"
        val apkSize = inputData.getLong("apkSize", 0L)
        val infoJson = inputData.getString("infoJson") ?: ""

        createNotificationChannel()

        val info = getUpdateInfoFromJson(infoJson, apkUrl, apkSize, apkSha256.orEmpty(), versionName)
        if (apkSha256 == null) {
            val errMsg = ApkVerificationResult.MalformedExpectedHash.toArabicMessage()
            showFailureNotification(errMsg)
            updateRepositoryState(DownloadState.Error(errMsg, info))
            return Result.failure(workDataOf("errorMessage" to errMsg))
        }

        val app = context.applicationContext as? com.qdash.FinTrackApp
        val repository = app?.container?.updateRepository as? UpdateRepositoryImpl
        if (repository == null) {
            val errMsg = "خطأ غير متوقع في تهيئة نظام التحديث."
            showFailureNotification(errMsg)
            updateRepositoryState(DownloadState.Error(errMsg, info))
            return Result.failure(workDataOf("errorMessage" to errMsg))
        }

        Log.d("UpdateDownloadWorker", "Starting resilient download for v$versionName (sha=${apkSha256.take(12)}..., size=$apkSize)")
        clearPaused(apkUrl)

        // 0. Fast-path: already saved and verified APK
        val existingSavedApk = File(File(context.filesDir, "updates"), "Qdash-v$versionName.apk")
        if (existingSavedApk.exists() && repository.verifyApkIntegrity(existingSavedApk, apkSha256).isValid) {
            UpdateIntegrityHelper.cleanupStaleTempFiles(context.cacheDir)
            showSuccessNotification(existingSavedApk, versionName)
            updateRepositoryState(DownloadState.Success(existingSavedApk, info))
            return Result.success()
        }

        // 1. Per-hash isolated temp file + clean up legacy & stale .part files
        val partFileName = UpdateIntegrityHelper.tempPartFileName(apkSha256, versionName)
        UpdateIntegrityHelper.cleanupStaleTempFiles(context.cacheDir, keepFileName = partFileName)
        val tempFile = File(context.cacheDir, partFileName)

        var startBytes = if (tempFile.exists()) tempFile.length() else 0L

        // If partial file exceeds declared size, discard immediately and start fresh
        if (apkSize > 0L && startBytes > apkSize) {
            tempFile.delete()
            startBytes = 0L
        }

        // If partial file matches declared size, verify before downloading again;
        // if invalid, delete AND explicitly reset startBytes = 0L (fixes HTTP 416 / Franken-APK bug!)
        if (apkSize > 0L && startBytes == apkSize) {
            if (repository.verifyApkIntegrity(tempFile, apkSha256).isValid) {
                val savedFile = repository.saveDownloadedApk(tempFile, versionName)
                showSuccessNotification(savedFile, versionName)
                updateRepositoryState(DownloadState.Success(savedFile, info))
                return Result.success()
            } else {
                tempFile.delete()
                startBytes = 0L
            }
        }

        val initialPercent = if (apkSize > 0L) (startBytes * 100 / apkSize).toInt().coerceIn(0, 100) else 0
        updateRepositoryState(DownloadState.Downloading(initialPercent, "", "", info))

        // Build resilient attempt queue:
        //  Attempt 1: Primary URL (resumable if startBytes > 0)
        //  Attempt 2: Primary URL with cache-buster (clean full download from byte 0)
        //  Attempt 3: GitHub Releases direct asset URL (clean full download from byte 0)
        val fallbackReleaseUrl = UpdateIntegrityHelper.buildFallbackReleaseApkUrl(versionName)
        val attempts = buildList {
            add(Triple(apkUrl, startBytes > 0L, "المصدر الأساسي"))
            add(Triple(UpdateIntegrityHelper.appendCacheBuster(apkUrl), false, "إعادة تحميل نظيفة"))
            if (!apkUrl.startsWith(fallbackReleaseUrl, ignoreCase = true)) {
                add(Triple(fallbackReleaseUrl, false, "خادم GitHub Releases الاحتياطي"))
            }
        }

        var lastErrorMsg = "فشل تحميل ملف التحديث."
        try {
            setForeground(createForegroundInfo(initialPercent, "جاري البدء...", "جاري الحساب...", false, infoJson, apkUrl, apkSize, apkSha256, versionName))

            for ((attemptIdx, attempt) in attempts.withIndex()) {
                val (targetUrl, allowResume, sourceLabel) = attempt
                val resumeFrom = if (allowResume && tempFile.exists()) tempFile.length() else {
                    if (tempFile.exists()) tempFile.delete()
                    0L
                }

                Log.d("UpdateDownloadWorker", "Attempt ${attemptIdx + 1}/${attempts.size} [$sourceLabel]: $targetUrl (resumeFrom=$resumeFrom)")
                val outcome = try {
                    streamDownloadToFile(
                        url = targetUrl,
                        originalApkUrl = apkUrl,
                        tempFile = tempFile,
                        startBytes = resumeFrom,
                        declaredApkSize = apkSize,
                        info = info,
                        infoJson = infoJson,
                        apkSha256 = apkSha256,
                        versionName = versionName
                    )
                } catch (io: IOException) {
                    Log.w("UpdateDownloadWorker", "Network error on attempt ${attemptIdx + 1}: ${io.localizedMessage}")
                    lastErrorMsg = "انقطع الاتصال أثناء التحميل: ${io.localizedMessage ?: "خطأ شبكة"}"
                    if (tempFile.exists() && !allowResume) tempFile.delete()
                    continue
                }

                when (outcome) {
                    is StreamDownloadOutcome.Paused -> return Result.success()
                    is StreamDownloadOutcome.Stopped -> return Result.failure()
                    is StreamDownloadOutcome.RangeInvalid -> {
                        Log.w("UpdateDownloadWorker", "HTTP 416 on attempt ${attemptIdx + 1}; deleting partial file and retrying clean.")
                        tempFile.delete()
                        lastErrorMsg = "تمت إعادة ضبط التحميل الجزئي تلقائياً."
                        continue
                    }
                    is StreamDownloadOutcome.HttpError -> {
                        Log.w("UpdateDownloadWorker", "HTTP ${outcome.code} on attempt ${attemptIdx + 1} ($sourceLabel)")
                        lastErrorMsg = "تعذّر جلب الملف من الخادم (رمز ${outcome.code})."
                        tempFile.delete()
                        continue
                    }
                    is StreamDownloadOutcome.Completed -> {
                        setForeground(createForegroundInfo(100, "جاري التحقق...", "لحظات...", false, infoJson, apkUrl, apkSize, apkSha256, versionName))
                        val verification = repository.verifyApkIntegrity(tempFile, apkSha256)
                        if (verification.isValid) {
                            val savedFile = repository.saveDownloadedApk(tempFile, versionName)
                            showSuccessNotification(savedFile, versionName)
                            updateRepositoryState(DownloadState.Success(savedFile, info))
                            return Result.success()
                        } else {
                            Log.w("UpdateDownloadWorker", "Verification failed on attempt ${attemptIdx + 1} ($sourceLabel): $verification")
                            lastErrorMsg = verification.toArabicMessage()
                            tempFile.delete()
                            // Continue to clean retry / GitHub Releases fallback!
                        }
                    }
                }
            }

            showFailureNotification(lastErrorMsg)
            updateRepositoryState(DownloadState.Error(lastErrorMsg, info))
            return Result.failure(workDataOf("errorMessage" to lastErrorMsg))
        } catch (e: Exception) {
            Log.e("UpdateDownloadWorker", "Unexpected error downloading update", e)
            val errMsg = e.localizedMessage ?: "فشل تحميل ملف التحديث"
            showFailureNotification(errMsg)
            updateRepositoryState(DownloadState.Error(errMsg, info))
            return Result.failure(workDataOf("errorMessage" to errMsg))
        }
    }

    private suspend fun streamDownloadToFile(
        url: String,
        originalApkUrl: String,
        tempFile: File,
        startBytes: Long,
        declaredApkSize: Long,
        info: UpdateInfo,
        infoJson: String,
        apkSha256: String,
        versionName: String
    ): StreamDownloadOutcome {
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache, no-store")
            .header("Accept-Encoding", "identity")
        if (startBytes > 0L) {
            requestBuilder.addHeader("Range", "bytes=$startBytes-")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 416) {
                return StreamDownloadOutcome.RangeInvalid
            }
            if (!response.isSuccessful) {
                return StreamDownloadOutcome.HttpError(response.code)
            }

            val body = response.body ?: throw IOException("استجابة فارغة من الخادم")
            val isAppend = startBytes > 0L && response.code == 206
            if (!isAppend && tempFile.exists()) {
                tempFile.delete()
            }

            val remainingLength = body.contentLength()
            val totalLength = when {
                remainingLength > 0L && isAppend -> remainingLength + startBytes
                remainingLength > 0L -> remainingLength
                declaredApkSize > 0L -> declaredApkSize
                else -> -1L
            }

            body.byteStream().use { input ->
                FileOutputStream(tempFile, isAppend).use { output ->
                    val buffer = ByteArray(16384)
                    var bytesRead: Int
                    var totalBytesRead = 0L

                    var lastEmittedTime = System.currentTimeMillis()
                    var lastEmittedBytes = 0L
                    val speedWindow = LinkedList<Long>()

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        if (isPaused(originalApkUrl)) {
                            Log.d("UpdateDownloadWorker", "Download paused by user request")
                            val currentTotalRead = totalBytesRead + (if (isAppend) startBytes else 0L)
                            val percentage = if (totalLength > 0L) ((currentTotalRead * 100) / totalLength).toInt().coerceIn(0, 100) else 0
                            showPausedNotification(percentage, infoJson, originalApkUrl, declaredApkSize, apkSha256, versionName)
                            updateRepositoryState(DownloadState.Paused(percentage, info))
                            return StreamDownloadOutcome.Paused
                        }

                        if (isStopped) {
                            Log.d("UpdateDownloadWorker", "Download stopped/cancelled")
                            return StreamDownloadOutcome.Stopped
                        }

                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead

                        val now = System.currentTimeMillis()
                        val timeDelta = now - lastEmittedTime

                        if (timeDelta >= 800L) {
                            val byteDelta = totalBytesRead - lastEmittedBytes
                            val speedBytesPerSec = (byteDelta * 1000L) / timeDelta.coerceAtLeast(1L)

                            if (speedWindow.size >= 5) {
                                speedWindow.removeFirst()
                            }
                            speedWindow.add(speedBytesPerSec)
                            val avgSpeed = speedWindow.average().toLong()

                            val currentTotalRead = totalBytesRead + (if (isAppend) startBytes else 0L)
                            val progressPercent = if (totalLength > 0L) {
                                ((currentTotalRead * 100) / totalLength).toInt().coerceIn(0, 99)
                            } else 0

                            val speedStr = formatSpeed(avgSpeed)
                            val remainingBytes = (totalLength - currentTotalRead).coerceAtLeast(0L)
                            val etaStr = formatEta(remainingBytes, avgSpeed)

                            setForeground(createForegroundInfo(progressPercent, speedStr, etaStr, false, infoJson, originalApkUrl, declaredApkSize, apkSha256, versionName))
                            setProgress(workDataOf(
                                "progress" to progressPercent,
                                "speed" to speedStr,
                                "eta" to etaStr,
                                "isPaused" to false
                            ))

                            updateRepositoryState(DownloadState.Downloading(progressPercent, speedStr, etaStr, info))

                            lastEmittedTime = now
                            lastEmittedBytes = totalBytesRead
                        }
                    }
                    output.flush()
                }
            }
        }
        return StreamDownloadOutcome.Completed
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "تحديثات التطبيق",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إشعارات تحميل وتثبيت تحديثات التطبيق"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        progress: Int,
        speed: String,
        eta: String,
        isPaused: Boolean,
        infoJson: String,
        apkUrl: String,
        apkSize: Long,
        apkSha256: String,
        versionName: String
    ): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Construct Custom RemoteViews
        val remoteViews = RemoteViews(context.packageName, R.layout.notification_download)
        
        remoteViews.setViewVisibility(R.id.notification_btn_install, android.view.View.GONE)
        remoteViews.setViewVisibility(R.id.notification_btn_pause, android.view.View.VISIBLE)
        remoteViews.setViewVisibility(R.id.notification_btn_cancel, android.view.View.VISIBLE)
        
        val titleText = if (isPaused) "تم إيقاف تحميل التحديث مؤقتاً" else "جاري تحميل التحديث (v$versionName)..."
        remoteViews.setTextViewText(R.id.notification_title, titleText)
        
        val arabicProgress = FormatterUtils.convertNumerals("$progress%")
        remoteViews.setTextViewText(R.id.notification_progress_text, arabicProgress)
        remoteViews.setProgressBar(R.id.notification_progress_bar, 100, progress, false)
        
        val infoText = if (isPaused) {
            "تم الإيقاف مؤقتاً عند $arabicProgress"
        } else {
            "السرعة: $speed • المتبقي: $eta"
        }
        remoteViews.setTextViewText(R.id.notification_info, infoText)

        // Action Buttons Setup
        val actionAction = if (isPaused) NotificationActionReceiver.ACTION_RESUME else NotificationActionReceiver.ACTION_PAUSE
        val actionText = if (isPaused) "استئناف" else "إيقاف مؤقت"

        val actionIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = actionAction
            putExtra(NotificationActionReceiver.EXTRA_UPDATE_INFO, infoJson)
        }
        val pendingAction = PendingIntent.getBroadcast(
            context,
            1,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        remoteViews.setTextViewText(R.id.notification_btn_pause, actionText)
        remoteViews.setOnClickPendingIntent(R.id.notification_btn_pause, pendingAction)

        val cancelIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_CANCEL
            putExtra(NotificationActionReceiver.EXTRA_UPDATE_INFO, infoJson)
        }
        val pendingCancel = PendingIntent.getBroadcast(
            context,
            2,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        remoteViews.setOnClickPendingIntent(R.id.notification_btn_cancel, pendingCancel)

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setCustomContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(pendingIntent)
            .setOngoing(!isPaused)
            .setAutoCancel(false)
            .build()
    }

    private fun createForegroundInfo(
        progress: Int,
        speed: String,
        eta: String,
        isPaused: Boolean,
        infoJson: String,
        apkUrl: String,
        apkSize: Long,
        apkSha256: String,
        versionName: String
    ): ForegroundInfo {
        val notification = buildNotification(progress, speed, eta, isPaused, infoJson, apkUrl, apkSize, apkSha256, versionName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID, 
                notification, 
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun showPausedNotification(
        progress: Int,
        infoJson: String,
        apkUrl: String,
        apkSize: Long,
        apkSha256: String,
        versionName: String
    ) {
        val notification = buildNotification(progress, "", "", true, infoJson, apkUrl, apkSize, apkSha256, versionName)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun showSuccessNotification(file: File, versionName: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        
        // Direct install intent
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pendingInstall = PendingIntent.getActivity(
            context,
            10,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Construct Custom RemoteViews for completed/success state
        val remoteViews = RemoteViews(context.packageName, R.layout.notification_download)
        
        remoteViews.setTextViewText(R.id.notification_title, "اكتمل تحميل التحديث 🎉")
        
        val arabicProgress = FormatterUtils.convertNumerals("100%")
        remoteViews.setTextViewText(R.id.notification_progress_text, arabicProgress)
        remoteViews.setProgressBar(R.id.notification_progress_bar, 100, 100, false)
        
        remoteViews.setTextViewText(R.id.notification_info, "الإصدار v$versionName جاهز للتثبيت الآن.")
        
        // Configure button visibilities
        remoteViews.setViewVisibility(R.id.notification_btn_pause, android.view.View.GONE)
        remoteViews.setViewVisibility(R.id.notification_btn_cancel, android.view.View.GONE)
        remoteViews.setViewVisibility(R.id.notification_btn_install, android.view.View.VISIBLE)
        
        // Bind installation trigger to the "Install Now" button
        remoteViews.setOnClickPendingIntent(R.id.notification_btn_install, pendingInstall)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setCustomContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(pendingInstall)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun showFailureNotification(errorMessage: String) {
        val retryIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingRetry = PendingIntent.getActivity(
            context,
            20,
            retryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("فشل تحميل التحديث")
            .setContentText(errorMessage)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingRetry)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        val locale = Locale("ar")
        val formatted = when {
            bytesPerSec >= 1024 * 1024 -> String.format(locale, "%.2f م.ب/ث", bytesPerSec.toDouble() / (1024 * 1024))
            bytesPerSec >= 1024 -> String.format(locale, "%.1f ك.ب/ث", bytesPerSec.toDouble() / 1024)
            else -> String.format(locale, "%d ب/ث", bytesPerSec)
        }
        return FormatterUtils.convertNumerals(formatted)
    }

    private fun formatEta(remainingBytes: Long, bytesPerSec: Long): String {
        if (bytesPerSec <= 0 || remainingBytes <= 0) return FormatterUtils.convertNumerals("حساب...")
        
        val totalSeconds = remainingBytes / bytesPerSec
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        val formatted = when {
            hours > 0 -> "${hours}س و ${minutes}د"
            minutes > 0 -> "${minutes}د و ${seconds}ث"
            else -> "${seconds}ثانية"
        }
        return FormatterUtils.convertNumerals(formatted)
    }

    private fun updateRepositoryState(state: DownloadState) {
        val app = context.applicationContext as? com.qdash.FinTrackApp
        val repository = app?.container?.updateRepository as? UpdateRepositoryImpl
        repository?.setDownloadState(state)
    }

    private fun getUpdateInfoFromJson(
        infoJson: String,
        apkUrl: String,
        apkSize: Long,
        apkSha256: String,
        versionName: String
    ): UpdateInfo {
        if (infoJson.isNotBlank()) {
            try {
                val moshi = com.squareup.moshi.Moshi.Builder()
                    .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .build()
                val adapter = moshi.adapter(UpdateInfo::class.java)
                return adapter.fromJson(infoJson) ?: createFallbackInfo(apkUrl, apkSize, apkSha256, versionName)
            } catch (e: Exception) {
                // fallback
            }
        }
        return createFallbackInfo(apkUrl, apkSize, apkSha256, versionName)
    }

    private fun createFallbackInfo(
        apkUrl: String,
        apkSize: Long,
        apkSha256: String,
        versionName: String
    ): UpdateInfo {
        return UpdateInfo(
            hasUpdate = true,
            versionCode = 1,
            versionName = versionName,
            updateIdentity = System.currentTimeMillis(),
            apkUrl = apkUrl,
            apkSize = apkSize,
            apkSha256 = apkSha256,
            mandatory = false,
            releaseNotes = null
        )
    }
}
