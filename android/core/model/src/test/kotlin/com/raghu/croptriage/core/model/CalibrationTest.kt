package com.raghu.croptriage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationTest {
    @Test fun softmaxSumsToOne() {
        val p = softmax(floatArrayOf(2f, 1f, 0.1f))
        assertEquals(1f, p.sum(), 1e-5f)
        assertTrue(p[0] > p[1] && p[1] > p[2])
    }

    @Test fun higherTemperatureLowersTopConfidence() {
        val logits = floatArrayOf(5f, 1f, 0f)
        assertTrue(softmax(logits, 2f)[0] < softmax(logits, 1f)[0])
    }

    @Test fun largeLogitsDoNotOverflow() {
        val p = softmax(floatArrayOf(1000f, 999f))
        assertEquals(1f, p.sum(), 1e-5f)
        assertTrue(p.none { it.isNaN() })
    }

    @Test fun topKSortsAndLabels() {
        val top = topK(floatArrayOf(0.1f, 0.7f, 0.2f), listOf("a", "b", "c"), 2)
        assertEquals(listOf("b", "c"), top.map { it.label })
    }
}
