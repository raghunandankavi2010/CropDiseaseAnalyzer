package com.raghu.croptriage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurScoreTest {
    private val w = 64
    private val h = 64

    @Test fun flatImageHasZeroVariance() {
        assertEquals(0.0, laplacianVariance(ByteArray(w * h) { 128.toByte() }, w, h, step = 1), 1e-9)
    }

    @Test fun checkerboardIsSharperThanSmoothGradient() {
        val sharp = ByteArray(w * h) { i -> if (((i % w) / 4 + (i / w) / 4) % 2 == 0) 0 else 255.toByte() }
        val smooth = ByteArray(w * h) { i -> ((i % w) * 4).toByte() }
        assertTrue(laplacianVariance(sharp, w, h) > 100 * laplacianVariance(smooth, w, h) + 1)
    }

    @Test fun respectsRowStridePadding() {
        val stride = w + 16
        val padded = ByteArray(stride * h) { i -> if (i % stride >= w) 255.toByte() else 128.toByte() }
        assertEquals(0.0, laplacianVariance(padded, w, h, rowStride = stride, step = 1), 1e-9)
    }
}
