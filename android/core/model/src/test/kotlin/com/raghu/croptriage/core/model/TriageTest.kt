package com.raghu.croptriage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriageTest {
    @Test fun confidentKnownClassIsAnswered() {
        val d = triage(listOf(Prediction("tomato_late_blight", 0.91f), Prediction("tomato_early_blight", 0.05f)), 0.7f)
        assertEquals(TriageDecision.Confident(Prediction("tomato_late_blight", 0.91f)), d)
    }

    @Test fun lowConfidenceGoesToExpert() {
        val d = triage(listOf(Prediction("tomato_late_blight", 0.55f)), 0.7f)
        assertEquals(TriageDecision.Uncertain(TriageDecision.Reason.LOW_CONFIDENCE), d)
    }

    @Test fun unknownGoesToExpertEvenWhenConfident() {
        val d = triage(listOf(Prediction(UNKNOWN_LABEL, 0.99f)), 0.7f)
        assertEquals(TriageDecision.Uncertain(TriageDecision.Reason.UNKNOWN_CLASS), d)
    }

    @Test fun thresholdIsInclusive() {
        assertTrue(triage(listOf(Prediction("tomato_healthy", 0.7f)), 0.7f) is TriageDecision.Confident)
    }

    @Test fun emptyIsUncertain() {
        assertTrue(triage(emptyList(), 0.7f) is TriageDecision.Uncertain)
    }
}
