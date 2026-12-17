package com.qdash.presentation.update

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.qdash.BuildConfig
import com.qdash.core.preferences.PreferencesManager
import com.qdash.domain.model.AppNotification
import com.qdash.domain.model.CheckingStep
import com.qdash.domain.model.DownloadState
import com.qdash.domain.model.UpdateInfo
import com.qdash.domain.repository.NotificationRepository
import com.qdash.domain.repository.UpdateRepository
import com.qdash.domain.usecase.update.CheckForUpdateUseCase
import com.qdash.domain.usecase.update.DownloadUpdateUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdatesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var prefs: PreferencesManager

    private val sampleHash = "b69469d42342567f259bd1b984ee947c7d757a2a50d5deab6381fb820e0b4b46"

    private fun newerUpdate(): UpdateInfo = UpdateInfo(
        hasUpdate = true,
        versionCode = BuildConfig.VERSION_CODE + 1,
        versionName = "9.9.9.999",
        updateIdentity = BuildConfig.UPDATE_IDENTITY + 1L,
        apkUrl = "https://example.com/app-release.apk",
        apkSize = 1024L,
        apkSha256 = sampleHash,
        mandatory = false,
        releaseNotes = "notes"
    )

    private class FakeUpdateRepository(
        var cached: UpdateInfo? = null,
        var nextResult: Result<UpdateInfo> = Result.failure(RuntimeException("offline"))
    ) : UpdateRepository {
        val stateFlow = MutableStateFlow<DownloadState>(DownloadState.Idle)
        var checkCount = 0

        override val downloadState: Flow<DownloadState> = stateFlow
        override fun startDownload(info: UpdateInfo) {}
        override fun pauseDownload(info: UpdateInfo) {}
        override fun cancelDownload(info: UpdateInfo) {}
        override suspend fun checkForUpdates(onStep: suspend (CheckingStep) -> Unit): Result<UpdateInfo> {
            checkCount++
            return nextResult
        }
        override fun getCachedPendingUpdate(): UpdateInfo? = cached
        override fun downloadApk(url: String, startBytes: Long): Flow<DownloadState> = emptyFlow()
        override fun verifyApkSha256(file: File, expectedSha256: String): Boolean = true
        override suspend fun copyApkToDownloads(file: File, filename: String): Uri? = null
        override suspend fun backupDataBeforeUpdate(): Result<Uri> = Result.failure(UnsupportedOperationException())
        override suspend fun saveDownloadedApk(file: File, versionName: String): File = file
        override suspend fun getDownloadedApks(): List<File> = emptyList()
        override suspend fun deleteDownloadedApk(file: File): Boolean = false
    }

    private class FakeNotificationRepository : NotificationRepository {
        val inserted = mutableListOf<AppNotification>()
        override fun getAllNotifications(): Flow<List<AppNotification>> = emptyFlow()
        override fun getUnreadNotifications(): Flow<List<AppNotification>> = emptyFlow()
        override fun getUnreadCount(): Flow<Int> = emptyFlow()
        override fun getNotificationsByType(type: com.qdash.domain.model.NotificationType): Flow<List<AppNotification>> = emptyFlow()
        override suspend fun insertNotification(notification: AppNotification): Long {
            inserted.add(notification)
            return inserted.size.toLong()
        }
        override suspend fun markAsRead(id: Long) {}
        override suspend fun markAllAsRead() {}
        override suspend fun deleteNotification(notification: AppNotification) {}
        override suspend fun clearAll() {}
        override suspend fun cleanupOldNotifications(keepMax: Int) {}
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(PreferencesManager.MAIN_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        prefs = PreferencesManager(context)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(repo: FakeUpdateRepository, notif: FakeNotificationRepository = FakeNotificationRepository()): UpdatesViewModel {
        return UpdatesViewModel(
            checkForUpdateUseCase = CheckForUpdateUseCase(repo),
            downloadUpdateUseCase = DownloadUpdateUseCase(repo),
            backupRepositoryProvider = { error("BackupRepository should stay lazy") },
            notificationRepository = notif,
            preferencesManager = prefs,
            context = context
        )
    }

    @Test
    fun init_hydratesCachedPendingUpdate_andIdleDownloadDoesNotWipeIt() = runTest {
        val cached = newerUpdate()
        val repo = FakeUpdateRepository(cached = cached)
        val vm = buildViewModel(repo)

        assertEquals(UpdateUiState.UpdateAvailable(cached), vm.uiState.value)
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpdateAvailable(cached), vm.uiState.value)
    }

    @Test
    fun failedCheck_doesNotRecordLastCheckTime_andAllowsImmediateRetry() = runTest {
        val repo = FakeUpdateRepository(nextResult = Result.failure(RuntimeException("timeout")))
        val vm = buildViewModel(repo)
        advanceUntilIdle()

        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(1, repo.checkCount)
        assertEquals(0L, prefs.lastUpdateCheckTime)

        val update = newerUpdate()
        repo.nextResult = Result.success(update)
        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(2, repo.checkCount)
        assertTrue(prefs.lastUpdateCheckTime > 0L)
        assertEquals(UpdateUiState.UpdateAvailable(update), vm.uiState.value)
    }

    @Test
    fun coldStart_checksOnceEvenWhenLastCheckWasRecent_thenThrottlesWithin5Min() = runTest {
        prefs.lastUpdateCheckTime = System.currentTimeMillis() - 10_000L
        val repo = FakeUpdateRepository(nextResult = Result.success(newerUpdate().copy(hasUpdate = false)))
        val vm = buildViewModel(repo)
        advanceUntilIdle()

        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(1, repo.checkCount)

        // Second resume inside same session within 5 minutes is throttled
        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(1, repo.checkCount)

        // Once 5 minutes have elapsed (or clock moved backwards), checks again
        prefs.lastUpdateCheckTime = System.currentTimeMillis() - UpdatesViewModel.FOREGROUND_CHECK_INTERVAL_MS - 1L
        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(2, repo.checkCount)
    }

    @Test
    fun throttledCheck_hydratesCachedUpdateFromNoUpdateAndError_andManualFailureKeepsCache() = runTest {
        val repo = FakeUpdateRepository(nextResult = Result.success(newerUpdate().copy(hasUpdate = false)))
        val vm = buildViewModel(repo)
        advanceUntilIdle()

        vm.checkForUpdates(isBackground = false)
        advanceUntilIdle()
        assertTrue(vm.uiState.value is UpdateUiState.NoUpdate)

        val discovered = newerUpdate()
        repo.cached = discovered
        // Even within the 5-minute throttle window, resuming hydrates the cached worker discovery
        vm.checkForUpdatesThrottled()
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpdateAvailable(discovered), vm.uiState.value)

        // Manual check failing offline keeps the cached UpdateAvailable instead of hiding it behind Error
        repo.nextResult = Result.failure(RuntimeException("offline"))
        vm.checkForUpdates(isBackground = false)
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpdateAvailable(discovered), vm.uiState.value)
    }
}
