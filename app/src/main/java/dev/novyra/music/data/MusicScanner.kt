package dev.novyra.music.data

import android.content.Context
import android.net.Uri
import java.io.IOException
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Scans audio files indexed by Android MediaStore.
 *
 * Files collection is used instead of Audio.Media so that audio downloads in shared
 * Downloads folders are not accidentally excluded just because IS_MUSIC is false.
 * Private app-specific folders remain protected by Android scoped storage.
 */
class MusicScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun scan(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<TrackEntity>()
        val collection = MediaStore.Files.getContentUri("external")

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.Audio.AudioColumns.TITLE,
            MediaStore.Audio.AudioColumns.ARTIST,
            MediaStore.Audio.AudioColumns.ALBUM,
            MediaStore.Audio.AudioColumns.COMPOSER,
            MediaStore.Audio.AudioColumns.DURATION,
            MediaStore.MediaColumns.DATA,
            MediaStore.Audio.AudioColumns.ALBUM_ID,
            MediaStore.MediaColumns.DATE_ADDED
        )

        val supportedExtensions = listOf(
            "mp3", "m4a", "m4b", "m4p", "aac", "flac", "wav", "wave",
            "ogg", "oga", "opus", "amr", "awb", "3gp", "3gpp", "mp4",
            "mka", "mkv", "webm", "aiff", "aif", "aifc", "ac3", "eac3",
            "ec3", "dts", "mid", "midi", "wma"
        )
        val extensionSelection = supportedExtensions.joinToString(" OR ") {
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        }
        val selection = """
            (${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?
             OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE ?
             OR ($extensionSelection))
        """.trimIndent().replace("\n", " ")

        val args = buildList {
            add(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString())
            add("audio/%")
            supportedExtensions.forEach { add("%.$it") }
        }.toTypedArray()

        val cursor = context.contentResolver.query(
            collection,
            projection,
            selection,
            args,
            "${MediaStore.Audio.AudioColumns.TITLE} COLLATE NOCASE ASC"
        ) ?: throw IOException("MediaStore did not return a cursor")

        cursor.use {
            val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
            val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM)
            val composerCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.COMPOSER)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.DURATION)
            val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.AudioColumns.ALBUM_ID)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)

            var scannedRows = 0
            while (cursor.moveToNext()) {
                if (scannedRows++ % 128 == 0) currentCoroutineContext().ensureActive()
                if (idCol < 0) continue
                val mediaId = cursor.getLong(idCol)
                val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Unknown title" }

                fun value(column: Int, fallback: String): String =
                    if (column >= 0) cursor.getString(column)?.takeIf(String::isNotBlank) ?: fallback
                    else fallback

                val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                // Avoid listing arbitrary non-audio files matched only by a loose filename.
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                val extension = displayName.substringAfterLast('.', "").lowercase()
                val mediaType = if (mediaTypeCol >= 0) cursor.getInt(mediaTypeCol) else -1
                // A video container may also carry an audio stream. Do not list videos as tracks.
                if (mime.startsWith("video/") || mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) continue
                if (!mime.startsWith("audio/") &&
                    mediaType != MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO &&
                    extension !in supportedExtensions
                ) continue

                rows += TrackEntity(
                    mediaId = mediaId,
                    title = value(titleCol, fallbackTitle),
                    artist = value(artistCol, "Unknown artist"),
                    album = value(albumCol, "Unknown album"),
                    composer = value(composerCol, ""),
                    genre = "",
                    durationMs = duration,
                    contentUri = Uri.withAppendedPath(collection, mediaId.toString()).toString(),
                    albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L,
                    folderPath = path.substringBeforeLast('/', "Downloads"),
                    dateAddedSeconds = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                )
            }
        }
        rows.distinctBy { it.mediaId }
    }
}
