package com.raghu.croptriage.core.data.scan

import android.content.Context
import android.graphics.Bitmap
import com.raghu.croptriage.core.data.sync.SyncScheduler
import com.raghu.croptriage.core.data.telemetry.Metric
import com.raghu.croptriage.core.data.telemetry.Telemetry
import com.raghu.croptriage.core.database.ScanDao
import com.raghu.croptriage.core.database.ScanEntity
import com.raghu.croptriage.core.ml.Classification
import com.raghu.croptriage.core.ml.LeafClassifier
import com.raghu.croptriage.core.model.Prediction
import com.raghu.croptriage.core.model.Scan
import com.raghu.croptriage.core.model.ScanStatus
import com.raghu.croptriage.core.model.TriageDecision
import com.raghu.croptriage.core.model.triage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What the scan screen shows after a photo: the saved scan plus the triage decision and threshold used. */
data class Diagnosis(val scan: Scan, val decision: TriageDecision, val threshold: Float, val classification: Classification)

/**
 * The scan pipeline: classify -> triage -> save the photo and result -> queue uncertain cases for an
 * expert. Everything here works offline; uploading happens later in [SyncScheduler]'s workers.
 */
@Singleton
class ScanRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val classifier: LeafClassifier,
    private val dao: ScanDao,
    private val telemetry: Telemetry,
    private val sync: SyncScheduler,
    private val json: Json,
) {
    private val topSerializer = ListSerializer(Prediction.serializer())
    private val dir get() = File(context.filesDir, "scans").apply { mkdirs() }

    fun modelInstalled() = classifier.installedMeta() != null

    /** The threshold of the installed model (what "confident" means right now). */
    fun threshold(): Float = classifier.installedMeta()?.threshold ?: 0.7f

    suspend fun diagnose(photo: Bitmap): Diagnosis {
        val result = classifier.classify(photo)
        val decision = triage(result.top, result.meta.threshold)
        val id = UUID.randomUUID().toString()
        val image = File(dir, "$id.jpg")
        withContext(Dispatchers.IO) { saveJpeg(photo, image) }
        val status = if (decision is TriageDecision.Confident) ScanStatus.ANSWERED else ScanStatus.QUEUED
        val scan = Scan(id, System.currentTimeMillis(), image.path, result.meta.crop, result.top, result.meta.version, status)
        dao.upsert(scan.toEntity())
        if (status == ScanStatus.QUEUED) sync.uploadNow()

        result.loadMs?.let { telemetry.log(Metric.VISION_LOAD, it.toDouble(), "ms", result.accelerator) }
        telemetry.log(Metric.VISION_PREPROCESS, result.preprocessMs, "ms", result.accelerator)
        telemetry.log(Metric.VISION_INFERENCE, result.inferenceMs, "ms", result.accelerator)
        telemetry.logDeviceState("after_scan")
        return Diagnosis(scan, decision, result.meta.threshold, result)
    }

    fun observeAll(): Flow<List<Scan>> = dao.observeAll().map { list -> list.map { it.toScan() } }
    fun observe(id: String): Flow<Scan?> = dao.observe(id).map { it?.toScan() }
    fun observeQueuedCount(): Flow<Int> = dao.observeQueuedCount()

    /** Sends a confidently-answered scan to the expert anyway (the farmer disagrees with the result). */
    suspend fun askExpert(id: String) {
        dao.setStatus(id, ScanStatus.QUEUED.name)
        sync.uploadNow()
    }

    suspend fun delete(id: String) {
        dao.get(id)?.let { File(it.imagePath).delete() }
        dao.delete(id)
    }

    private fun Scan.toEntity() = ScanEntity(
        id, createdAtMillis, imagePath, crop, json.encodeToString(topSerializer, top), modelVersion, status.name, expertLabel, expertNote,
    )

    private fun ScanEntity.toScan() = Scan(
        id, createdAt, imagePath, crop, runCatching { json.decodeFromString(topSerializer, topJson) }.getOrDefault(emptyList()),
        modelVersion, ScanStatus.valueOf(status), expertLabel, expertNote,
    )

    companion object {
        /** Photos are kept at 1024 px on the long side: enough for an expert, about 150 KB to upload. */
        const val MAX_SIDE = 1024

        fun saveJpeg(photo: Bitmap, file: File) {
            val scale = MAX_SIDE.toFloat() / maxOf(photo.width, photo.height)
            val out = if (scale < 1f) Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt(), (photo.height * scale).toInt(), true) else photo
            file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (out !== photo) out.recycle()
        }
    }
}
