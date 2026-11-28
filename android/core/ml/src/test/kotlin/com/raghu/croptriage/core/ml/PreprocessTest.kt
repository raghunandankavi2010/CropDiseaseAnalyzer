package com.raghu.croptriage.core.ml

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PreprocessTest {
    @Test fun rawRangeKeepsPixelValuesInRgbOrder() {
        val red = 0xFFFF0000.toInt()
        val mixed = 0xFF102030.toInt()
        assertArrayEquals(floatArrayOf(255f, 0f, 0f, 16f, 32f, 48f), LeafClassifier.pixelsToInput(intArrayOf(red, mixed), "0_255"), 0f)
    }

    @Test fun minusOneToOneRange() {
        val out = LeafClassifier.pixelsToInput(intArrayOf(0xFF00FF80.toInt()), "minus1_1")
        assertEquals(-1f, out[0], 1e-6f)
        assertEquals(1f, out[1], 1e-6f)
    }

    @Test fun thinkBlockIsRemoved() {
        assertEquals("Spray in the morning.", SlmEngine.clean("<think>hmm</think> Spray in the morning."))
        assertEquals("", SlmEngine.clean("<think>unfinished"))
    }
}
