package com.qdash.data.update

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.qdash.BuildConfig
import com.qdash.data.backup.BackupManager
import com.qdash.domain.model.CheckingStep
import com.qdash.domain.model.DownloadState
import com.qdash.domain.model.UpdateInfo
import com.qdash.domain.repository.UpdateRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class UpdateRepositoryImpl(
    private val context: Context,
    private val backupManager: BackupManager
) : UpdateRepository {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val updateInfoAdapter by lazy { moshi.adapter(UpdateInfo::class.java) }

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    override val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    fun setDownloadState(state: DownloadState) {
        _downloadState.value = state
        if (state is DownloadState.Success || state is DownloadState.Error || state is DownloadState.Idle) {
            saveActiveUpdateInfo(null)
        }
    }

    private fun getSavedActiveUpdateInfo(): UpdateInfo? {
        val json = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_UPDATE_INFO, null) ?: return null
        return try {
            updateInfoAdapter.fromJson(json)
        } catch (e: Exception) {
            null
        }
    }

    private fun saveActiveUpdateInfo(info: UpdateInfo?) {
        val prefs = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
        if (info == null) {
            prefs.edit().remove(KEY_ACTIVE_UPDATE_INFO).apply()
        } else {
            try {
                prefs.edit().putString(KEY_ACTIVE_UPDATE_INFO, updateInfoAdapter.toJson(info)).apply()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    override fun getCachedPendingUpdate(): UpdateInfo? {
        val prefs = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_PENDING_UPDATE_INFO, null) ?: return null
        val cached = try {
            updateInfoAdapter.fromJson(json)
        } catch (e: Exception) {
            prefs.edit().remove(KEY_PENDING_UPDATE_INFO).remove(KEY_PENDING_UPDATE_CACHED_AT).apply()
            return null
        } ?: return null

        val normalizedSha = UpdateIntegrityHelper.normalizeSha256(cached.apkSha256)
        val isStillNewer = cached.hasUpdate &&
            normalizedSha != null &&
            UpdateIntegrityHelper.isUpdateNewer(
                localVersionCode = BuildConfig.VERSION_CODE,
                localVersionName = BuildConfig.VERSION_NAME,
                localIdentity = BuildConfig.UPDATE_IDENTITY,
                remoteVersionCode = cached.versionCode,
                remoteVersionName = cached.versionName,
                remoteIdentity = cached.updateIdentity
            )
        if (!isStillNewer) {
            prefs.edit().remove(KEY_PENDING_UPDATE_INFO).remove(KEY_PENDING_UPDATE_CACHED_AT).apply()
            return null
        }
        return cached.copy(apkSha256 = normalizedSha)
    }

    private fun getCachedPendingUpdateAgeMs(nowMs: Long = System.currentTimeMillis()): Long? {
        val savedAt = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_PENDING_UPDATE_CACHED_AT, 0L)
        return if (savedAt in 1L..nowMs) nowMs - savedAt else null
    }

    private fun saveCachedPendingUpdate(info: UpdateInfo?) {
        val prefs = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
        if (info == null || !info.hasUpdate) {
            prefs.edit().remove(KEY_PENDING_UPDATE_INFO).remove(KEY_PENDING_UPDATE_CACHED_AT).apply()
            return
        }
        try {
            prefs.edit()
                .putString(KEY_PENDING_UPDATE_INFO, updateInfoAdapter.toJson(info))
                .putLong(KEY_PENDING_UPDATE_CACHED_AT, System.currentTimeMillis())
                .remove(KEY_LATEST_RELEASE_ETAG)
                .apply()
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun getStoredNoUpdateEtag(localVersionCode: Int): String? {
        val stored = context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LATEST_RELEASE_ETAG, null) ?: return null
        val prefix = "$localVersionCode:"
        return stored.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.takeIf { it.isNotBlank() }
    }

    private fun saveNoUpdateEtag(localVersionCode: Int, etag: String?) {
        val cleaned = etag?.trim()?.takeIf { it.isNotBlank() } ?: return
        context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LATEST_RELEASE_ETAG, "$localVersionCode:$cleaned")
            .apply()
    }

    init {
        val wm = try {
            WorkManager.getInstance(context)
        } catch (e: Exception) {
            null
        }
        if (wm != null) {
            val workInfoFlow = wm.getWorkInfosForUniqueWorkFlow("apk_download")
            CoroutineScope(Dispatchers.IO).launch {
                workInfoFlow.collect { workInfos ->
                    val workInfo = workInfos.firstOrNull() ?: return@collect
                    val state = workInfo.state
                    val progressData = workInfo.progress
                    
                    val progress = progressData.getInt("progress", -1)
                    val speed = progressData.getString("speed") ?: ""
                    val eta = progressData.getString("eta") ?: ""
                    
                    val activeInfo = getSavedActiveUpdateInfo()
                    if (activeInfo != null) {
                        val current = _downloadState.value
                        when (state) {
                            androidx.work.WorkInfo.State.RUNNING -> {
                                if (current !is DownloadState.Success && current !is DownloadState.Error) {
                                    val currentProg = if (progress >= 0) progress else {
                                        (current as? DownloadState.Downloading)?.progress ?: 0
                                    }
                                    _downloadState.value = DownloadState.Downloading(currentProg, speed, eta, activeInfo)
                                }
                            }
                            androidx.work.WorkInfo.State.FAILED -> {
                                if (current !is DownloadState.Error && current !is DownloadState.Success) {
                                    val workerErr = workInfo.outputData.getString("errorMessage")
                                    _downloadState.value = DownloadState.Error(
                                        workerErr?.takeIf { it.isNotBlank() } ?: "فشل تحميل ملف التحديث.",
                                        activeInfo
                                    )
                                }
                            }
                            androidx.work.WorkInfo.State.CANCELLED -> {
                                if (UpdateDownloadWorker.isPaused(activeInfo.apkUrl)) {
                                    val tempFile = File(
                                        context.cacheDir,
                                        UpdateIntegrityHelper.tempPartFileName(activeInfo.apkSha256, activeInfo.versionName)
                                    )
                                    val currentProgress = if (tempFile.exists() && activeInfo.apkSize > 0L) {
                                        (tempFile.length() * 100 / activeInfo.apkSize).toInt().coerceIn(0, 100)
                                    } else 0
                                    _downloadState.value = DownloadState.Paused(currentProgress, activeInfo)
                                } else if (current !is DownloadState.Idle && current !is DownloadState.Success) {
                                    _downloadState.value = DownloadState.Idle
                                }
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    override fun startDownload(info: UpdateInfo) {
        val currentState = _downloadState.value
        if (currentState is DownloadState.Downloading && currentState.info.versionName == info.versionName) {
            return
        }

        val normalizedSha = UpdateIntegrityHelper.normalizeSha256(info.apkSha256)
        if (normalizedSha == null) {
            _downloadState.value = DownloadState.Error(
                ApkVerificationResult.MalformedExpectedHash.toArabicMessage(),
                info
            )
            return
        }

        // Fast-path: if this exact version APK is already saved and passes strict SHA-256 verification,
        // skip downloading completely and go straight to ReadyToInstall.
        val existingApk = File(File(context.filesDir, "updates"), "Qdash-v${info.versionName}.apk")
        if (existingApk.exists() && verifyApkIntegrity(existingApk, normalizedSha).isValid) {
            UpdateIntegrityHelper.cleanupStaleTempFiles(context.cacheDir)
            setDownloadState(DownloadState.Success(existingApk, info.copy(apkSha256 = normalizedSha)))
            return
        }

        val normalizedInfo = info.copy(apkSha256 = normalizedSha)
        val partFileName = UpdateIntegrityHelper.tempPartFileName(normalizedSha, normalizedInfo.versionName)
        UpdateIntegrityHelper.cleanupStaleTempFiles(context.cacheDir, keepFileName = partFileName)

        UpdateDownloadWorker.setPaused(normalizedInfo.apkUrl, false)
        saveActiveUpdateInfo(normalizedInfo)

        val infoJson = moshi.adapter(UpdateInfo::class.java).toJson(normalizedInfo)

        val data = Data.Builder()
            .putString("apkUrl", normalizedInfo.apkUrl)
            .putString("apkSha256", normalizedSha)
            .putString("versionName", normalizedInfo.versionName)
            .putLong("apkSize", normalizedInfo.apkSize)
            .putString("infoJson", infoJson)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setInputData(data)
            .addTag("apk_download")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "apk_download",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        val partFile = File(context.cacheDir, partFileName)
        val startBytes = if (partFile.exists() && (normalizedInfo.apkSize <= 0L || partFile.length() <= normalizedInfo.apkSize)) {
            partFile.length()
        } else 0L
        val initialPercent = if (normalizedInfo.apkSize > 0L) {
            (startBytes * 100 / normalizedInfo.apkSize).toInt().coerceIn(0, 100)
        } else 0
        _downloadState.value = DownloadState.Downloading(initialPercent, "", "", normalizedInfo)
    }

    override fun pauseDownload(info: UpdateInfo) {
        Log.d("UpdateRepositoryImpl", "Pausing download...")
        UpdateDownloadWorker.setPaused(info.apkUrl, true)

        val currentState = _downloadState.value
        val progress = if (currentState is DownloadState.Downloading) currentState.progress else 0
        _downloadState.value = DownloadState.Paused(progress, info)

        WorkManager.getInstance(context).cancelUniqueWork("apk_download")
    }

    override fun cancelDownload(info: UpdateInfo) {
        Log.d("UpdateRepositoryImpl", "Cancelling download...")
        WorkManager.getInstance(context).cancelUniqueWork("apk_download")
        UpdateDownloadWorker.clearPaused(info.apkUrl)

        UpdateIntegrityHelper.cleanupStaleTempFiles(context.cacheDir)

        _downloadState.value = DownloadState.Idle
        saveActiveUpdateInfo(null)
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "Qdash-Android/${BuildConfig.VERSION_NAME}")
                .build()
            chain.proceed(req)
        }
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        })
        .build()

    private val downloadHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    private val client: GitHubReleaseClient = retrofit.create(GitHubReleaseClient::class.java)

    override suspend fun checkForUpdates(onStep: suspend (CheckingStep) -> Unit): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            onStep(CheckingStep.ReadingLocalVersion)
            delay(400) // Small delay for premium UX feel / readability

            // 1. Try to fetch custom update.json manifest from raw GitHub CDN with cache buster
            onStep(CheckingStep.FetchingManifest)
            val manifestUrl = "https://raw.githubusercontent.com/khalilkorichi/Qdash/main/update.json?t=${System.currentTimeMillis()}"
            val manifest = try {
                client.fetchUpdateManifest(manifestUrl)
            } catch (e: Exception) {
                android.util.Log.e("UpdateRepository", "Error fetching manifest from $manifestUrl", e)
                null
            }

            val format = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            val localVersionName = BuildConfig.VERSION_NAME
            val localVersionCode = BuildConfig.VERSION_CODE
            val localIdentity = BuildConfig.UPDATE_IDENTITY
            val cachedPending = getCachedPendingUpdate()
            val cachedAgeMs = if (cachedPending != null) getCachedPendingUpdateAgeMs() else null

            val manifestSha = manifest?.let { UpdateIntegrityHelper.normalizeSha256(it.apkSha256) }
            if (manifest != null && manifestSha != null) {
                onStep(CheckingStep.ComparingVersions)
                delay(400)

                val hasUpdate = UpdateIntegrityHelper.isUpdateNewer(
                    localVersionCode = localVersionCode,
                    localVersionName = localVersionName,
                    localIdentity = localIdentity,
                    remoteVersionCode = manifest.versionCode,
                    remoteVersionName = manifest.versionName,
                    remoteIdentity = manifest.updateIdentity
                )

                val updateInfo = UpdateInfo(
                    hasUpdate = hasUpdate,
                    versionCode = manifest.versionCode,
                    versionName = manifest.versionName,
                    updateIdentity = manifest.updateIdentity,
                    apkUrl = manifest.apkUrl,
                    apkSize = manifest.apkSize,
                    apkSha256 = manifestSha,
                    mandatory = manifest.mandatory,
                    releaseNotes = manifest.releaseNotes
                )
                if (hasUpdate) {
                    val preferred = pickPreferredUpdate(updateInfo, cachedPending)
                    if (preferred != cachedPending) saveCachedPendingUpdate(preferred)
                    onStep(CheckingStep.Success(preferred))
                    return@withContext Result.success(preferred)
                }

                // raw.githubusercontent.com caches up to 5 minutes (max-age=300) and ignores query
                // params on Fastly edge nodes. Cross-check GitHub Releases API (with conditional
                // ETag so 304 responses do not consume the 60 req/hr/IP unauthenticated quota)
                // before declaring "no update", and never wipe a cached update on API failure.
                val ifNoneMatch = if (cachedPending == null) getStoredNoUpdateEtag(localVersionCode) else null
                var releaseConfirmedNoUpdate = false
                val releaseResponse = runCatching { client.fetchLatestRelease(ifNoneMatch) }.getOrNull()
                if (releaseResponse != null) {
                    when {
                        releaseResponse.code() == 304 -> releaseConfirmedNoUpdate = true
                        releaseResponse.isSuccessful -> {
                            val parsed = releaseResponse.body()?.let {
                                buildReleaseUpdateInfo(it, format, localVersionCode, localVersionName, localIdentity)
                            }
                            if (parsed != null && parsed.hasUpdate && parsed.apkSha256.isNotBlank()) {
                                val preferred = pickPreferredUpdate(parsed, cachedPending)
                                if (preferred != cachedPending) saveCachedPendingUpdate(preferred)
                                onStep(CheckingStep.Success(preferred))
                                return@withContext Result.success(preferred)
                            }
                            if (parsed != null && !parsed.hasUpdate) {
                                saveNoUpdateEtag(localVersionCode, releaseResponse.headers()["ETag"])
                                releaseConfirmedNoUpdate = true
                            }
                        }
                    }
                }

                if (shouldRetainCachedOnNoUpdate(cachedPending, cachedAgeMs, releaseConfirmedNoUpdate)) {
                    val retained = cachedPending!!
                    onStep(CheckingStep.Success(retained))
                    return@withContext Result.success(retained)
                }

                saveCachedPendingUpdate(null)
                onStep(CheckingStep.Success(updateInfo))
                return@withContext Result.success(updateInfo)
            } else if (manifest != null) {
                Log.w("UpdateRepository", "Manifest update.json had invalid SHA-256; falling back to GitHub Releases API.")
            }

            // 2. Fallback to GitHub Releases API if update.json doesn't exist, fails, or lacks valid SHA-256
            onStep(CheckingStep.FetchingReleaseFallback)
            val fallbackResponse = client.fetchLatestRelease(ifNoneMatch = null)
            if (!fallbackResponse.isSuccessful) {
                throw HttpException(fallbackResponse)
            }
            val latestRelease = fallbackResponse.body()
                ?: throw Exception("استجابة فارغة من خادم إصدارات GitHub.")
            onStep(CheckingStep.ComparingVersions)
            delay(400)

            val updateInfo = buildReleaseUpdateInfo(
                latestRelease = latestRelease,
                format = format,
                localVersionCode = localVersionCode,
                localVersionName = localVersionName,
                localIdentity = localIdentity
            ) ?: return@withContext Result.failure(Exception("لم يتم العثور على ملف APK في إصدارات GitHub."))

            if (updateInfo.hasUpdate && updateInfo.apkSha256.isBlank()) {
                val errMsg = "إصدار GitHub لا يحتوي على بصمة تحقق (SHA-256) صالحة لملف APK."
                onStep(CheckingStep.Error(errMsg))
                return@withContext Result.failure(Exception(errMsg))
            }

            if (updateInfo.hasUpdate) {
                val preferred = pickPreferredUpdate(updateInfo, cachedPending)
                if (preferred != cachedPending) saveCachedPendingUpdate(preferred)
                onStep(CheckingStep.Success(preferred))
                return@withContext Result.success(preferred)
            }

            saveNoUpdateEtag(localVersionCode, fallbackResponse.headers()["ETag"])
            if (shouldRetainCachedOnNoUpdate(cachedPending, cachedAgeMs, releaseConfirmedNoUpdate = true)) {
                val retained = cachedPending!!
                onStep(CheckingStep.Success(retained))
                return@withContext Result.success(retained)
            }
            saveCachedPendingUpdate(null)
            onStep(CheckingStep.Success(updateInfo))
            Result.success(updateInfo)
        } catch (e: Exception) {
            onStep(CheckingStep.Error(e.localizedMessage ?: "حدث خطأ أثناء فحص التحديثات"))
            Result.failure(e)
        }
    }

    private fun buildReleaseUpdateInfo(
        latestRelease: GitHubReleaseResponse,
        format: java.text.SimpleDateFormat,
        localVersionCode: Int,
        localVersionName: String,
        localIdentity: Long
    ): UpdateInfo? {
        val apkAsset = latestRelease.assets.firstOrNull {
            it.name.contains("release", ignoreCase = true) && it.name.endsWith(".apk")
        } ?: latestRelease.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null

        val cleanTagName = latestRelease.tagName.removePrefix("v").trim()
        val remoteTime = try {
            format.parse(latestRelease.publishedAt)?.time ?: 0L
        } catch (e: Exception) {
            0L
        }
        val fallbackVersionCode = UpdateIntegrityHelper.extractVersionCodeFallback(cleanTagName)
        val isNewerVersion = UpdateIntegrityHelper.isUpdateNewer(
            localVersionCode = localVersionCode,
            localVersionName = localVersionName,
            localIdentity = localIdentity,
            remoteVersionCode = fallbackVersionCode,
            remoteVersionName = cleanTagName,
            remoteIdentity = 0L,
            allowSameVersionIdentity = false
        )
        val sha256 = UpdateIntegrityHelper.extractSha256FromRelease(
            assetDigest = apkAsset.digest,
            releaseBody = latestRelease.body
        )
        return UpdateInfo(
            hasUpdate = isNewerVersion,
            versionCode = fallbackVersionCode,
            versionName = cleanTagName,
            updateIdentity = remoteTime,
            apkUrl = apkAsset.browserDownloadUrl,
            apkSize = apkAsset.size,
            apkSha256 = sha256.orEmpty(),
            mandatory = false,
            releaseNotes = latestRelease.body
        )
    }

    override fun downloadApk(url: String, startBytes: Long): Flow<DownloadState> {
        return downloadState
    }

    fun verifyApkIntegrity(file: File, expectedSha256: String): ApkVerificationResult {
        val normalizedExpected = UpdateIntegrityHelper.normalizeSha256(expectedSha256)
            ?: run {
                Log.e("UpdateRepository", "Rejected APK: missing or malformed expected SHA-256.")
                return ApkVerificationResult.MalformedExpectedHash
            }

        if (!file.exists() || file.length() <= 0L) {
            Log.e("UpdateRepository", "Downloaded APK file is missing or empty.")
            return ApkVerificationResult.MissingOrEmpty
        }

        // 1. Verify downloaded file is a valid Android package matching Qdash's packageId
        val pm = context.packageManager
        val packageInfo = pm.getPackageArchiveInfo(file.absolutePath, 0)
        if (packageInfo == null) {
            Log.e("UpdateRepository", "Downloaded file is not a valid APK package (size=${file.length()}).")
            return ApkVerificationResult.InvalidApkArchive
        }
        if (packageInfo.packageName != context.packageName) {
            Log.e("UpdateRepository", "Package name mismatch: expected=${context.packageName}, actual=${packageInfo.packageName}")
            return ApkVerificationResult.WrongPackageName(packageInfo.packageName)
        }

        // 2. Compute and strictly compare SHA-256 hash
        val actualHash = UpdateIntegrityHelper.computeFileSha256(file)
            ?: return ApkVerificationResult.MissingOrEmpty
        return if (actualHash.equals(normalizedExpected, ignoreCase = true)) {
            ApkVerificationResult.Valid
        } else {
            Log.e(
                "UpdateRepository",
                "SHA-256 mismatch (expected=${normalizedExpected.take(12)}..., calculated=${actualHash.take(12)}..., size=${file.length()})."
            )
            ApkVerificationResult.HashMismatch(expected = normalizedExpected, actual = actualHash)
        }
    }

    override fun verifyApkSha256(file: File, expectedSha256: String): Boolean {
        return verifyApkIntegrity(file, expectedSha256).isValid
    }

    override suspend fun copyApkToDownloads(file: File, filename: String): Uri? = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                resolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input ->
                        input.copyTo(output)
                    }
                }
                uri
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                val destFile = File(downloadsDir, filename)
                file.copyTo(destFile, overwrite = true)
                FileProvider.getUriForFile(context, "${context.packageName}.provider", destFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    override suspend fun backupDataBeforeUpdate(): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val backupDir = File(context.noBackupFilesDir, "pre_update_backups")
            if (!backupDir.exists() && !backupDir.mkdirs()) {
                return@withContext Result.failure(Exception("تعذر إنشاء مجلد النسخ الاحتياطي الوقائي الخاص."))
            }

            // Retain only the 2 most recent pre-update backups to prevent internal storage bloat
            backupDir.listFiles { f -> f.isFile && f.name.startsWith("Qdash_AutoBackup_") && f.name.endsWith(".zip") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(2)
                ?.forEach { it.delete() }

            val filename = "Qdash_AutoBackup_${System.currentTimeMillis()}.zip"
            val destFile = File(backupDir, filename)
            val uri = Uri.fromFile(destFile)
            val result = backupManager.exportBackup(uri)
            if (result.isSuccess) {
                Result.success(uri)
            } else {
                destFile.delete()
                Result.failure(result.exceptionOrNull() ?: Exception("فشل تصدير النسخة الاحتياطية."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveDownloadedApk(file: File, versionName: String): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.filesDir, "updates")
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        val destFile = File(updatesDir, "Qdash-v$versionName.apk")
        val stagingFile = File(updatesDir, "Qdash-v$versionName.apk.tmp")
        file.copyTo(stagingFile, overwrite = true)
        if (destFile.exists()) {
            destFile.delete()
        }
        if (!stagingFile.renameTo(destFile)) {
            stagingFile.copyTo(destFile, overwrite = true)
            stagingFile.delete()
        }
        // Delete temp source file so it can never pollute future updates
        if (file.absolutePath != destFile.absolutePath && file.exists()) {
            file.delete()
        }
        destFile
    }

    override suspend fun getDownloadedApks(): List<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.filesDir, "updates")
        if (!updatesDir.exists()) return@withContext emptyList()
        updatesDir.listFiles { file -> file.extension == "apk" && file.name.startsWith("Qdash-v") }
            ?.sortedByDescending { it.lastModified() }
            ?.toList() ?: emptyList()
    }

    override suspend fun deleteDownloadedApk(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            if (file.exists()) file.delete() else false
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        internal const val UPDATE_PREFS_NAME = "update_download_prefs"
        private const val KEY_ACTIVE_UPDATE_INFO = "active_update_info"
        internal const val KEY_PENDING_UPDATE_INFO = "pending_update_info"
        private const val KEY_PENDING_UPDATE_CACHED_AT = "pending_update_cached_at"
        private const val KEY_LATEST_RELEASE_ETAG = "latest_release_etag"
        internal const val CDN_PROPAGATION_GRACE_MS = 10 * 60 * 1000L

        internal fun pickPreferredUpdate(candidate: UpdateInfo, cached: UpdateInfo?): UpdateInfo {
            if (cached == null || !cached.hasUpdate) return candidate
            val cachedStrictlyNewer = cached.versionCode > candidate.versionCode ||
                UpdateIntegrityHelper.isVersionNewer(candidate.versionName, cached.versionName)
            if (cachedStrictlyNewer) return cached
            val candidateStrictlyNewer = candidate.versionCode > cached.versionCode ||
                UpdateIntegrityHelper.isVersionNewer(cached.versionName, candidate.versionName)
            if (candidateStrictlyNewer) return candidate
            val cachedSeq = cached.updateIdentity in 1L..999_999_999L
            val candidateSeq = candidate.updateIdentity in 1L..999_999_999L
            return if (cachedSeq && (!candidateSeq || cached.updateIdentity > candidate.updateIdentity)) {
                cached
            } else {
                candidate
            }
        }

        internal fun shouldRetainCachedOnNoUpdate(
            cached: UpdateInfo?,
            cachedAgeMs: Long?,
            releaseConfirmedNoUpdate: Boolean
        ): Boolean {
            if (cached == null || !cached.hasUpdate) return false
            if (!releaseConfirmedNoUpdate) return true
            return cachedAgeMs != null && cachedAgeMs < CDN_PROPAGATION_GRACE_MS
        }
    }
}
