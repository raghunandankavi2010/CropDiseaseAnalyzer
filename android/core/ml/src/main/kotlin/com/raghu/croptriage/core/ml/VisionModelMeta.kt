package com.raghu.croptriage.core.ml

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Written by the training pipeline (~/MachineLearning/CropTriage/src/export.py) next to model.tflite.
 * Everything the app needs to run the model the way it was evaluated: input size, class order, the
 * fitted temperature and the threshold chosen from the accuracy-vs-coverage curve.
 */
@Serializable
data class VisionModelMeta(
    val version: String,
    val crop: String,
    val inputSize: Int,
    val labels: List<String>,
    val temperature: Float = 1f,
    val threshold: Float = 0.7f,
    /** "0_255": raw pixels (the model rescales inside). "minus1_1": scaled to [-1, 1]. */
    val inputRange: String = "0_255",
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): VisionModelMeta = json.decodeFromString(serializer(), text)
    }
}
