package com.raghu.croptriage.core.model

/**
 * Sharpness of a grayscale image: the variance of its Laplacian (4-neighbour kernel). Sharp leaf photos
 * have strong edges and score high; motion blur and out-of-focus shots score low. Runs on the camera's
 * luma (Y) plane, so no colour conversion and no OpenCV.
 *
 * [luma] is row-major with [rowStride] bytes per row (camera planes are often padded). [step] samples
 * every n-th pixel to keep this cheap enough to run on every preview frame.
 */
fun laplacianVariance(luma: ByteArray, width: Int, height: Int, rowStride: Int = width, step: Int = 2): Double {
    require(width >= 3 && height >= 3) { "image too small" }
    fun px(x: Int, y: Int) = luma[y * rowStride + x].toInt() and 0xFF
    var n = 0
    var sum = 0.0
    var sumSq = 0.0
    var y = 1
    while (y < height - 1) {
        var x = 1
        while (x < width - 1) {
            val lap = (px(x - 1, y) + px(x + 1, y) + px(x, y - 1) + px(x, y + 1) - 4 * px(x, y)).toDouble()
            sum += lap
            sumSq += lap * lap
            n++
            x += step
        }
        y += step
    }
    val mean = sum / n
    return sumSq / n - mean * mean
}
