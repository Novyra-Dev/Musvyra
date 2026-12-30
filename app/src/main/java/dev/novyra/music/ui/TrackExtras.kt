package dev.novyra.music.ui

import androidx.compose.ui.graphics.graphicsLayer
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.novyra.music.data.TrackEntity
import org.json.JSONObject

// ---------- synced lyrics (.lrc) ----------

internal data class LrcLine(val timeMs: Long, val text: String)

/** Parses [mm:ss.xx] lines, several timestamps per line, and an optional [offset:+/-ms] tag. */
internal fun parseLrc(raw: String): List<LrcLine> {
    val text = raw.removePrefix("\uFEFF")
    val offset = Regex("""\[offset:\s*([+-]?\d+)\]""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val tag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
    val lines = mutableListOf<LrcLine>()
    text.lineSequence().forEach { line ->
        val tags = tag.findAll(line).toList()
        if (tags.isEmpty()) return@forEach
        val lyric = line.substring(tags.last().range.last + 1).trim()
        tags.forEach { m ->
            val minutes = m.groupValues[1].toLong()
            val seconds = m.groupValues[2].toLong()
            val fraction = m.groupValues[3]
            val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
            val time = (minutes * 60 + seconds) * 1000 + millis + offset
            lines += LrcLine(time.coerceAtLeast(0L), lyric)
        }
    }
    return lines.sortedBy { it.timeMs }
}

/** Index of the line that is playing at [positionMs], or -1 before the first line. */
internal fun activeLyricIndex(lines: List<LrcLine>, positionMs: Long): Int = lines.indexOfLast { it.timeMs <= positionMs }

internal fun readLyricsFile(context: Context, uri: String?): List<LrcLine> {
    if (uri.isNullOrBlank()) return emptyList()
    return runCatching {
        context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.bufferedReader(Charsets.UTF_8).readText() }.orEmpty()
    }.map { parseLrc(it) }.getOrDefault(emptyList())
}

// ---------- info edits kept inside Musvyra (the audio file itself is never changed) ----------

internal data class TrackOverride(val title: String, val artist: String, val album: String)

internal fun applyOverride(track: TrackEntity, override: TrackOverride?): TrackEntity =
    if (override == null) track
    else track.copy(
        title = override.title.ifBlank { track.title },
        artist = override.artist.ifBlank { track.artist },
        album = override.album.ifBlank { track.album }
    )

internal fun parseOverrides(raw: String?): Map<Long, TrackOverride> = runCatching {
    val obj = JSONObject(raw ?: "{}")
    obj.keys().asSequence().associate { key ->
        val v = obj.getJSONObject(key)
        key.toLong() to TrackOverride(v.optString("t"), v.optString("a"), v.optString("l"))
    }
}.getOrDefault(emptyMap())

internal fun encodeOverrides(map: Map<Long, TrackOverride>): String {
    val obj = JSONObject()
    map.forEach { (id, v) ->
        obj.put(id.toString(), JSONObject().put("t", v.title).put("a", v.artist).put("l", v.album))
    }
    return obj.toString()
}

internal fun parseLyricUris(raw: String?): Map<Long, String> = runCatching {
    val obj = JSONObject(raw ?: "{}")
    obj.keys().asSequence().associate { it.toLong() to obj.getString(it) }
}.getOrDefault(emptyMap())

internal fun encodeLyricUris(map: Map<Long, String>): String {
    val obj = JSONObject()
    map.forEach { (id, uri) -> obj.put(id.toString(), uri) }
    return obj.toString()
}

// ---------- screens and dialogs ----------

@Composable
internal fun LyricsScreen(
    track: TrackEntity?,
    lines: List<LrcLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit
) {
    val active = activeLyricIndex(lines, positionMs)
    val listState = rememberLazyListState()
    LaunchedEffect(active) {
        if (active >= 0) listState.animateScrollToItem(active, scrollOffset = -160)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Lyrics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(track?.title.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (lines.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    "No lyrics for this song yet. Choose a .lrc file to add synced lyrics.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp)
                )
                Button(onClick = onAdd, enabled = track != null) { Text("Choose .lrc file") }
            }
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 160.dp)) {
                itemsIndexed(lines) { index, line ->
                    val zoom by androidx.compose.animation.core.animateFloatAsState(
                        if (index == active && LocalMotion.current) 1.12f else 1f, label = "lyric"
                    )
                    Text(
                        line.text.ifBlank { "♪" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (index == active) FontWeight.Bold else FontWeight.Normal,
                        color = if (index == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = zoom; scaleY = zoom; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                            .clickable { onSeek(line.timeMs) }.padding(vertical = 10.dp).padding(end = 32.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun MetadataEditDialog(
    track: TrackEntity,
    saved: TrackOverride?,
    onSave: (TrackOverride) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(track.mediaId) { mutableStateOf(saved?.title ?: track.title) }
    var artist by remember(track.mediaId) { mutableStateOf(saved?.artist ?: track.artist) }
    var album by remember(track.mediaId) { mutableStateOf(saved?.album ?: track.album) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true)
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Changes are saved only inside Musvyra. The audio file on your phone is not changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(TrackOverride(title.trim(), artist.trim(), album.trim())) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
