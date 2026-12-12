package dev.stash.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.stash.app.util.sampleSizeFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Copies shared images into app-private storage (downscaled JPEG) so items survive the source app. */
@Singleton
class ImageStore @Inject constructor(@ApplicationContext private val context: Context) {

    data class Imported(val fileName: String, val bitmap: Bitmap)

    suspend fun import(uri: Uri): Imported? = withContext(Dispatchers.IO) {
        runCatching<Imported?> {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_SIDE)
            }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@runCatching null
            val rotation = resolver.openInputStream(uri)?.use { exifRotation(it) } ?: 0
            if (rotation != 0) {
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                if (rotated != bmp) bmp.recycle()
                bmp = rotated
            }
            if (bmp.hasAlpha()) { // JPEG has no alpha: flatten onto white so dark text stays readable
                val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
                bmp.recycle()
                bmp = flat
            }
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val name = "${UUID.randomUUID()}.jpg"
            File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            Imported(name, bmp)
        }.getOrNull()
    }

    /** Deletes image files no item references. Skips recent files so in-flight imports and undo are safe. */
    fun purgeOrphans(keep: Set<String>, olderThanMs: Long = 3_600_000L) {
        val cutoff = System.currentTimeMillis() - olderThanMs
        File(context.filesDir, DIR).listFiles()?.forEach { f ->
            if (f.name !in keep && f.lastModified() < cutoff) f.delete()
        }
    }

    private fun exifRotation(stream: InputStream): Int =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    companion object {
        const val DIR = "images"
        const val MAX_SIDE = 2048
        fun file(context: Context, name: String) = File(File(context.filesDir, DIR), name)
    }
}
