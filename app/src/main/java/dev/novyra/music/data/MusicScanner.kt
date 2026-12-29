package dev.novyra.music.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Reads audio rows from Android's dedicated Audio.Media collection.
 * This is more reliable across Android releases than querying the generic Files table,
 * whose MEDIA_TYPE/MIME_TYPE columns can vary by provider and device vendor.
 */
class MusicScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun scan(selectedTreeUris: List<String> = emptyList()): List<TrackEntity> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.Audio.AudioColumns.TITLE,
            MediaStore.Audio.AudioColumns.ARTIST,
            MediaStore.Audio.AudioColumns.ALBUM,
            MediaStore.Audio.AudioColumns.COMPOSER,
            MediaStore.Audio.AudioColumns.DURATION,
            pathColumn,
            MediaStore.Audio.AudioColumns.ALBUM_ID,
            MediaStore.MediaColumns.DATE_ADDED
        )

        val rows = mutableListOf<TrackEntity>()
        val cursor = try {
            context.contentResolver.query(
                collection,
                projection,
                LIBRARY_SELECTION,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )
        } catch (error: Exception) {
            Log.e(TAG, "Audio.Media query failed", error)
            throw IOException("Unable to read audio library: ${error.message}", error)
        } ?: throw IOException("Android MediaStore returned no audio cursor")

        cursor.use { c ->
            val idCol = c.getColumnIndex(MediaStore.Audio.Media._ID)
            val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val titleCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.TITLE)
            val artistCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
            val albumCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM)
            val composerCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.COMPOSER)
            val durationCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.DURATION)
            val pathCol = c.getColumnIndex(pathColumn)
            val albumIdCol = c.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM_ID)
            val dateAddedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)

            if (idCol < 0) throw IOException("MediaStore audio ID column is unavailable")
            var scannedRows = 0
            while (c.moveToNext()) {
                if (scannedRows++ % 128 == 0) currentCoroutineContext().ensureActive()
                val mediaId = c.getLong(idCol)
                val displayName = if (nameCol >= 0) c.getString(nameCol).orEmpty() else ""
                val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Unknown title" }
                fun value(column: Int, fallback: String): String =
                    if (column >= 0) c.getString(column)?.takeIf(String::isNotBlank) ?: fallback else fallback

                val storedPath = if (pathCol >= 0) c.getString(pathCol).orEmpty() else ""
                val folderPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    storedPath.trim('/')
                } else {
                    storedPath.substringBeforeLast('/', "").trim('/')
                }.ifBlank { "Unknown folder" }

                rows += TrackEntity(
                    mediaId = mediaId,
                    title = value(titleCol, fallbackTitle),
                    artist = value(artistCol, "Unknown artist"),
                    album = value(albumCol, "Unknown album"),
                    composer = value(composerCol, ""),
                    genre = "",
                    durationMs = if (durationCol >= 0) c.getLong(durationCol) else 0L,
                    contentUri = Uri.withAppendedPath(collection, mediaId.toString()).toString(),
                    albumId = if (albumIdCol >= 0) c.getLong(albumIdCol) else 0L,
                    folderPath = folderPath,
                    dateAddedSeconds = if (dateAddedCol >= 0) c.getLong(dateAddedCol) else 0L
                )
            }
        }

        val uniqueRows = rows.distinctBy { it.mediaId }
        if (selectedTreeUris.isEmpty()) return@withContext uniqueRows

        // SAF tree IDs can include a volume prefix and a subfolder. Keep the full
        // relative path so choosing Music/Rock does not accidentally select Music/Jazz.
        val selectedPaths = selectedTreeUris.mapNotNull { raw ->
            runCatching {
                val treeId = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(raw))
                treeId.substringAfter(':', treeId).trim('/').replace('\\', '/')
            }.getOrNull()?.takeIf(String::isNotBlank)
        }
        if (selectedPaths.isEmpty()) return@withContext uniqueRows

        val filtered = uniqueRows.filter { row ->
            val path = row.folderPath.trim('/').replace('\\', '/')
            selectedPaths.any { selected ->
                path.equals(selected, ignoreCase = true) ||
                    path.startsWith("$selected/", ignoreCase = true) ||
                    path.contains("/$selected/", ignoreCase = true) ||
                    path.endsWith("/$selected", ignoreCase = true) ||
                    // SAF IDs sometimes omit the storage volume prefix while RELATIVE_PATH includes it.
                    path.substringAfter('/', path).equals(selected.substringAfter('/', selected), ignoreCase = true)
            }
        }
        // SAF document IDs and MediaStore RELATIVE_PATH are not formatted consistently
        // by every OEM. Never make the whole library disappear due to a path mismatch.
        if (filtered.isEmpty() && uniqueRows.isNotEmpty()) {
            Log.w(TAG, "Selected-folder matching returned 0 of ${uniqueRows.size}; showing full library as safe fallback")
            uniqueRows
        } else filtered
    }

    private companion object {
        const val TAG = "MusvyraScanner"

        // System sounds (ringtones, notification tones, alarms) are audio files too, but they do not
        // belong in a music library. Files that are still being written (IS_PENDING) are skipped as well.
        // A column can be NULL on older devices, so a missing flag counts as "not set".
        private fun notFlagged(column: String) = "($column = 0 OR $column IS NULL)"

        val LIBRARY_SELECTION: String = buildList {
            add(notFlagged(MediaStore.Audio.AudioColumns.IS_RINGTONE))
            add(notFlagged(MediaStore.Audio.AudioColumns.IS_NOTIFICATION))
            add(notFlagged(MediaStore.Audio.AudioColumns.IS_ALARM))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(notFlagged(MediaStore.MediaColumns.IS_PENDING))
        }.joinToString(" AND ")
    }
}
