package dev.novyra.music.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.util.Locale

// ---------- drag to reorder (used by the queue and by playlists) ----------

/**
 * Moves one row of a LazyColumn by dragging its handle. While dragging, only the local [display]
 * list changes. When the finger lifts, [commit] is called once with the start and end index.
 */
internal class ReorderController<T>(
    private val source: List<T>,
    private val keyOf: (T) -> Any,
    private val listState: LazyListState,
    private val commit: (Int, Int) -> Unit
) {
    var display by mutableStateOf(source)
        private set
    var draggedKey by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var startIndex = -1

    fun start(key: Any) {
        draggedKey = key
        offset = 0f
        startIndex = display.indexOfFirst { keyOf(it) == key }
    }

    fun drag(dy: Float) {
        val key = draggedKey ?: return
        offset += dy
        val from = display.indexOfFirst { keyOf(it) == key }
        if (from < 0) return
        val infos = listState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == key } ?: return
        // The list has not been laid out with the last swap yet: wait for the next frame.
        if (me.index != from) return
        val center = me.offset + me.size / 2f + offset
        val target = infos.firstOrNull { it.key != key && center >= it.offset && center <= it.offset + it.size } ?: return
        val to = display.indexOfFirst { keyOf(it) == target.key }
        if (to < 0 || to == from) return
        val newOffset = if (to > from) target.offset + target.size - me.size else target.offset
        display = display.toMutableList().apply { add(to, removeAt(from)) }
        // Keep the dragged row under the finger after its layout position changed.
        offset += me.offset - newOffset
    }

    fun end() {
        val key = draggedKey
        if (key != null) {
            val to = display.indexOfFirst { keyOf(it) == key }
            if (startIndex >= 0 && to >= 0 && to != startIndex) commit(startIndex, to)
        }
        draggedKey = null
        offset = 0f
    }

    fun cancel() {
        display = source
        draggedKey = null
        offset = 0f
    }
}

@Composable
internal fun <T> rememberReorder(
    items: List<T>,
    keyOf: (T) -> Any,
    listState: LazyListState,
    onMove: (Int, Int) -> Unit
): ReorderController<T> {
    val latestMove by rememberUpdatedState(onMove)
    return remember(items, listState) { ReorderController(items, keyOf, listState) { a, b -> latestMove(a, b) } }
}

internal fun <T> Modifier.dragHandle(ctrl: ReorderController<T>, key: Any): Modifier =
    pointerInput(ctrl, key) {
        detectDragGestures(
            onDragStart = { ctrl.start(key) },
            onDragEnd = { ctrl.end() },
            onDragCancel = { ctrl.cancel() },
            onDrag = { change, amount -> change.consume(); ctrl.drag(amount.y) }
        )
    }

internal fun <T> Modifier.reorderRow(ctrl: ReorderController<T>, key: Any): Modifier =
    if (ctrl.draggedKey == key) zIndex(1f).graphicsLayer { translationY = ctrl.offset } else this

// ---------- queue ----------

internal data class QueueEntry(
    val uid: String,
    val mediaId: Long,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    val durationMs: Long?
)

@Composable
internal fun QueueScreen(
    entries: List<QueueEntry>,
    currentIndex: Int,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onClearUpcoming: () -> Unit
) {
    val listState = rememberLazyListState()
    val ctrl = rememberReorder(entries, { it.uid }, listState, onMove)
    val currentUid = entries.getOrNull(currentIndex)?.uid
    val surface = MaterialTheme.colorScheme.background
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = .14f)

    Column(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("Queue", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${entries.size} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onClearUpcoming, enabled = currentIndex in 0 until entries.size - 1) { Text("Clear upcoming") }
        }
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "The queue is empty. Play a song or use Add to queue.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                items(ctrl.display, key = { it.uid }) { entry ->
                    val rowColor = when {
                        ctrl.draggedKey == entry.uid -> surface
                        entry.uid == currentUid -> highlight
                        else -> Color.Transparent
                    }
                    Row(
                        Modifier.fillMaxWidth().reorderRow(ctrl, entry.uid).background(rowColor, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.DragHandle, "Reorder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp).dragHandle(ctrl, entry.uid).padding(8.dp)
                        )
                        Box(Modifier.weight(1f)) {
                            TrackCard(
                                title = entry.title,
                                subtitle = entry.artist,
                                duration = entry.durationMs,
                                composer = "",
                                mediaId = entry.mediaId,
                                artworkUri = entry.artworkUri,
                                onClick = { entries.indexOfFirst { it.uid == entry.uid }.takeIf { it >= 0 }?.let(onPlayAt) },
                                onMore = null
                            )
                        }
                        IconButton(
                            onClick = { entries.indexOfFirst { it.uid == entry.uid }.takeIf { it >= 0 }?.let(onRemove) },
                            modifier = Modifier.size(36.dp)
                        ) { Icon(Icons.Default.Close, "Remove from queue", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

// ---------- playback speed ----------

@Composable
internal fun SpeedDialog(
    speed: Float,
    pitchLinked: Boolean,
    onSpeed: (Float) -> Unit,
    onPitchLinked: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playback speed") },
        text = {
            Column {
                Text(String.format(Locale.US, "%.2fx", speed), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Slider(
                    value = speed,
                    onValueChange = { onSpeed(Math.round(it * 20) / 20f) },
                    valueRange = 0.5f..2f,
                    steps = 29
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { onSpeed(0.75f) }) { Text("0.75x") }
                    TextButton(onClick = { onSpeed(1f) }) { Text("1x") }
                    TextButton(onClick = { onSpeed(1.25f) }) { Text("1.25x") }
                    TextButton(onClick = { onSpeed(1.5f) }) { Text("1.5x") }
                    TextButton(onClick = { onSpeed(1.25f); onPitchLinked(true) }) { Text("Nightcore") }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pitch follows speed", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "On: faster and higher, like nightcore. Off: only the tempo changes.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(checked = pitchLinked, onCheckedChange = onPitchLinked)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = { onSpeed(1f); onPitchLinked(false) }) { Text("Reset") } }
    )
}
