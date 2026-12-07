package dev.novyra.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.novyra.music.data.TrackEntity
import org.json.JSONArray
import org.json.JSONObject

internal data class Playlist(val name: String, val ids: List<Long>)

// ---------- small persistence helpers (kept in SharedPreferences as plain text / JSON) ----------

internal fun parseIds(raw: String?): List<Long> =
    raw.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }

internal fun parseCounts(raw: String?): Map<Long, Int> =
    raw.orEmpty().split(',').mapNotNull { part ->
        val bits = part.split(':')
        val id = bits.getOrNull(0)?.toLongOrNull()
        val count = bits.getOrNull(1)?.toIntOrNull()
        if (id != null && count != null) id to count else null
    }.toMap()

internal fun countsToString(counts: Map<Long, Int>): String =
    counts.entries.joinToString(",") { "${it.key}:${it.value}" }

internal fun parsePlaylists(raw: String?): List<Playlist> = runCatching {
    val array = JSONArray(raw ?: "[]")
    (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val ids = item.getJSONArray("ids")
        Playlist(item.getString("name"), (0 until ids.length()).map { ids.getLong(it) })
    }
}.getOrDefault(emptyList())

internal fun playlistsToString(playlists: List<Playlist>): String {
    val array = JSONArray()
    playlists.forEach { playlist ->
        val ids = JSONArray()
        playlist.ids.forEach { ids.put(it) }
        array.put(JSONObject().put("name", playlist.name).put("ids", ids))
    }
    return array.toString()
}

// ---------- home screen ----------

private class HomeTileData(
    val label: String,
    val count: Int,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit
)

@Composable
internal fun HomeScreen(
    libraryCount: Int,
    folderCount: Int,
    favoriteCount: Int,
    recentCount: Int,
    mostCount: Int,
    playlists: List<Playlist>,
    onLibrary: () -> Unit,
    onFolders: () -> Unit,
    onFavorites: () -> Unit,
    onRecent: () -> Unit,
    onMost: () -> Unit,
    onPlaylist: (Playlist) -> Unit,
    onNewPlaylist: () -> Unit
) {
    val tiles = listOf(
        HomeTileData("LIBRARY", libraryCount, Icons.Default.MusicNote, Color(0xFF3D7BCB), onLibrary),
        HomeTileData("FOLDER", folderCount, Icons.Default.Folder, Color(0xFFCB7F4E), onFolders),
        HomeTileData("FAVORITE", favoriteCount, Icons.Default.Favorite, Color(0xFFCF7F7F), onFavorites),
        HomeTileData("RECENT PLAY", recentCount, Icons.Default.History, Color(0xFF6FA3C4), onRecent),
        HomeTileData("MOST PLAY", mostCount, Icons.Default.GraphicEq, Color(0xFFA77BC8), onMost)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile -> HomeTile(tile, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "PLAYLISTS (${playlists.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onNewPlaylist) { Icon(Icons.Default.Add, "New playlist") }
        }
        if (playlists.isEmpty()) {
            Text(
                "No playlists yet. Tap + to create one, then add songs with the ⋮ button.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
        playlists.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { playlist -> PlaylistTile(playlist, Modifier.weight(1f)) { onPlaylist(playlist) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HomeTile(tile: HomeTileData, modifier: Modifier) {
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(tile.color).clickable(onClick = tile.onClick)
    ) {
        Text(
            tile.count.toString(), color = Color.White, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp)
        )
        Icon(tile.icon, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(50.dp))
        Text(
            tile.label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp, start = 4.dp, end = 4.dp)
        )
    }
}

@Composable
private fun PlaylistTile(playlist: Playlist, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF6FA3C4)).clickable(onClick = onClick)
    ) {
        Text(
            playlist.ids.size.toString(), color = Color.White, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp)
        )
        Icon(Icons.Default.QueueMusic, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(50.dp))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x66000000)).padding(vertical = 9.dp, horizontal = 6.dp)) {
            Text(
                playlist.name, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------- favorites / recent / most played / one playlist ----------

@Composable
internal fun CollectionScreen(
    title: String,
    tracks: List<TrackEntity>,
    emptyText: String,
    onBack: () -> Unit,
    onPlay: (TrackEntity) -> Unit,
    onMore: (TrackEntity) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${tracks.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete playlist") }
        }
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(tracks, key = { it.mediaId }) { track ->
                    TrackCard(
                        title = track.title,
                        subtitle = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString("  ·  "),
                        duration = track.durationMs,
                        composer = "",
                        mediaId = track.mediaId,
                        artworkUri = albumArtworkUri(track.albumId),
                        onClick = { onPlay(track) },
                        onMore = { onMore(track) }
                    )
                }
            }
        }
    }
}

// ---------- dialogs ----------

@Composable
internal fun TrackOptionsDialog(
    track: TrackEntity,
    favorite: Boolean,
    inPlaylist: String?,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                TextButton(onClick = { onFavorite(); onDismiss() }) {
                    Text(if (favorite) "Remove from favorites" else "Add to favorites")
                }
                TextButton(onClick = onAddToPlaylist) { Text("Add to playlist") }
                if (inPlaylist != null) {
                    TextButton(onClick = { onRemoveFromPlaylist(); onDismiss() }) { Text("Remove from $inPlaylist") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
internal fun PlaylistPickerDialog(
    playlists: List<Playlist>,
    trackId: Long,
    onPick: (Playlist) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = onNew) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("New playlist")
                }
                playlists.forEach { playlist ->
                    TextButton(onClick = { onPick(playlist) }) {
                        Text(if (trackId in playlist.ids) "${playlist.name}  ✓" else playlist.name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun NewPlaylistDialog(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                label = { Text("Name") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim()) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
