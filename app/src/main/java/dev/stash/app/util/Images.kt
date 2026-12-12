package dev.stash.app.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.max

/** Smallest power-of-two sample size so that the longest side ends up <= [maxPx]. */
fun sampleSizeFor(width: Int, height: Int, maxPx: Int): Int {
    var s = 1
    while (max(width, height) / s > maxPx) s *= 2
    return s
}

/** Decodes [file] downsampled so its longest side is about [maxPx]. Returns null if unreadable. */
fun decodeSampled(file: File, maxPx: Int): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxPx) }
    return BitmapFactory.decodeFile(file.path, opts)
}
