package dev.novyra.music.ui

import android.Manifest
import android.content.ComponentName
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
import dev.novyra.music.data.TrackSearchIndex
import dev.novyra.music.player.PlaybackService
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Violet = Color(0xFFC5AEFF)
private val Ink = Color(0xFF101014)
private val Panel = Color(0xFF1B1B21)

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
            var selectedFolders by remember { mutableStateOf(prefs.getStringSet("music_folders", emptySet())?.toList().orEmpty()) }
            var tracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
            var query by remember { mutableStateOf("") }
            var tab by remember { mutableStateOf("Songs") }
            var current by remember { mutableStateOf<TrackEntity?>(null) }
            var playing by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(false) }
            var scanning by remember { mutableStateOf(false) }
            var splash by remember { mutableStateOf(true) }
            var settingsPage by remember { mutableStateOf(false) }

            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri != null) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    val updatedFolders = (selectedFolders + uri.toString()).distinct()
                    selectedFolders = updatedFolders
                    prefs.edit().putStringSet("music_folders", updatedFolders.toSet()).apply()
                    lifecycleScope.launch { scanning = true; refresh(updatedFolders) { tracks = it; ready = true }; scanning = false }
                }
            }

            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            var permissionGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                permissionGranted = granted
                if (granted) lifecycleScope.launch { scanning = true; refresh(selectedFolders) { tracks = it; ready = true }; scanning = false }
                else ready = true
            }

            LaunchedEffect(Unit) {
                if (permissionGranted) {
                    scanning = true
                    refresh(selectedFolders) { tracks = it; ready = true }
                    scanning = false
                } else request.launch(permission)
            }

            // Debounced observer discovers newly indexed shared-storage downloads.
            DisposableEffect(permission, selectedFolders) {
                var rescanJob: Job? = null
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean, uri: Uri?) {
                        rescanJob?.cancel()
                        rescanJob = lifecycleScope.launch {
                            delay(900)
                            if (ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) {
                                scanning = true
                                refresh(selectedFolders) { tracks = it; ready = true }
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
                primary = Color(0xFF6042A8), onPrimary = Color.White,
                background = Color(0xFFF7F4FC), onBackground = Color(0xFF17131F),
                surface = Color.White, onSurface = Color(0xFF17131F),
                surfaceVariant = Color(0xFFEDE7F7), onSurfaceVariant = Color(0xFF625B70),
                outlineVariant = Color(0xFFD8D0E4)
            )

            MaterialTheme(colorScheme = scheme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        // Transparent Scaffold surfaces otherwise inherit Compose's default
                        // black LocalContentColor, making labels/icons disappear on dark UI.
                        contentColor = MaterialTheme.colorScheme.onBackground,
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
                                    trackCount = tracks.size, selectedFolders = selectedFolders,
                                    onAddFolder = { folderPicker.launch(null) },
                                    onRemoveFolder = { folder ->
                                        val updatedFolders = selectedFolders - folder
                                        selectedFolders = updatedFolders
                                        prefs.edit().putStringSet("music_folders", updatedFolders.toSet()).apply()
                                        lifecycleScope.launch { scanning = true; refresh(updatedFolders) { tracks = it; ready = true }; scanning = false }
                                    },
                                    onBack = { settingsPage = false; tab = "Songs" }
                                )
                                tab == "Now Playing" -> NowPlayingScreen(
                                    current, playing, current?.let { albumArtworkUri(it.albumId) },
                                    onBack = { tab = "Songs" },
                                    onPrevious = { controller()?.seekToPreviousMediaItem() },
                                    onToggle = { controller()?.let { c -> if (c.isPlaying) c.pause() else c.play() } },
                                    onNext = { controller()?.seekToNextMediaItem() }
                                )
                                else -> {
                                    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                                        Header(onSettings = { settingsPage = true }, onRefresh = {
                                            if (!permissionGranted) request.launch(permission)
                                            else lifecycleScope.launch { scanning = true; refresh(selectedFolders) { tracks = it; ready = true }; scanning = false }
                                        })
                                        LibraryDashboard(
                                            tracks = tracks,
                                            selected = tab,
                                            scanning = scanning,
                                            onSelect = { tab = it }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        SearchBox(query, { query = it })
                                        Spacer(Modifier.height(10.dp))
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
                                        val searchIndex = remember(tracks) { TrackSearchIndex(tracks) }
                                        val filtered = remember(searchIndex, query, tab, sortBy) {
                                            searchIndex.search(query, tab, sortBy)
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
                                                filtered.isEmpty() && query.isNotBlank() -> NoSearchResults(query)
                                                filtered.isEmpty() -> EmptyLibrary(
                                                    permissionGranted = permissionGranted,
                                                    onAction = {
                                                        if (!permissionGranted) request.launch(permission)
                                                        else lifecycleScope.launch { scanning = true; refresh(selectedFolders) { tracks = it; ready = true }; scanning = false }
                                                    }
                                                )
                                                else -> LazyColumn(
                                                    contentPadding = PaddingValues(bottom = 24.dp),
                                                    verticalArrangement = Arrangement.spacedBy(0.dp)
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
                                                            artworkUri = albumArtworkUri(track.albumId),
                                                            onClick = {
                                                                if (screen == "Albums" || screen == "Artists" || screen == "Folders") {
                                                                    query = when (screen) { "Albums" -> track.album; "Artists" -> track.artist; else -> track.folderPath }
                                                                    tab = "Songs"
                                                                } else {
                                                                    // Keep the playback queue aligned with the visible result set
                                                                    // (search results, album, artist, or folder), not the whole library.
                                                                    play(filtered, track)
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

    private suspend fun refresh(selectedFolders: List<String> = emptyList(), done: (List<TrackEntity>) -> Unit) {
        refreshMutex.withLock {
            try {
                val rows = scanner.scan(selectedFolders)
                // A zero-row MediaStore response can be transient (indexing/provider lag).
                // Do not wipe a previously populated library because of one empty scan.
                if (rows.isEmpty() && trackDao.count() > 0) {
                    done(trackDao.snapshot())
                } else {
                    trackDao.sync(rows)
                    done(rows)
                }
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
                        .setArtworkUri(albumArtworkUri(row.albumId))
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

private fun albumArtworkUri(albumId: Long): Uri? =
    if (albumId > 0L) Uri.parse("content://media/external/audio/albumart/$albumId") else null

@Composable
private fun Header(onSettings: () -> Unit, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(15.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFD8C8FF), Color(0xFF7654C8)))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("MUSVYRA", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.ExtraBold, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
            Text("Your sound, your space", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh library", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun LibraryDashboard(
    tracks: List<TrackEntity>,
    selected: String,
    scanning: Boolean,
    onSelect: (String) -> Unit
) {
    val albumCount = tracks.map { it.album.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.size
    val artistCount = tracks.map { it.artist.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.size
    val tiles = listOf(
        Triple("Songs", tracks.size, Icons.Default.MusicNote),
        Triple("Albums", albumCount, Icons.Default.GraphicEq),
        Triple("Artists", artistCount, Icons.Default.GraphicEq)
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tiles.forEach { (name, count, icon) ->
            val active = selected == name
            Surface(
                onClick = { onSelect(name) },
                shape = RoundedCornerShape(14.dp),
                color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (scanning) "…" else count.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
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
    artworkUri: Uri?,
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
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
                if (artworkUri != null) AsyncImage(
                    model = artworkUri, contentDescription = "Album artwork",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                ) else Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title.ifBlank { "Unknown title" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle.ifBlank { "Unknown artist" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (composer.isNotBlank()) Text("Composer · $composer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (duration != null) {
                Spacer(Modifier.width(8.dp))
                Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .32f), thickness = .6.dp)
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
                    val artwork = albumArtworkUri(track.albumId)
                    if (artwork != null) AsyncImage(model = artwork, contentDescription = "Album artwork", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.GraphicEq, null, tint = Color.White)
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
private fun NoSearchResults(query: String) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
            Text("No matching tracks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Try another title, artist, album, or folder for ‘$query’. The rest of your library is still available.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    trackCount: Int, selectedFolders: List<String>, onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit, onBack: () -> Unit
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
                    Text("Music folders", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Choose one or more folders to include in your library. Leave empty to scan all indexed audio.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    selectedFolders.forEach { folder ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(folder.substringAfterLast('/').ifBlank { "Selected folder" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { onRemoveFolder(folder) }) { Text("Remove") }
                        }
                    }
                    OutlinedButton(onClick = onAddFolder, modifier = Modifier.fillMaxWidth()) { Text("Add music folder") }
                    Text("$trackCount tracks indexed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SettingsGroup("FROM NOVYRA") {
                    Text("Novyra", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Musvyra is part of the Novyra project family.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Made by Novyra · Offline-first music experience", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                            Text("Musvyra 1.3.6", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
    track: TrackEntity?, playing: Boolean, artworkUri: Uri?,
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
            if (artworkUri != null) AsyncImage(model = artworkUri, contentDescription = "Album artwork", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.GraphicEq, null, tint = Color.White.copy(alpha = .94f), modifier = Modifier.size(118.dp))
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
