package com.raghu.croptriage.core.data.sync

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.raghu.croptriage.core.data.kb.KnowledgeBase
import com.raghu.croptriage.core.data.settings.SettingsRepository
import com.raghu.croptriage.core.database.ScanDao
import com.raghu.croptriage.core.ml.LeafClassifier
import com.raghu.croptriage.core.ml.ModelStore
import com.raghu.croptriage.core.ml.SlmSpec
import com.raghu.croptriage.core.ml.VisionModelMeta
import com.raghu.croptriage.core.model.Prediction
import com.raghu.croptriage.core.model.ScanStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private const val TAG = "CropTriageSync"

/** Uploads every queued (uncertain) scan. Each upload is idempotent, so a retry after a dropped connection is safe. */
@HiltWorker
class UploadCasesWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: ScanDao,
    private val api: ApiClient,
    private val settings: SettingsRepository,
    private val json: Json,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val queued = dao.withStatus(ScanStatus.QUEUED.name)
        if (queued.isEmpty()) return Result.success()
        val lang = settings.current().language.tag
        val version = runCatching { applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).versionName }.getOrNull() ?: "?"
        val topSer = ListSerializer(Prediction.serializer())
        for (scan in queued) {
            val image = File(scan.imagePath)
            if (!image.isFile) continue // photo deleted by the user; nothing to send
            try {
                api.uploadCase(
                    CaseMeta(scan.id, scan.crop, json.decodeFromString(topSer, scan.topJson), scan.modelVersion, version, lang,
                        Instant.ofEpochMilli(scan.createdAt).toString()),
                    image,
                )
                dao.setStatus(scan.id, ScanStatus.UPLOADED.name)
            } catch (e: ApiException) {
                Log.w(TAG, "upload ${scan.id} rejected: ${e.status}")
                if (e.status == 401 || e.status == 429 || e.status >= 500) return Result.retry()
            } catch (e: Exception) {
                Log.w(TAG, "upload failed, will retry: ${e.javaClass.simpleName}")
                return Result.retry()
            }
        }
        return Result.success()
    }
}

/** Pulls expert verdicts since the last sync and notifies the farmer about new ones. */
@HiltWorker
class FetchVerdictsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: ScanDao,
    private val api: ApiClient,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (settings.credentials() == null) Result.success() // never uploaded anything: nothing to fetch
        else {
            val page = api.verdicts(settings.lastVerdictSync())
            for (v in page.cases.filter { it.status == "reviewed" && it.expertLabel != null }) {
                val scan = dao.get(v.clientCaseId) ?: continue
                if (scan.status == ScanStatus.REVIEWED.name && scan.expertLabel == v.expertLabel && scan.expertNote == v.expertNote) continue
                dao.setVerdict(v.clientCaseId, v.expertLabel!!, v.expertNote)
                Notifications.verdictReady(applicationContext, v.clientCaseId, v.expertNote ?: v.expertLabel)
            }
            settings.setLastVerdictSync(page.serverTime)
            Result.success()
        }
    } catch (e: Exception) {
        Log.w(TAG, "verdicts failed: ${e.javaClass.simpleName}")
        Result.retry()
    }
}

/** Installs newer vision models and knowledge bases from the backend manifest; records a newer assistant model. */
@HiltWorker
class UpdateModelsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: ApiClient,
    private val store: ModelStore,
    private val classifier: LeafClassifier,
    private val kb: KnowledgeBase,
    private val settings: SettingsRepository,
    private val json: Json,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val manifest = api.manifest()
        val appVersion = applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).let {
            if (Build.VERSION.SDK_INT >= 28) it.longVersionCode.toInt() else @Suppress("DEPRECATION") it.versionCode
        }
        for (a in manifest.artifacts.filter { it.minAppVersion <= appVersion }) {
            when (a.kind) {
                "vision" -> if (a.version != store.vision()?.meta?.version) installVision(a)
                "kb" -> if (a.version > (kb.version() ?: "")) installKb(a)
                "slm" -> a.meta?.let { m ->
                    settings.setSlmSpec(SlmSpec(
                        name = m["name"]?.jsonPrimitive?.content ?: a.version, url = a.url,
                        fileName = m["file_name"]?.jsonPrimitive?.content ?: "assistant-${a.version}.litertlm",
                        sizeBytes = a.sizeBytes, sha256 = a.sha256,
                        minRamBytes = m["min_ram_bytes"]?.jsonPrimitive?.long ?: SlmSpec.DEFAULT.minRamBytes,
                    ))
                }
            }
        }
        settings.setLastManifestCheck(System.currentTimeMillis())
        Result.success()
    } catch (e: Exception) {
        Log.w(TAG, "update check failed: ${e.javaClass.simpleName}: ${e.message}")
        Result.retry()
    }

    private suspend fun installVision(a: Artifact) {
        val metaJson = a.meta ?: return
        val meta = VisionModelMeta.parse(metaJson.toString()) // reject a broken meta before downloading 4 MB
        require(meta.version == a.version && meta.labels.isNotEmpty())
        val staging = store.newVisionStaging()
        try {
            api.download(a.url, File(staging, "model.tflite"), a.sha256, a.sizeBytes)
            File(staging, "meta.json").writeText(metaJson.toString())
            store.installVision(staging, meta.version)
            classifier.reload()
            Log.i(TAG, "installed vision model ${meta.version}")
        } finally {
            staging.deleteRecursively()
        }
    }

    private suspend fun installKb(a: Artifact) {
        val tmp = File(applicationContext.cacheDir, "kb-${a.version}.json")
        try {
            api.download(a.url, tmp, a.sha256, a.sizeBytes)
            kb.install(tmp.readText())
            Log.i(TAG, "installed knowledge base ${a.version}")
        } finally {
            tmp.delete()
        }
    }
}

/** Downloads the assistant model (~1 GB) as a foreground job with a progress notification. */
@HiltWorker
class SlmDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: ApiClient,
    private val store: ModelStore,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val spec = settings.slmSpec.first()
        if (store.installedSlm(spec) != null) return Result.success()
        setForeground(foreground(0f, spec.name))
        var lastPct = -1
        return try {
            api.download(spec.url, store.slmFile(spec), spec.sha256, spec.sizeBytes) { done, total ->
                val pct = (done * 100 / total.coerceAtLeast(1)).toInt()
                if (pct != lastPct) {
                    lastPct = pct
                    setProgressAsync(workDataOf(PROGRESS to pct / 100f))
                    setForegroundAsync(foreground(pct / 100f, spec.name))
                }
            }
            Result.success()
        } catch (e: ChecksumException) {
            Log.w(TAG, "assistant model checksum mismatch")
            Result.failure()
        } catch (e: Exception) {
            Log.w(TAG, "assistant download interrupted, will resume: ${e.javaClass.simpleName}")
            Result.retry()
        }
    }

    override suspend fun getForegroundInfo() = foreground(0f, "assistant")

    private fun foreground(progress: Float, name: String): ForegroundInfo {
        val n = NotificationCompat.Builder(applicationContext, Notifications.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading $name")
            .setProgress(100, (progress * 100).toInt(), progress == 0f)
            .setOngoing(true)
            .setContentIntent(Notifications.openApp(applicationContext))
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(Notifications.ID_DOWNLOAD, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(Notifications.ID_DOWNLOAD, n)
    }

    companion object {
        const val PROGRESS = "progress"
    }
}
