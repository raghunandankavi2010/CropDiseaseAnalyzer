package com.raghu.croptriage.core.model

import kotlinx.serialization.Serializable

/** One class the vision model can output, with its calibrated probability (0..1). */
@Serializable
data class Prediction(val label: String, val confidence: Float)

/** The label the model uses for "not a leaf / not a known disease". Always goes to an expert. */
const val UNKNOWN_LABEL = "unknown"

/** What the app does with a photo after the classifier has run. */
sealed interface TriageDecision {
    /** Sure enough to show the treatment card for [prediction]. */
    data class Confident(val prediction: Prediction) : TriageDecision

    /** Not sure: the photo is queued for an expert. */
    data class Uncertain(val reason: Reason) : TriageDecision

    enum class Reason { LOW_CONFIDENCE, UNKNOWN_CLASS }
}

/**
 * The triage rule from the design doc: answer locally only when the top class is a known class and its
 * calibrated confidence is at least [threshold]. [top] must be sorted, highest first.
 */
fun triage(top: List<Prediction>, threshold: Float): TriageDecision {
    val best = top.firstOrNull() ?: return TriageDecision.Uncertain(TriageDecision.Reason.LOW_CONFIDENCE)
    return when {
        best.label == UNKNOWN_LABEL -> TriageDecision.Uncertain(TriageDecision.Reason.UNKNOWN_CLASS)
        best.confidence < threshold -> TriageDecision.Uncertain(TriageDecision.Reason.LOW_CONFIDENCE)
        else -> TriageDecision.Confident(best)
    }
}
