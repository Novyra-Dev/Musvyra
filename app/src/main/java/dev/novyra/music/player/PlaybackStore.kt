package dev.novyra.music.player

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/** Remembers the queue, position, shuffle and repeat between app launches. */
internal class PlaybackStore(context: Context) {
    private val prefs = context.getSharedPreferences("musvyra_playback", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.filesDir, "queue.json"))
    private val writer = Executors.newSingleThreadExecutor()

    fun saveQueue(player: Player) {
        // An empty player (starting up or shutting down) must not erase the saved queue.
        if (player.mediaItemCount == 0) return
        val items = List(player.mediaItemCount) { player.getMediaItemAt(it) }
        writer.execute {
            val array = JSONArray()
            items.forEach { item ->
                val uri = item.localConfiguration?.uri ?: return@forEach
                val data = item.mediaMetadata
                array.put(JSONObject()
                    .put("id", item.mediaId).put("uri", uri.toString())
                    .put("title", data.title?.toString()).put("artist", data.artist?.toString())
                    .put("album", data.albumTitle?.toString()).put("art", data.artworkUri?.toString()))
            }
            val out = runCatching { file.startWrite() }.getOrNull() ?: return@execute
            runCatching { out.write(array.toString().toByteArray()) }
                .onSuccess { file.finishWrite(out) }
                .onFailure { file.failWrite(out) }
        }
    }

    fun saveState(player: Player) {
        val edit = prefs.edit()
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putInt("repeat", player.repeatMode)
        if (player.mediaItemCount > 0) {
            edit.putInt("index", player.currentMediaItemIndex)
                .putString("id", player.currentMediaItem?.mediaId)
                .putLong("position", player.currentPosition.coerceAtLeast(0L))
        }
        edit.apply()
    }

    fun restore(player: Player) {
        player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
        player.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
        val items = runCatching {
            val array = JSONArray(String(file.readFully()))
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                fun text(key: String) = if (o.has(key)) o.getString(key) else null
                MediaItem.Builder().setMediaId(o.getString("id")).setUri(Uri.parse(o.getString("uri")))
                    .setMediaMetadata(MediaMetadata.Builder()
                        .setTitle(text("title")).setArtist(text("artist")).setAlbumTitle(text("album"))
                        .setArtworkUri(text("art")?.let(Uri::parse)).build())
                    .build()
            }
        }.getOrDefault(emptyList())
        if (items.isEmpty()) return
        val id = prefs.getString("id", null)
        var index = prefs.getInt("index", 0).coerceIn(0, items.lastIndex)
        if (items[index].mediaId != id) index = items.indexOfFirst { it.mediaId == id }.coerceAtLeast(0)
        val position = if (items[index].mediaId == id) prefs.getLong("position", 0L) else 0L
        player.setMediaItems(items, index, position)
        player.prepare()
    }

    fun close() = writer.shutdown()
}
