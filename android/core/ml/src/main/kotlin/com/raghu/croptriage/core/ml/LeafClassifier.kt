package com.raghu.croptriage.core.ml

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.raghu.croptriage.core.model.Prediction
import com.raghu.croptriage.core.model.softmax
import com.raghu.croptriage.core.model.topK
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** No vision model on the phone (none bundled and none downloaded yet). */
class NoVisionModelException : Exception("No disease model is installed")

/** One classification with the timings the benchmark tables need. */
data class Classification(
    val top: List<Prediction>,
    val meta: VisionModelMeta,
    val accelerator: String,
    val preprocessMs: Double,
    val inferenceMs: Double,
    /** Set only on the call that loaded the model (cold start). */
    val loadMs: Long?,
)

/**
 * The leaf disease classifier: a MobileNet-class INT8 model run with LiteRT's CompiledModel API on the
 * GPU, falling back to the CPU when the phone's GPU can't run it. The model stays loaded (a few MB);
 * only the language model is loaded and released on demand.
 */
@Singleton
class LeafClassifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ModelStore,
) {
    private class Loaded(
        val meta: VisionModelMeta,
        val model: CompiledModel,
        val inputs: List<TensorBuffer>,
        val outputs: List<TensorBuffer>,
        val accelerator: String,
    )

    private val lock = Mutex()
    private var loaded: Loaded? = null

    /** The installed model's metadata without loading it, or null when there is none. */
    fun installedMeta(): VisionModelMeta? = store.vision()?.meta

    suspend fun classify(bitmap: Bitmap, k: Int = 3): Classification = lock.withLock {
        withContext(Dispatchers.Default) {
            var loadMs: Long? = null
            val m = loaded ?: run {
                val t0 = SystemClock.elapsedRealtime()
                load().also { loaded = it; loadMs = SystemClock.elapsedRealtime() - t0 }
            }
            val t1 = SystemClock.elapsedRealtimeNanos()
            val input = toInput(bitmap, m.meta)
            val t2 = SystemClock.elapsedRealtimeNanos()
            m.inputs[0].writeFloat(input)
            m.model.run(m.inputs, m.outputs)
            val logits = m.outputs[0].readFloat()
            val t3 = SystemClock.elapsedRealtimeNanos()
            val probs = softmax(logits, m.meta.temperature)
            Classification(
                top = topK(probs, m.meta.labels, k),
                meta = m.meta,
                accelerator = m.accelerator,
                preprocessMs = (t2 - t1) / 1e6,
                inferenceMs = (t3 - t2) / 1e6,
                loadMs = loadMs,
            )
        }
    }

    /** Drops the loaded model so the next call picks up a newly installed version. */
    suspend fun reload() = lock.withLock { close() }

    private fun close() {
        loaded?.let { m -> (m.inputs + m.outputs).forEach { runCatching { it.close() } }; runCatching { m.model.close() } }
        loaded = null
    }

    private fun load(): Loaded {
        val source = store.vision() ?: throw NoVisionModelException()
        // GPU first without silent CPU fallback, so the telemetry records what really ran.
        for (accelerator in listOf(Accelerator.GPU, Accelerator.CPU)) {
            val options = CompiledModel.Options(accelerator).let { if (accelerator == Accelerator.GPU) it.disableAutoFallbackToCpu() else it }
            val model = runCatching {
                when (source) {
                    is VisionSource.Bundled -> CompiledModel.create(context.assets, source.assetPath, options)
                    is VisionSource.Downloaded -> CompiledModel.create(source.file.absolutePath, options)
                }
            }.onFailure { Log.i(TAG, "$accelerator unavailable: ${it.javaClass.simpleName}: ${it.message}") }.getOrNull() ?: continue
            return try {
                Loaded(source.meta, model, model.createInputBuffers(), model.createOutputBuffers(), accelerator.name)
            } catch (e: Exception) {
                runCatching { model.close() }
                Log.i(TAG, "$accelerator buffers failed: ${e.message}")
                continue
            }
        }
        error("The disease model could not start on this phone")
    }

    companion object {
        private const val TAG = "LeafClassifier"

        /** Centre-crops to a square, resizes, and writes NHWC float RGB in the range the model expects. */
        fun toInput(bitmap: Bitmap, meta: VisionModelMeta): FloatArray {
            val side = minOf(bitmap.width, bitmap.height)
            val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, meta.inputSize, meta.inputSize, true)
            val n = meta.inputSize * meta.inputSize
            val pixels = IntArray(n)
            scaled.getPixels(pixels, 0, meta.inputSize, 0, 0, meta.inputSize, meta.inputSize)
            if (scaled !== square) scaled.recycle()
            if (square !== bitmap) square.recycle()
            return pixelsToInput(pixels, meta.inputRange)
        }

        /** ARGB ints to interleaved RGB floats. Pure, so it is unit-tested. */
        fun pixelsToInput(pixels: IntArray, inputRange: String): FloatArray {
            val out = FloatArray(pixels.size * 3)
            val minus1 = inputRange == "minus1_1"
            for (i in pixels.indices) {
                val p = pixels[i]
                for ((c, shift) in intArrayOf(16, 8, 0).withIndex()) {
                    val v = ((p shr shift) and 0xFF).toFloat()
                    out[i * 3 + c] = if (minus1) v / 127.5f - 1f else v
                }
            }
            return out
        }
    }
}
