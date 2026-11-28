package com.raghu.croptriage.core.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.raghu.croptriage.core.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * All background work in one place. Uploads wait for a network (unmetered if the farmer chose Wi-Fi
 * only) and back off exponentially; verdicts are polled every few hours; model and KB updates run on
 * Wi-Fi while charging. The language model download is started by the farmer and survives the app closing.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val wm get() = WorkManager.getInstance(context)

    suspend fun schedulePeriodic() {
        val net = networkType()
        wm.enqueueUniquePeriodicWork(
            UPLOAD_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<UploadCasesWorker>(1, TimeUnit.HOURS).setConstraints(Constraints(requiredNetworkType = net)).build(),
        )
        wm.enqueueUniquePeriodicWork(
            VERDICTS, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<FetchVerdictsWorker>(3, TimeUnit.HOURS).setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build(),
        )
        wm.enqueueUniquePeriodicWork(
            UPDATES, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateModelsWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.UNMETERED, requiresCharging = true))
                .build(),
        )
    }

    /** Upload queued cases as soon as there is a network, then check for verdicts. */
    suspend fun uploadNow() {
        wm.beginUniqueWork(
            UPLOAD_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UploadCasesWorker>()
                .setConstraints(Constraints(requiredNetworkType = networkType()))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build(),
        ).then(OneTimeWorkRequestBuilder<FetchVerdictsWorker>().build()).enqueue()
    }

    /** "Check now" from settings: verdicts and updates on any network. */
    fun refreshNow() {
        wm.enqueueUniqueWork(VERDICTS_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<FetchVerdictsWorker>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
        wm.enqueueUniqueWork(UPDATES_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateModelsWorker>().setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
    }

    fun downloadAssistant() {
        wm.enqueueUniqueWork(
            SLM_DOWNLOAD, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SlmDownloadWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.UNMETERED, requiresStorageNotLow = true))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build(),
        )
    }

    fun cancelAssistantDownload() {
        wm.cancelUniqueWork(SLM_DOWNLOAD)
    }

    /** Download progress 0..1 while running, null when not running. */
    fun assistantDownload(): Flow<DownloadState> = wm.getWorkInfosForUniqueWorkFlow(SLM_DOWNLOAD).map { infos ->
        val info = infos.firstOrNull() ?: return@map DownloadState.Idle
        when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadState.Waiting
            WorkInfo.State.RUNNING -> DownloadState.Running(info.progress.getFloat(SlmDownloadWorker.PROGRESS, 0f))
            WorkInfo.State.FAILED -> DownloadState.Failed
            else -> DownloadState.Idle
        }
    }

    private suspend fun networkType() = if (settings.current().wifiOnlyUploads) NetworkType.UNMETERED else NetworkType.CONNECTED

    companion object {
        const val UPLOAD_PERIODIC = "upload-periodic"
        const val UPLOAD_NOW = "upload-now"
        const val VERDICTS = "verdicts"
        const val VERDICTS_NOW = "verdicts-now"
        const val UPDATES = "model-updates"
        const val UPDATES_NOW = "model-updates-now"
        const val SLM_DOWNLOAD = "slm-download"
    }
}

sealed interface DownloadState {
    data object Idle : DownloadState
    /** Queued until Wi-Fi is available. */
    data object Waiting : DownloadState
    data class Running(val progress: Float) : DownloadState
    data object Failed : DownloadState
}
