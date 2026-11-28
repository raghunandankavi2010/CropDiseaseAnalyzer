package com.raghu.croptriage.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes a local JPEG off the main thread at roughly [targetPx] (no image library needed for local files). */
@Composable
fun rememberLocalImage(path: String, targetPx: Int): State<ImageBitmap?> = produceState<ImageBitmap?>(null, path, targetPx) {
    value = withContext(Dispatchers.IO) { decodeSampled(path, targetPx)?.asImageBitmap() }
}

fun decodeSampled(path: String, targetPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}
