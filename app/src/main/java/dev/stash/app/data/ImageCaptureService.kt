package dev.stash.app.data

import android.net.Uri
import dev.stash.app.data.ocr.OcrEngine
import dev.stash.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Image capture pipeline: import -> insert row (fast, user sees "Saved") -> OCR in the background
 * on the application scope, so it keeps running after the share sheet closes.
 */
@Singleton
class ImageCaptureService @Inject constructor(
    private val repo: ItemRepository,
    private val store: ImageStore,
    private val ocr: OcrEngine,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** Returns the new item id, or null if the image could not be read. */
    suspend fun capture(uri: Uri, boardId: Long? = null): Long? {
        val imported = store.import(uri) ?: return null
        val id = repo.captureImage(imported.fileName, boardId)
        scope.launch {
            try {
                repo.applyOcr(id, ocr.recognize(imported.bitmap))
            } catch (e: Exception) {
                // OCR is best-effort: the image is already saved.
            } finally {
                imported.bitmap.recycle()
            }
        }
        return id
    }
}
