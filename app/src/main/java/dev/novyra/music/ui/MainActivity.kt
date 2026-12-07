package dev.novyra.music.ui

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import dev.novyra.music.data.MusicScanner
import dev.novyra.music.data.TrackDao
import dev.novyra.music.data.TrackEntity
import dev.novyra.music.player.PlaybackService
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Violet = Color(0xFFC1A8FF)
private val Ink = Color(0xFF0A0910)
private val Panel = Color(0xFF171522)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var scanner: MusicScanner
    @Inject lateinit var trackDao: TrackDao
    private val refreshMutex = Mutex()
    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()

        setContent {
            val prefs = remember { getSharedPreferences("musvyra_settings", MODE_PRIVATE) }
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
            var animations by remember { mutableStateOf(prefs.getBoolean("animations", true)) }
            var showComposer by remember { mutableStateOf(prefs.getBoolean("composer", true)) }
            var sortBy by remember { mutableStateOf(prefs.getString("sort", "Title") ?: "Title") }
            var tracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
            var query by remember { mutableStateOf("") }
            var tab by remember { mutableStateOf("Songs") }
            var current by remember { mutableStateOf<TrackEntity?>(null) }
            var playing by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(false) }
            var scanning by remember { mutableStateOf(false) }
            var splash by remember { mutableStateOf(true) }
            var settingsPage by remember { mutableStateOf(false) }

            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            var permissionGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                permissionGranted = granted
                if (granted) lifecycleScope.launch { scanning = true; refresh { tracks = it; ready = true }; scanning = false }
                else ready = true
            }

            LaunchedEffect(Unit) {
                if (permissionGranted) {
                    scanning = true
                    refresh { tracks = it; ready = true }
                    scanning = false
                } else request.launch(permission)
            }

            // Debounced observer discovers newly indexed shared-storage downloads.
            DisposableEffect(permission) {
                var rescanJob: Job? = null
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean, uri: Uri?) {
                        rescanJob?.cancel()
                        rescanJob = lifecycleScope.launch {
                            delay(900)
                            if (ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) {
                                scanning = true
                                refresh { tracks = it; ready = true }
                                scanning = false
                            }
                        }
                    }
                }
                contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)
                onDispose {
                    rescanJob?.cancel()
                    contentResolver.unregisterContentObserver(observer)
                }
            }

            val latestTracks by rememberUpdatedState(tracks)
            DisposableEffect(controllerFuture) {
                val future = controllerFuture
                var connectedController: MediaController? = null
                var disposed = false
                val playerListener = object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val mediaId = mediaItem?.mediaId?.toLongOrNull()
                        current = mediaId?.let { id -> latestTracks.firstOrNull { it.mediaId == id } }
                    }
                }
                future?.addListener({
                    if (!disposed) runCatching {
                        future.get().also { controller ->
                            connectedController = controller
                            controller.addListener(playerListener)
                            playing = controller.isPlaying
                            val activeId = controller.currentMediaItem?.mediaId?.toLongOrNull()
                            current = activeId?.let { id -> latestTracks.firstOrNull { it.mediaId == id } }
                        }
                    }
                }, ContextCompat.getMainExecutor(this@MainActivity))
                onDispose {
                    disposed = true
                    connectedController?.removeListener(playerListener)
                }
            }

            val scheme = if (dark) darkColorScheme(
                primary = Violet, onPrimary = Color(0xFF21163D), background = Ink,
                surface = Panel, surfaceVariant = Color(0xFF24212F), onBackground = Color(0xFFF4F0FF),
                onSurface = Color(0xFFF4F0FF), onSurfaceVariant = Color(0xFFB7B0C7),
                outlineVariant = Color(0xFF393447)
            ) else lightColorScheme(
                primary = Color(0xFF6042A8), background = Color(0xFFF7F4FC),
                surface = Color.White, surfaceVariant = Color(0xFFEDE7F7)
            )

            MaterialTheme(colorScheme = scheme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            AnimatedVisibility(
                                visible = current != null && tab != "Now Playing" && !settingsPage,
                                enter = if (animations) slideInVertically { it } + fadeIn() else EnterTransition.None,
                                exit = if (animations) slideOutVertically { it } + fadeOut() else ExitTransition.None
                            ) {
                                current?.let { track -> MiniPlayer(
                                    track = track,
                                    playing = playing,
                                    animations = animations,
                                    onOpen = { settingsPage = false; tab = "Now Playing" },
                                    onPrevious = { controller()?.seekToPreviousMediaItem() },
                                    onToggle = { controller()?.let { c -> if (c.isPlaying) c.pause() else c.play() } },
                                    onNext = { controller()?.seekToNextMediaItem() }
                                ) }
                            }
                        }
                    ) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding)) {
                            when {
                                settingsPage || tab == "Settings" -> SettingsScreen(
                                    dark = dark, onDark = { dark = it; prefs.edit().putBoolean("dark", it).apply() },
                                    animations = animations, onAnimations = { animations = it; prefs.edit().putBoolean("animations", it).apply() },
                                    showComposer = showComposer, onShowComposer = { showComposer = it; prefs.edit().putBoolean("composer", it).apply() },
                                    sortBy = sortBy, onSort = { sortBy = it; prefs.edit().putString("sort", it).apply() },
                                    trackCount = tracks.size, onBack = { settingsPage = false; tab = "Songs" }
                                )
                                tab == "Now Playing" -> NowPlayingScreen(
                                    current, playing,
                                    onBack = { tab = "Songs" },
                                    onPrevious = { controller()?.seekToPreviousMediaItem() },
                                    onToggle = { controller()?.let { c -> if (c.isPlaying) c.pause() else c.play() } },
                                    onNext = { controller()?.seekToNextMediaItem() }
                                )
                                else -> {
                                    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                                        Header(onSettings = { settingsPage = true }, onRefresh = {
                                            if (!permissionGranted) request.launch(permission)
                                            else lifecycleScope.launch { scanning = true; refresh { tracks = it; ready = true }; scanning = false }
                                        })
                                        HeroCard(trackCount = tracks.size, scanning = scanning)
                                        Spacer(Modifier.height(16.dp))
                                        SearchBox(query, { query = it })
                                        Spacer(Modifier.height(14.dp))
                                        val tabs = listOf("Songs", "Albums", "Artists", "Folders")
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            tabs.forEach { name ->
                                                FilterChip(
                                                    selected = tab == name,
                                                    onClick = { tab = name },
                                                    label = { Text(name) },
                                                    leadingIcon = if (tab == name) ({ Icon(Icons.Default.GraphicEq, null, Modifier.size(16.dp)) }) else null
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(14.dp))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text(if (tab == "Songs") "YOUR LIBRARY" else "EXPLORE $tab", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
                                                Text(if (tab == "Songs") "${tracks.size} tracks on this device" else "Browse your collection", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(Modifier.weight(1f))
                                            if (scanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                            else Text(sortBy.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        val filtered = remember(tracks, query, tab, sortBy) {
                                            val q = query.trim()
                                            val matches = tracks.filter { t ->
                                                q.isEmpty() || t.title.contains(q, true) || t.artist.contains(q, true) || t.album.contains(q, true) || t.composer.contains(q, true) || t.folderPath.contains(q, true)
                                            }
                                            val grouped = when (tab) {
                                                "Albums" -> matches.distinctBy { it.album.lowercase() }
                                                "Artists" -> matches.distinctBy { it.artist.lowercase() }
                                                "Folders" -> matches.distinctBy { it.folderPath.lowercase() }
                                                else -> matches
                                            }
                                            when (sortBy) {
                                                "Artist" -> grouped.sortedBy { it.artist.lowercase() }
                                                "Album" -> grouped.sortedBy { it.album.lowercase() }
                                                "Recently added" -> grouped.sortedByDescending { it.dateAddedSeconds }
                                                else -> grouped.sortedBy { it.title.lowercase() }
                                            }
                                        }
                                        AnimatedContent(
                                            targetState = tab,
                                            transitionSpec = {
                                                if (animations) (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 16 }) togetherWith fadeOut(tween(140))
                                                else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            },
                                            label = "library-content",
                                            modifier = Modifier.weight(1f)
                                        ) { screen ->
                                            when {
                                                !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                                filtered.isEmpty() -> EmptyLibrary(
                                                    permissionGranted = permissionGranted,
                                                    onAction = {
                                                        if (!permissionGranted) request.launch(permission)
                                                        else lifecycleScope.launch { scanning = true; refresh { tracks = it; ready = true }; scanning = false }
                                                    }
                                                )
                                                else -> LazyColumn(
                                                    contentPadding = PaddingValues(bottom = 20.dp),
                                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    items(filtered, key = { it.mediaId }) { track ->
                                                        val primary = when (screen) { "Albums" -> track.album; "Artists" -> track.artist; "Folders" -> track.folderPath.substringAfterLast('/'); else -> track.title }
                                                        val secondary = when (screen) {
                                                            "Albums" -> track.artist
                                                            "Artists" -> "Artist collection"
                                                            "Folders" -> track.folderPath
                                                            else -> listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString("  ·  ")
                                                        }
                                                        TrackCard(
                                                            title = primary,
                                                            subtitle = secondary,
                                                            duration = if (screen == "Songs") track.durationMs else null,
                                                            composer = if (showComposer && screen == "Songs") track.composer else "",
                                                            mediaId = track.mediaId,
                                                            onClick = {
                                                                if (screen == "Albums" || screen == "Artists" || screen == "Folders") {
                                                                    query = when (screen) { "Albums" -> track.album; "Artists" -> track.artist; else -> track.folderPath }
                                                                    tab = "Songs"
                                                                } else {
                                                                    play(tracks, track)
                                                                    current = track
                                                                    playing = true
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (splash && animations) MusvyraSplash(onFinished = { splash = false })
                    else if (splash) LaunchedEffect(Unit) { splash = false }
                }
            }
        }
    }

    private suspend fun refresh(done: (List<TrackEntity>) -> Unit) {
        refreshMutex.withLock {
            try {
                val rows = scanner.scan()
                trackDao.sync(rows)
                done(rows)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A transient MediaStore/provider failure must never erase the cached library.
                done(trackDao.snapshot())
            }
        }
    }

    // Never block the main thread waiting for the asynchronous MediaController connection.
    private fun controller(): MediaController? {
        val future = controllerFuture ?: return null
        if (!future.isDone || future.isCancelled) return null
        return runCatching { future.get() }.getOrNull()
    }

    private fun play(all: List<TrackEntity>, selected: TrackEntity) {
        val index = all.indexOfFirst { it.mediaId == selected.mediaId }
        if (index < 0) return
        val items = all.map { row ->
            MediaItem.Builder()
                .setMediaId(row.mediaId.toString())
                .setUri(row.contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(row.title)
                        .setArtist(row.artist)
                        .setAlbumTitle(row.album)
                        .build()
                ).build()
        }
        val future = controllerFuture ?: return
        val startPlayback = Runnable {
            runCatching {
                future.get().apply {
                    setMediaItems(items, index, 0)
                    prepare()
                    play()
                }
            }
        }
        if (future.isDone) startPlayback.run()
        else future.addListener(startPlayback, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }
}

@Composable
private fun Header(onSettings: () -> Unit, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFC8B4FF), Color(0xFF6946C5)))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(29.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("MUSVYRA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
            Text("Music, without the noise.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh library") }
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") }
    }
}

@Composable
private fun HeroCard(trackCount: Int, scanning: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF32244F), Color(0xFF171321), Color(0xFF241A39))))
            .padding(horizontal = 18.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("YOUR SOUND. YOUR SPACE.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD2C2FF), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text("Every track,\nin one place.", style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold, lineHeight = MaterialTheme.typography.headlineSmall.lineHeight)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (scanning) Color(0xFFFFD28A) else Color(0xFF9FE0BD)))
                Spacer(Modifier.width(7.dp))
                Text(if (scanning) "Updating your library" else "$trackCount local tracks", style = MaterialTheme.typography.labelMedium, color = Color(0xFFD4CDE2))
            }
        }
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFF9B7BFF), Color(0xFF4A2D8A)))), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(58.dp))
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search tracks, artists, albums…") },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun TrackCard(
    title: String,
    subtitle: String,
    duration: Long?,
    composer: String,
    mediaId: Long,
    onClick: () -> Unit
) {
    val palettes = listOf(
        listOf(Color(0xFF7955B8), Color(0xFF302044)),
        listOf(Color(0xFF4F719C), Color(0xFF1E2D43)),
        listOf(Color(0xFFB06A91), Color(0xFF49283F)),
        listOf(Color(0xFF8A7651), Color(0xFF3B3020)),
        listOf(Color(0xFF4D8A82), Color(0xFF1E3C3A))
    )
    val colors = palettes[Math.floorMod(mediaId, palettes.size.toLong()).toInt()]
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(19.dp),
        tonalElevation = 1.dp
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title.ifBlank { "Unknown title" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle.ifBlank { "Unknown artist" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (composer.isNotBlank()) Text("Composer · $composer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (duration != null) {
                Spacer(Modifier.width(8.dp))
                Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    track: TrackEntity,
    playing: Boolean,
    animations: Boolean,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 5.dp,
        shape = RoundedCornerShape(22.dp)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 12.dp, end = 5.dp, top = 9.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Color(0xFF9272DF), Color(0xFF382456)))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, "Previous") }
                IconButton(onClick = onToggle) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") }
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Next") }
            }
            if (animations && playing) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .18f)))
            }
        }
    }
}

