package com.raghu.croptriage.core.model

import kotlin.math.exp

/**
 * Temperature-scaled softmax. The model outputs raw logits; dividing by [temperature] (fitted on the
 * validation set, shipped in the model's metadata) turns them into probabilities that match how often
 * the model is actually right. T > 1 softens overconfident scores.
 */
fun softmax(logits: FloatArray, temperature: Float = 1f): FloatArray {
    require(temperature > 0f) { "temperature must be positive" }
    val scaled = FloatArray(logits.size) { logits[it] / temperature }
    val max = scaled.maxOrNull() ?: return FloatArray(0)
    val exps = FloatArray(scaled.size) { exp((scaled[it] - max).toDouble()).toFloat() } // minus max: no overflow
    val sum = exps.sum()
    return FloatArray(exps.size) { exps[it] / sum }
}

/** The [k] most likely classes, highest first. */
fun topK(probabilities: FloatArray, labels: List<String>, k: Int): List<Prediction> {
    require(probabilities.size == labels.size) { "got ${probabilities.size} scores for ${labels.size} labels" }
    return probabilities.indices.sortedByDescending { probabilities[it] }.take(k).map { Prediction(labels[it], probabilities[it]) }
}
