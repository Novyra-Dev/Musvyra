package dev.novyra.music.ui

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.res.painterResource
import dev.novyra.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import dev.novyra.music.data.MusicScanner
import dev.novyra.music.data.TrackDao
import dev.novyra.music.data.TrackEntity
import dev.novyra.music.data.TrackSearchIndex
import dev.novyra.music.player.PlaybackService
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun NowPlayingScreen(
    track: TrackEntity?, playing: Boolean, artworkUri: Uri?,
    positionMs: Long, durationMs: Long, repeatMode: Int, shuffleOn: Boolean,
    favorite: Boolean, onFavorite: () -> Unit,
    speed: Float, onSpeed: () -> Unit, onQueue: () -> Unit,
    onSeek: (Long) -> Unit, onRepeat: () -> Unit, onShuffle: () -> Unit,
    onBack: () -> Unit, onPrevious: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
    onLyrics: () -> Unit = {},
    sleepLabel: String? = null, onSleep: () -> Unit = {},
    onArtist: () -> Unit = {}, onAlbum: () -> Unit = {}, onMore: () -> Unit = {}
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val total = durationMs.coerceAtLeast(track?.durationMs ?: 0L).coerceAtLeast(1L)
    val shown = (dragging ?: positionMs.toFloat()).coerceIn(0f, total.toFloat())
    val active = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.KeyboardArrowDown, "Back") }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(CircleShape).background(glass()), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSleep) { Icon(Icons.Default.Bedtime, "Sleep timer", tint = if (sleepLabel != null) active else idle) }
                IconButton(onClick = onSpeed) { Icon(Icons.Default.Speed, "Playback speed", tint = if (speed != 1f) active else idle) }
                IconButton(onClick = onMore, enabled = track != null) { Icon(Icons.Default.MoreHoriz, "More options") }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            val motion = LocalMotion.current
            val scale by animateFloatAsState(if (playing || !motion) 1f else 0.86f, spring(dampingRatio = 0.7f, stiffness = 200f), label = "cover")
            val side = minOf(maxWidth, maxHeight)
            Crossfade(artworkUri, animationSpec = tween(if (motion) 500 else 0), label = "art") { uri ->
                Cover(uri, Modifier.size(side).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(24.dp)))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(track?.title ?: "Nothing playing", Modifier.weight(1f).appear(track?.mediaId), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = onFavorite, enabled = track != null) {
                PopIcon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = if (favorite) active else idle)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf(track?.artist to onArtist, track?.album to onAlbum).forEach { (label, open) ->
                if (!label.isNullOrBlank()) Text(
                    "$label  \u203a", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f, fill = false).clip(CircleShape).background(glass()).clickable(onClick = open).padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
        sleepLabel?.let { Text("Sleep: $it", style = MaterialTheme.typography.labelSmall, color = active) }
        Spacer(Modifier.height(10.dp))
        DottedSeekBar(shown / total, track != null,
            onDrag = { dragging = it * total },
            onDone = { dragging?.let { onSeek(it.toLong()) }; dragging = null })
        Row(Modifier.fillMaxWidth()) {
            Text(formatDuration(shown.toLong()), style = MaterialTheme.typography.labelMedium, color = idle)
            Spacer(Modifier.weight(1f))
            Text("-" + formatDuration((total - shown.toLong()).coerceAtLeast(0L)), style = MaterialTheme.typography.labelMedium, color = idle)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onShuffle) { Icon(Icons.Default.Shuffle, "Shuffle", tint = if (shuffleOn) active else idle) }
            IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(34.dp)) }
            val press = remember { MutableInteractionSource() }
            FilledIconButton(
                onClick = onToggle, modifier = Modifier.size(70.dp).bounce(press), interactionSource = press,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background)
            ) { PopIcon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", Modifier.size(38.dp)) }
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Next", Modifier.size(34.dp)) }
            IconButton(onClick = onRepeat) {
                Icon(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat",
                    tint = if (repeatMode == Player.REPEAT_MODE_OFF) idle else active)
            }
        }
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(glass()).padding(4.dp)) {
            listOf("Player" to {}, "Lyrics" to onLyrics, "Up next" to onQueue).forEachIndexed { i, (label, open) ->
                Text(label, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).clip(CircleShape).background(if (i == 0) active.copy(alpha = .28f) else Color.Transparent)
                        .clickable(onClick = open).padding(vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun DottedSeekBar(fraction: Float, enabled: Boolean, onDrag: (Float) -> Unit, onDone: () -> Unit) {
    val color = MaterialTheme.colorScheme.onBackground
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    var pressed by remember { mutableStateOf(false) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumb by animateFloatAsState(if (pressed) 16f else 10f, label = "thumb")
    Canvas(
        Modifier.fillMaxWidth().height(36.dp)
            .pointerInput(enabled, rtl) {
                if (enabled) detectTapGestures { val f = (it.x / size.width).coerceIn(0f, 1f); drag(if (rtl) 1f - f else f); done() }
            }
            .pointerInput(enabled, rtl) {
                if (enabled) detectHorizontalDragGestures(onDragStart = { pressed = true }, onDragEnd = { pressed = false; done() }, onDragCancel = { pressed = false; done() }) { change, _ ->
                    val f = (change.position.x / size.width).coerceIn(0f, 1f); drag(if (rtl) 1f - f else f)
                }
            }
    ) {
        val x = size.width * if (rtl) 1f - fraction.coerceIn(0f, 1f) else fraction.coerceIn(0f, 1f)
        var dot = 0f
        while (dot <= size.width) {
            drawCircle(color.copy(alpha = if (if (rtl) dot >= x else dot <= x) 1f else .35f), 1.5.dp.toPx(), Offset(dot, center.y))
            dot += 7.dp.toPx()
        }
        drawLine(color, Offset(x, center.y - thumb.dp.toPx()), Offset(x, center.y + thumb.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
    }
}