@Composable
private fun EmptyLibrary(permissionGranted: Boolean, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(94.dp).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(46.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(if (permissionGranted) "Your library is waiting" else "Allow music access", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        Text(
            if (permissionGranted) "Add audio to your shared Music or Downloads folder. Musvyra will find newly indexed tracks automatically."
            else "Musvyra needs audio permission to find and play music stored on your device. Your files stay local.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onAction, shape = RoundedCornerShape(15.dp)) {
            Icon(if (permissionGranted) Icons.Default.Refresh else Icons.Default.MusicNote, null)
            Spacer(Modifier.width(8.dp))
            Text(if (permissionGranted) "Scan library" else "Grant audio access")
        }
    }
}

@Composable
private fun SettingsScreen(
    dark: Boolean, onDark: (Boolean) -> Unit,
    animations: Boolean, onAnimations: (Boolean) -> Unit,
    showComposer: Boolean, onShowComposer: (Boolean) -> Unit,
    sortBy: String, onSort: (String) -> Unit,
    trackCount: Int, onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Column {
                Text("Preferences", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Make your listening space yours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(13.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                SettingsGroup("LOOK & FEEL") {
                    SettingSwitch("Dark appearance", "A deep violet listening theme", dark, onDark, if (dark) Icons.Default.DarkMode else Icons.Default.LightMode)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                    SettingSwitch("Motion effects", "Opening and screen transitions", animations, onAnimations, Icons.Default.GraphicEq)
                }
            }
            item {
                SettingsGroup("YOUR LIBRARY") {
                    SettingSwitch("Show composer", "Display composer when metadata exists", showComposer, onShowComposer, Icons.Default.MusicNote)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                    Text("Default sorting", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Title", "Artist", "Album", "Recently added").chunked(2).forEach { rowOptions ->
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                rowOptions.forEach { option ->
                                    FilterChip(
                                        selected = sortBy == option,
                                        onClick = { onSort(option) },
                                        label = { Text(option) },
                                        leadingIcon = if (sortBy == option) ({ Icon(Icons.Default.Sort, null, Modifier.size(16.dp)) }) else null
                                    )
                                }
                            }
                        }
                    }
                    Text("$trackCount tracks indexed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SettingsGroup("ABOUT MUSVYRA") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFFC8B4FF), Color(0xFF6946C5)))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(27.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Musvyra 1.3.0", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Your music. Your space.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text("Offline-first · No ads · No account · No tracking", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Audio stays on your device. Shared downloads are discovered through Android MediaStore.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(MaterialTheme.colorScheme.surface).padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
        content()
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NowPlayingScreen(
    track: TrackEntity?, playing: Boolean,
    onBack: () -> Unit, onPrevious: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Text("NOW PLAYING", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp).clip(RoundedCornerShape(36.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFB59AFF), Color(0xFF6344B0), Color(0xFF21172F)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.GraphicEq, null, tint = Color.White.copy(alpha = .94f), modifier = Modifier.size(118.dp))
        }
        Spacer(Modifier.height(30.dp))
        Text(track?.title ?: "Nothing playing", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track?.artist ?: "Choose a track from your library", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        track?.composer?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(5.dp))
            Text("Composed by $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(30.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(58.dp)) { Icon(Icons.Default.SkipPrevious, "Previous", modifier = Modifier.size(34.dp)) }
            FilledIconButton(onClick = onToggle, modifier = Modifier.size(76.dp)) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", modifier = Modifier.size(42.dp)) }
            IconButton(onClick = onNext, modifier = Modifier.size(58.dp)) { Icon(Icons.Default.SkipNext, "Next", modifier = Modifier.size(34.dp)) }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun MusvyraSplash(onFinished: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    val scale by animateFloatAsState(if (visible) 1f else .9f, tween(650, easing = FastOutSlowInEasing), label = "splash-scale")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(550), label = "splash-alpha")
    LaunchedEffect(Unit) {
        delay(850)
        visible = false
        delay(560)
        onFinished()
    }
    if (alpha > .01f) {
        Box(Modifier.fillMaxSize().background(Ink).alpha(alpha), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(scale)) {
                Box(Modifier.size(116.dp).clip(RoundedCornerShape(34.dp)).background(Brush.linearGradient(listOf(Color(0xFFC8B4FF), Color(0xFF5636B5)))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(66.dp))
                }
                Spacer(Modifier.height(22.dp))
                Text("MUSVYRA", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
                Spacer(Modifier.height(7.dp))
                Text("YOUR MUSIC. YOUR SPACE.", style = MaterialTheme.typography.labelSmall, color = Violet.copy(alpha = .9f))
            }
        }
    }
}
