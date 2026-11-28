package com.raghu.croptriage.core.ml

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Where the vision model is: a downloaded update in app storage, or the copy bundled in the APK. */
sealed interface VisionSource {
    val meta: VisionModelMeta
    data class Bundled(override val meta: VisionModelMeta, val assetPath: String) : VisionSource
    data class Downloaded(override val meta: VisionModelMeta, val file: File) : VisionSource
}

/**
 * Owns the on-disk layout of every model file, so the downloader (core:data) and the runtimes here
 * agree on paths. Updates are installed by writing to a temp folder and renaming it into place, so a
 * half-written model is never picked up; the previous version stays until the next update (rollback).
 */
@Singleton
class ModelStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val root get() = File(context.filesDir, "models").apply { mkdirs() }
    private val visionDir get() = File(root, "vision").apply { mkdirs() }
    val slmDir: File get() = File(root, "slm").apply { mkdirs() }

    /** The newest usable vision model, or null if the APK has none and nothing was downloaded. */
    fun vision(): VisionSource? = downloadedVision() ?: bundledVision()

    fun bundledVision(): VisionSource.Bundled? = runCatching {
        val meta = context.assets.open("$BUNDLED/meta.json").bufferedReader().use { VisionModelMeta.parse(it.readText()) }
        context.assets.open("$BUNDLED/model.tflite").close() // present?
        VisionSource.Bundled(meta, "$BUNDLED/model.tflite")
    }.getOrNull()

    private fun downloadedVision(): VisionSource.Downloaded? =
        visionDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }
            ?.mapNotNull { dir ->
                val meta = File(dir, "meta.json").takeIf { it.isFile }?.let { runCatching { VisionModelMeta.parse(it.readText()) }.getOrNull() }
                val model = File(dir, "model.tflite").takeIf { it.isFile }
                if (meta != null && model != null) VisionSource.Downloaded(meta, model) else null
            }
            ?.maxByOrNull { File(it.file.parentFile, "meta.json").lastModified() }

    /** A fresh temp folder for a vision update; pass it to [installVision] once both files are verified. */
    fun newVisionStaging(): File = File(visionDir, ".staging-${System.nanoTime()}").apply { mkdirs() }

    /** Atomically moves a verified staging folder into place and drops all but the previous version. */
    fun installVision(staging: File, version: String) {
        val target = File(visionDir, version)
        target.deleteRecursively()
        check(staging.renameTo(target)) { "could not install vision model $version" }
        File(target, "meta.json").setLastModified(System.currentTimeMillis())
        visionDir.listFiles { f -> f.isDirectory }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(2)
            ?.forEach { it.deleteRecursively() }
    }

    fun slmFile(spec: SlmSpec): File = File(slmDir, spec.fileName)

    fun installedSlm(spec: SlmSpec): File? = slmFile(spec).takeIf { it.isFile && it.length() == spec.sizeBytes }

    fun deleteSlm() = slmDir.deleteRecursively()

    companion object {
        const val BUNDLED = "vision"
    }
}
