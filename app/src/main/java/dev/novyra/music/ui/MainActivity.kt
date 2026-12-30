package dev.novyra.music.ui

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
import android.os.SystemClock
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
import dev.novyra.music.BuildConfig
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
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import dev.novyra.music.data.MusicScanner
import dev.novyra.music.data.TrackDao
import dev.novyra.music.data.TrackEntity
import dev.novyra.music.data.TrackSearchIndex
import dev.novyra.music.player.PlaybackService
import dev.novyra.music.player.SleepTimerState
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var scanner: MusicScanner
    @Inject lateinit var trackDao: TrackDao
    private val refreshMutex = Mutex()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    // Playlist requested by a home-screen shortcut; consumed by the UI once the playlists are loaded.
    private var pendingPlaylist by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingPlaylist = intent.getStringExtra(EXTRA_PLAYLIST)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPlaylist = intent?.getStringExtra(EXTRA_PLAYLIST)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()

        setContent {
            val prefs = remember { getSharedPreferences("musvyra_settings", MODE_PRIVATE) }
            var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
            var glassTheme by remember { mutableStateOf(prefs.getBoolean("glass", false)) }
            var animations by remember { mutableStateOf(prefs.getBoolean("animations", true)) }
            var showComposer by remember { mutableStateOf(prefs.getBoolean("composer", true)) }
            var sortBy by remember { mutableStateOf(prefs.getString("sort", "Title") ?: "Title") }
            var selectedFolders by remember { mutableStateOf(prefs.getStringSet("music_folders", emptySet())?.toList().orEmpty()) }
            var tracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
            var query by rememberSaveable { mutableStateOf("") }
            var tab by rememberSaveable { mutableStateOf("Home") }
            // Exact album / artist / folder filter; a tap on those cards must not be a fuzzy text search.
            var scopeFilter by remember { mutableStateOf<Pair<String, String>?>(null) }
            var current by remember { mutableStateOf<TrackEntity?>(null) }
            var playing by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(false) }
            var scanning by remember { mutableStateOf(false) }
            var splash by rememberSaveable { mutableStateOf(true) }
            var settingsPage by rememberSaveable { mutableStateOf(false) }
            var positionMs by remember { mutableStateOf(0L) }
            var durationMs by remember { mutableStateOf(0L) }
            var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
            var shuffleOn by remember { mutableStateOf(false) }

            // Info edits and lyric file links are stored inside the app only; audio files are never touched.
            var overrides by remember { mutableStateOf(parseOverrides(prefs.getString("meta_overrides", null))) }
            var lyricUris by remember { mutableStateOf(parseLyricUris(prefs.getString("lyrics_uris", null))) }
            var lyrics by remember { mutableStateOf<List<LrcLine>>(emptyList()) }
            var editFor by remember { mutableStateOf<TrackEntity?>(null) }
            var lyricsPickFor by remember { mutableStateOf<Long?>(null) }
            fun applyOverrides(list: List<TrackEntity>): List<TrackEntity> = list.map { applyOverride(it, overrides[it.mediaId]) }
            // Updates the queue and the notification, so an edited song shows its new info right away.
            fun refreshQueueItem(track: TrackEntity) {
                val c = controller() ?: return
                val id = track.mediaId.toString()
                for (i in 0 until c.mediaItemCount) {
                    if (c.getMediaItemAt(i).mediaId == id) c.replaceMediaItem(i, mediaItems(listOf(track)).first())
                }
            }
            fun saveOverride(track: TrackEntity, value: TrackOverride?) {
                overrides = if (value == null) overrides - track.mediaId else overrides + (track.mediaId to value)
                prefs.edit().putString("meta_overrides", encodeOverrides(overrides)).apply()
                current = current?.let { if (it.mediaId == track.mediaId) applyOverride(it, value) else it }
                // Re-read the library so a reset brings back the original tags from the phone.
                lifecycleScope.launch {
                    refresh(selectedFolders) { raw ->
                        tracks = applyOverrides(raw)
                        raw.firstOrNull { it.mediaId == track.mediaId }?.let { refreshQueueItem(applyOverride(it, overrides[track.mediaId])) }
                    }
                }
            }
            val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val id = lyricsPickFor
                lyricsPickFor = null
                if (uri != null && id != null) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    lyricUris = lyricUris + (id to uri.toString())
                    prefs.edit().putString("lyrics_uris", encodeLyricUris(lyricUris)).apply()
                }
            }
            LaunchedEffect(current?.mediaId, lyricUris) {
                val id = current?.mediaId
                lyrics = if (id == null) emptyList()
                else withContext(Dispatchers.IO) { readLyricsFile(applicationContext, lyricUris[id]) }
            }

            // Favorites, recent / most played and playlists live in SharedPreferences.
            var favorites by remember { mutableStateOf(parseIds(prefs.getString("favorites", "")).toSet()) }
            var recents by remember { mutableStateOf(parseIds(prefs.getString("recent", ""))) }
            var playCounts by remember { mutableStateOf(parseCounts(prefs.getString("play_counts", ""))) }
            var playlists by remember { mutableStateOf(parsePlaylists(prefs.getString("playlists", "[]"))) }
            var optionsFor by remember { mutableStateOf<TrackEntity?>(null) }
            var pickerFor by remember { mutableStateOf<TrackEntity?>(null) }
            var newPlaylistOpen by remember { mutableStateOf(false) }
            var newPlaylistTrack by remember { mutableStateOf<TrackEntity?>(null) }
            var deleteTarget by remember { mutableStateOf<String?>(null) }
            var renameTarget by remember { mutableStateOf<String?>(null) }
            var addSongsFor by remember { mutableStateOf<String?>(null) }
            var queue by remember { mutableStateOf<List<QueueEntry>>(emptyList()) }
            var queueIndex by remember { mutableStateOf(-1) }
            var speed by remember { mutableStateOf(prefs.getFloat("speed", 1f)) }
            var pitchLinked by remember { mutableStateOf(prefs.getBoolean("pitch_linked", false)) }
            var speedDialog by remember { mutableStateOf(false) }
            // Sleep timer: more than 0 = milliseconds left, -1 = stops at the end of the song, 0 = off.
            // The playback service owns the timer; this only mirrors it while Now Playing is open.
            var sleepState by remember { mutableStateOf(SleepTimerState.remaining(SystemClock.elapsedRealtime())) }
            var sleepDialog by remember { mutableStateOf(false) }
            var bulkPickerFor by remember { mutableStateOf<List<TrackEntity>?>(null) }
            var newPlaylistBulk by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }

            fun toggleFavorite(id: Long) {
                favorites = if (id in favorites) favorites - id else favorites + id
                prefs.edit().putString("favorites", favorites.joinToString(",")).apply()
            }
            fun recordPlay(id: Long) {
                recents = (listOf(id) + recents.filter { it != id }).take(100)
                playCounts = playCounts + (id to ((playCounts[id] ?: 0) + 1))
                prefs.edit().putString("recent", recents.joinToString(",")).putString("play_counts", countsToString(playCounts)).putString("last_track", id.toString()).apply()
            }
            fun savePlaylists(updated: List<Playlist>) {
                playlists = updated
                // Keep the previous version so a damaged or lost playlist file can still be recovered.
                prefs.edit()
                    .putString("playlists_backup", prefs.getString("playlists", null))
                    .putString("playlists", playlistsToString(updated)).apply()
            }
            fun createPlaylist(wanted: String, firstTrack: TrackEntity?, extra: List<TrackEntity> = emptyList()) {
                var finalName = wanted
                var n = 2
                while (playlists.any { it.name.equals(finalName, ignoreCase = true) }) { finalName = "$wanted $n"; n++ }
                savePlaylists(playlists + Playlist(finalName, (listOfNotNull(firstTrack?.mediaId) + extra.map { it.mediaId }).distinct()))
            }
            fun addToPlaylist(target: Playlist, id: Long) {
                if (id in target.ids) return
                savePlaylists(playlists.map { if (it.name == target.name) it.copy(ids = it.ids + id) else it })
            }
            fun removeFromPlaylist(name: String, id: Long) {
                savePlaylists(playlists.map { if (it.name == name) it.copy(ids = it.ids.filter { x -> x != id }) else it })
            }
            fun deletePlaylist(name: String) { savePlaylists(playlists.filter { it.name != name }) }
            fun addAllToPlaylist(target: Playlist, ids: List<Long>) {
                savePlaylists(playlists.map { if (it.name == target.name) it.copy(ids = it.ids + ids.filter { id -> id !in it.ids }.distinct()) else it })
            }
            fun reorderPlaylist(name: String, byId: Map<Long, TrackEntity>, from: Int, to: Int) {
                val playlist = playlists.firstOrNull { it.name == name } ?: return
                val present = playlist.ids.filter { it in byId }.toMutableList()
                if (from !in present.indices || to !in present.indices) return
                present.add(to, present.removeAt(from))
                // Ids of songs that are not on the phone right now stay in the list, at the end.
                val missing = playlist.ids.filter { it !in byId }
                savePlaylists(playlists.map { if (it.name == name) it.copy(ids = present + missing) else it })
            }
            fun removeAllFromPlaylist(name: String, ids: Set<Long>) {
                savePlaylists(playlists.map { if (it.name == name) it.copy(ids = it.ids.filter { x -> x !in ids }) else it })
            }

            // Back stack: the back gesture returns to the previous page instead of leaving the app.
            val backStack = remember { mutableStateListOf<Triple<String, String, Boolean>>() }
            fun navigate(newTab: String, newQuery: String = query, newSettings: Boolean = false) {
                if (newTab == tab && newQuery == query && newSettings == settingsPage) return
                backStack.add(Triple(tab, query, settingsPage))
                if (backStack.size > 30) backStack.removeAt(0)
                tab = newTab; query = newQuery; settingsPage = newSettings; scopeFilter = null
            }
            fun goBack() {
                if (backStack.isNotEmpty()) {
                    val (t, q, s) = backStack.removeAt(backStack.lastIndex)
                    tab = t; query = q; settingsPage = s
                } else {
                    tab = "Home"; query = ""; settingsPage = false
                }
                scopeFilter = null
            }
            fun renamePlaylist(old: String, wanted: String) {
                if (wanted.equals(old, ignoreCase = true) && wanted == old) return
                var finalName = wanted
                var n = 2
                while (playlists.any { !it.name.equals(old, ignoreCase = true) && it.name.equals(finalName, ignoreCase = true) }) { finalName = "$wanted $n"; n++ }
                savePlaylists(playlists.map { if (it.name == old) it.copy(name = finalName) else it })
                val oldKey = "PL:$old"; val newKey = "PL:$finalName"
                if (tab == oldKey) tab = newKey
                for (i in backStack.indices) if (backStack[i].first == oldKey) backStack[i] = backStack[i].copy(first = newKey)
            }
            LaunchedEffect(pendingPlaylist, playlists) {
                val name = pendingPlaylist ?: return@LaunchedEffect
                if (playlists.any { it.name == name }) navigate("PL:$name", "")
                pendingPlaylist = null
            }
            BackHandler(enabled = !splash && (settingsPage || tab != "Home" || query.isNotBlank() || backStack.isNotEmpty())) { goBack() }

            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri != null) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    val updatedFolders = (selectedFolders + uri.toString()).distinct()
                    selectedFolders = updatedFolders
                    prefs.edit().putStringSet("music_folders", updatedFolders.toSet()).apply()
                    lifecycleScope.launch {
                        scanning = true
                        refresh(updatedFolders) {
                            tracks = applyOverrides(it); ready = true
                            Toast.makeText(this@MainActivity, "Library updated: ${it.size} songs", Toast.LENGTH_SHORT).show()
                        }
                        scanning = false
                    }
                }
            }

            // Android 13+ hides the media notification card unless notifications are allowed.
            val notifRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            fun askNotifications() {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notifRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            }

            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            var permissionGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED) }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                permissionGranted = granted
                if (granted) lifecycleScope.launch { scanning = true; refresh(selectedFolders) { tracks = applyOverrides(it); ready = true }; scanning = false }
                else ready = true
            }

            LaunchedEffect(Unit) {
                if (permissionGranted) {
                    scanning = true
                    refresh(selectedFolders) { tracks = applyOverrides(it); ready = true }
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
                                refresh(selectedFolders) { tracks = applyOverrides(it); ready = true }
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

            fun setSleepTimer(minutes: Int) {
                val c = controller()
                if (c == null) {
                    Toast.makeText(this@MainActivity, "Player is not ready yet", Toast.LENGTH_SHORT).show()
                    return
                }
                val args = Bundle().apply { putInt(PlaybackService.EXTRA_MINUTES, minutes) }
                c.sendCustomCommand(SessionCommand(PlaybackService.CMD_SLEEP_TIMER, Bundle.EMPTY), args)
                // Show the change right away; the poll below confirms it with the service's real state.
                sleepState = when {
                    minutes > 0 -> minutes * 60_000L
                    minutes < 0 -> -1L
                    else -> 0L
                }
            }
            LaunchedEffect(tab) {
                while (tab == "Now Playing") {
                    sleepState = SleepTimerState.remaining(SystemClock.elapsedRealtime())
                    delay(1000)
                }
            }

            val latestTracks by rememberUpdatedState(tracks)
            fun syncQueue() {
                val c = controller() ?: return
                val known = latestTracks.associateBy { it.mediaId }
                val seen = HashMap<Long, Int>()
                queue = (0 until c.mediaItemCount).map { i ->
                    val item = c.getMediaItemAt(i)
                    val id = item.mediaId.toLongOrNull() ?: -1L
                    val occurrence = seen[id] ?: 0
                    seen[id] = occurrence + 1
                    QueueEntry(
                        uid = "$id:$occurrence", mediaId = id,
                        title = item.mediaMetadata.title?.toString().orEmpty(),
                        artist = item.mediaMetadata.artist?.toString().orEmpty(),
                        artworkUri = item.mediaMetadata.artworkUri,
                        durationMs = known[id]?.durationMs
                    )
                }
                queueIndex = c.currentMediaItemIndex
            }
            fun applySpeed() {
                controller()?.setPlaybackParameters(PlaybackParameters(speed, if (pitchLinked) speed else 1f))
            }
            DisposableEffect(controllerFuture) {
                val future = controllerFuture
                var connectedController: MediaController? = null
                var disposed = false
                val playerListener = object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onRepeatModeChanged(mode: Int) { repeatMode = mode; prefs.edit().putInt("repeat", mode).apply() }
                    override fun onShuffleModeEnabledChanged(enabled: Boolean) { shuffleOn = enabled; prefs.edit().putBoolean("shuffle", enabled).apply() }
                    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) { syncQueue() }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        syncQueue()
                        val mediaId = mediaItem?.mediaId?.toLongOrNull()
                        current = mediaId?.let { id -> latestTracks.firstOrNull { it.mediaId == id } }
                        if (mediaId != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) recordPlay(mediaId)
                    }
                }
                future?.addListener({
                    if (!disposed) runCatching {
                        future.get().also { controller ->
                            connectedController = controller
                            // A fresh player starts with the defaults, so restore the saved choices.
                            if (controller.mediaItemCount == 0) {
                                controller.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
                                controller.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
                            }
                            controller.addListener(playerListener)
                            playing = controller.isPlaying
                            repeatMode = controller.repeatMode
                            shuffleOn = controller.shuffleModeEnabled
                            applySpeed()
                            syncQueue()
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

            LaunchedEffect(tab) { if (tab == "Queue") syncQueue() }

            // Keeps the seek bar in step with playback while the Now Playing page is open.
            LaunchedEffect(tab, playing, current) {
                while (tab == "Now Playing" || tab == "Lyrics") {
                    controller()?.let { c ->
                        positionMs = c.currentPosition.coerceAtLeast(0L)
                        durationMs = if (c.duration > 0L) c.duration else (current?.durationMs ?: 0L)
                    }
                    if (!playing) break
                    delay(400)
                }
            }

            val byId = remember(tracks) { tracks.associateBy { it.mediaId } }
            LaunchedEffect(ready) {
                if (ready && current == null) {
                    prefs.getString("last_track", null)?.toLongOrNull()?.let { id ->
                        current = tracks.firstOrNull { it.mediaId == id }
                    }
                }
            }
            fun collectionTracks(key: String): List<TrackEntity> = when {
                key == "Favorites" -> tracks.filter { it.mediaId in favorites }
                key == "Recent" -> recents.mapNotNull { byId[it] }
                key == "Most" -> tracks.filter { (playCounts[it.mediaId] ?: 0) > 0 }.sortedByDescending { playCounts[it.mediaId] ?: 0 }
                key.startsWith("PL:") -> playlists.firstOrNull { it.name == key.removePrefix("PL:") }?.ids.orEmpty().mapNotNull { byId[it] }
                else -> emptyList()
            }

            val homeRecent = remember(tracks, favorites, recents, playCounts, playlists, byId) { collectionTracks("Recent") }
            val homeFavorites = remember(tracks, favorites, recents, playCounts, playlists, byId) { collectionTracks("Favorites") }
            val homeMost = remember(tracks, favorites, recents, playCounts, playlists, byId) { collectionTracks("Most") }

            val newestSongs = remember(tracks) { tracks.sortedByDescending { it.dateAddedSeconds }.take(3) }

            val scheme = if (glassTheme) darkColorScheme(
                primary = GlassBlue, onPrimary = OnGlassBlue, background = GlassInk,
                surface = GlassSurface, surfaceVariant = GlassSurfaceVariant, onBackground = GlassText,
                onSurface = GlassText, onSurfaceVariant = GlassTextSecondary,
                outlineVariant = GlassOutline
            ) else if (dark) darkColorScheme(
                primary = Violet, onPrimary = OnViolet, background = Ink,
                surface = Panel, surfaceVariant = PanelVariantDark, onBackground = TextPrimaryDark,
                onSurface = TextPrimaryDark, onSurfaceVariant = TextSecondaryDark,
                outlineVariant = OutlineDark
            ) else lightColorScheme(
                primary = VioletLight, onPrimary = Color.White,
                background = BackgroundLight, onBackground = TextPrimaryLight,
                surface = Color.White, onSurface = TextPrimaryLight,
                surfaceVariant = PanelVariantLight, onSurfaceVariant = TextSecondaryLight,
                outlineVariant = OutlineLight
            )

            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(LocalGlass provides glassTheme, LocalMotion provides animations, LocalNowPlaying provides (current?.mediaId to playing)) {
                val tint = rememberArtworkTint(current?.let { albumArtworkUri(it.albumId) })
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).background(if (glassTheme) GlassBackground else tintBrush(tint, dark))) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        // Transparent Scaffold surfaces otherwise inherit Compose's default
                        // black LocalContentColor, making labels/icons disappear on dark UI.
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        bottomBar = {
                            AnimatedVisibility(
                                visible = tab != "Now Playing" && !settingsPage,
                                enter = if (animations) slideInVertically { it } + fadeIn() else EnterTransition.None,
                                exit = if (animations) slideOutVertically { it } + fadeOut() else ExitTransition.None
                            ) { FloatingBar(
                                track = current, playing = playing,
                                onHome = { navigate("Home", "") },
                                onSearch = { navigate("Songs", "") },
                                onOpen = { navigate("Now Playing") },
                                onToggle = {
                                    val c = controller()
                                    if (c != null && c.mediaItemCount > 0) { if (c.isPlaying) c.pause() else c.play() }
                                    else current?.let { play(latestTracks, it) }
                                }
                            ) }
                        }
                    ) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding).appear(tab to settingsPage).softEdges()) {
                            when {
                                settingsPage || tab == "Settings" -> SettingsScreen(
                                    dark = dark, onDark = { dark = it; prefs.edit().putBoolean("dark", it).apply() },
                                    glassTheme = glassTheme, onGlassTheme = { glassTheme = it; prefs.edit().putBoolean("glass", it).apply() },
                                    animations = animations, onAnimations = { animations = it; prefs.edit().putBoolean("animations", it).apply() },
                                    showComposer = showComposer, onShowComposer = { showComposer = it; prefs.edit().putBoolean("composer", it).apply() },
                                    sortBy = sortBy, onSort = { sortBy = it; prefs.edit().putString("sort", it).apply() },
                                    trackCount = tracks.size, selectedFolders = selectedFolders,
                                    onAddFolder = { folderPicker.launch(null) },
                                    onRemoveFolder = { folder ->
                                        val updatedFolders = selectedFolders - folder
                                        selectedFolders = updatedFolders
                                        prefs.edit().putStringSet("music_folders", updatedFolders.toSet()).apply()
                                        lifecycleScope.launch { scanning = true; refresh(updatedFolders) { tracks = applyOverrides(it); ready = true }; scanning = false }
                                    },
                                    versionName = BuildConfig.VERSION_NAME,
                                    onBack = { goBack() }
                                )
                                tab == "Now Playing" -> NowPlayingScreen(
                                    current, playing, current?.let { albumArtworkUri(it.albumId) },
                                    positionMs = positionMs, durationMs = durationMs,
                                    repeatMode = repeatMode, shuffleOn = shuffleOn,
                                    favorite = current?.let { it.mediaId in favorites } == true,
                                    onFavorite = { current?.let { toggleFavorite(it.mediaId) } },
                                    speed = speed, onSpeed = { speedDialog = true }, onQueue = { navigate("Queue") },
                                    onSeek = { ms -> positionMs = ms; controller()?.seekTo(ms) },
                                    onRepeat = {
                                        controller()?.let { c ->
                                            c.repeatMode = when (c.repeatMode) {
                                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                                else -> Player.REPEAT_MODE_OFF
                                            }
                                        }
                                    },
                                    onShuffle = { controller()?.let { c -> c.shuffleModeEnabled = !c.shuffleModeEnabled } },
                                    onBack = { goBack() },
                                    onLyrics = { navigate("Lyrics") },
                                    onMore = { optionsFor = current },
                                    onArtist = { current?.let { t -> navigate("Songs", ""); scopeFilter = "Artist" to t.artist } },
                                    onAlbum = { current?.let { t -> navigate("Songs", ""); scopeFilter = "Album" to t.album } },
                                    sleepLabel = when {
                                        sleepState > 0L -> formatDuration(sleepState)
                                        sleepState < 0L -> "End of song"
                                        else -> null
                                    },
                                    onSleep = { sleepDialog = true },
                                    onPrevious = { controller()?.seekToPreviousMediaItem() },
                                    onToggle = {
                                        val c = controller()
                                        if (c != null && c.mediaItemCount > 0) { if (c.isPlaying) c.pause() else c.play() }
                                        else current?.let { play(latestTracks, it) }
                                    },
                                    onNext = { controller()?.seekToNextMediaItem() }
                                )
                                tab == "Lyrics" -> LyricsScreen(
                                    track = current,
                                    lines = lyrics,
                                    positionMs = positionMs,
                                    onSeek = { ms -> positionMs = ms; controller()?.seekTo(ms) },
                                    onAdd = { current?.let { lyricsPickFor = it.mediaId; lyricsPicker.launch(arrayOf("*/*")) } },
                                    onBack = { goBack() }
                                )
                                tab == "Queue" -> QueueScreen(
                                    entries = queue,
                                    currentIndex = queueIndex,
                                    onBack = { goBack() },
                                    onPlayAt = { i -> controller()?.let { c -> c.seekToDefaultPosition(i); c.play() } },
                                    onRemove = { i -> controller()?.removeMediaItem(i) },
                                    onMove = { from, to -> controller()?.moveMediaItem(from, to) },
                                    onClearUpcoming = {
                                        controller()?.let { c ->
                                            val end = c.mediaItemCount
                                            val first = c.currentMediaItemIndex + 1
                                            if (first in 1 until end) c.removeMediaItems(first, end)
                                        }
                                    }
                                )
                                tab == "Home" -> Column(Modifier.fillMaxSize()) {
                                    Box(Modifier.padding(horizontal = 6.dp)) {
                                        Header(onSettings = { navigate(tab, newSettings = true) }, onRefresh = {
                                            if (!permissionGranted) request.launch(permission)
                                            else lifecycleScope.launch {
                                                scanning = true
                                                val before = tracks.mapTo(HashSet()) { it.mediaId }
                                                refresh(selectedFolders) { found ->
                                                    tracks = applyOverrides(found); ready = true
                                                    val added = found.count { it.mediaId !in before }
                                                    val message = if (added > 0) "New songs: $added" else "Library is up to date: ${found.size} songs"
                                                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                                                }
                                                scanning = false
                                            }
                                        })
                                    }
                                    HomeScreen(
                                        songs = (homeRecent + tracks).distinctBy { it.mediaId }.take(4),
                                        byId = byId,
                                        onPlay = { t -> askNotifications(); play(tracks, t); current = t; playing = true },
                                        onMore = { optionsFor = it },
                                        onPlayAll = {
                                            tracks.firstOrNull()?.let { t ->
                                                askNotifications(); controller()?.shuffleModeEnabled = false
                                                play(tracks, t); current = t; playing = true
                                            }
                                        },
                                        onShuffleAll = {
                                            tracks.randomOrNull()?.let { t ->
                                                askNotifications(); controller()?.shuffleModeEnabled = true
                                                play(tracks, t); current = t; playing = true
                                            }
                                        },
                                        libraryCount = tracks.size,
                                        folderCount = tracks.map { it.folderPath }.distinct().size,
                                        favoriteCount = homeFavorites.size,
                                        recentCount = homeRecent.size,
                                        mostCount = homeMost.size,
                                        playlists = playlists,
                                        newest = newestSongs,
                                        mostPlayed = homeMost.filter { it !in newestSongs }.take(3),
                                        onLibrary = { navigate("Songs", "") },
                                        onFolders = { navigate("Folders", "") },
                                        onFavorites = { navigate("Favorites", "") },
                                        onRecent = { navigate("Recent", "") },
                                        onMost = { navigate("Most", "") },
                                        onPlaylist = { navigate("PL:" + it.name, "") },
                                        onNewPlaylist = { newPlaylistTrack = null; newPlaylistOpen = true }
                                    )
                                }
                                tab == "Favorites" || tab == "Recent" || tab == "Most" || tab.startsWith("PL:") -> {
                                    val list = collectionTracks(tab)
                                    val playlistName = if (tab.startsWith("PL:")) tab.removePrefix("PL:") else null
                                    CollectionScreen(
                                        title = when (tab) { "Favorites" -> "Favorites"; "Recent" -> "Recent play"; "Most" -> "Most played"; else -> playlistName.orEmpty() },
                                        tracks = list,
                                        emptyText = when (tab) {
                                            "Favorites" -> "No favorites yet. Tap ⋮ on a song to add one."
                                            "Recent" -> "Songs you play will show up here."
                                            "Most" -> "Your most played songs will show up here."
                                            else -> "This playlist is empty. Tap + to add songs."
                                        },
                                        onBack = { goBack() },
                                        onPlay = { track, shown -> askNotifications(); play(shown, track); current = track; playing = true },
                                        onPlayInOrder = { shown ->
                                            shown.firstOrNull()?.let { first ->
                                                askNotifications(); controller()?.shuffleModeEnabled = false
                                                play(shown, first); current = first; playing = true
                                            }
                                        },
                                        onMore = { optionsFor = it },
                                        menu = playlistName?.let { name ->
                                            PlaylistMenuActions(
                                                onAddSongs = { addSongsFor = name },
                                                onShuffleAll = { shown ->
                                                    if (shown.isNotEmpty()) {
                                                        askNotifications()
                                                        val mixed = shown.shuffled()
                                                        play(mixed, mixed.first()); current = mixed.first(); playing = true
                                                    }
                                                },
                                                onPlayNext = { shown -> enqueue(shown, next = true) },
                                                onAddToQueue = { shown -> enqueue(shown, next = false) },
                                                onAddToPlaylist = { shown -> if (shown.isNotEmpty()) bulkPickerFor = shown },
                                                onRename = { renameTarget = name },
                                                onAddToHome = { pinPlaylistShortcut(name) },
                                                onDelete = { deleteTarget = name },
                                                onRemoveSelected = { picked -> removeAllFromPlaylist(name, picked.map { it.mediaId }.toSet()) },
                                                onMove = { from, to -> reorderPlaylist(name, byId, from, to) }
                                            )
                                        }
                                    )
                                }
                                else -> {
                                    Column(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
                                        Header(onSettings = { navigate(tab, newSettings = true) }, onRefresh = {
                                            if (!permissionGranted) request.launch(permission)
                                            else lifecycleScope.launch {
                                                scanning = true
                                                val before = tracks.mapTo(HashSet()) { it.mediaId }
                                                refresh(selectedFolders) { found ->
                                                    tracks = applyOverrides(found); ready = true
                                                    val added = found.count { it.mediaId !in before }
                                                    val message = if (added > 0) "New songs: $added" else "Library is up to date: ${found.size} songs"
                                                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                                                }
                                                scanning = false
                                            }
                                        })
                                        LibraryDashboard(
                                            tracks = tracks,
                                            selected = tab,
                                            scanning = scanning,
                                            onSelect = { navigate(it) }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        SearchBox(query, { query = it })
                                        Spacer(Modifier.height(10.dp))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text(scopeFilter?.second?.uppercase() ?: (if (tab == "Songs") "YOUR LIBRARY" else "EXPLORE $tab"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
                                                Text(if (tab == "Songs") "${tracks.size} tracks on this device" else "Browse your collection", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(Modifier.weight(1f))
                                            if (scanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                            else Text(sortBy.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        val searchIndex = remember(tracks) { TrackSearchIndex(tracks) }
                                        val filtered = remember(searchIndex, query, tab, sortBy, scopeFilter) {
                                            val base = searchIndex.search(query, tab, sortBy)
                                            scopeFilter?.let { (kind, value) ->
                                                base.filter {
                                                    when (kind) {
                                                        "Album" -> it.album == value
                                                        "Artist" -> it.artist == value
                                                        else -> it.folderPath == value
                                                    }
                                                }
                                            } ?: base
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
                                                        else lifecycleScope.launch { scanning = true; refresh(selectedFolders) { tracks = applyOverrides(it); ready = true }; scanning = false }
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
                                                            onMore = if (screen == "Songs") ({ optionsFor = track }) else null,
                                                            onClick = {
                                                                if (screen == "Albums" || screen == "Artists" || screen == "Folders") {
                                                                    navigate("Songs", "")
                                                                    scopeFilter = when (screen) {
                                                                        "Albums" -> "Album" to track.album
                                                                        "Artists" -> "Artist" to track.artist
                                                                        else -> "Folder" to track.folderPath
                                                                    }
                                                                } else {
                                                                    // Keep the playback queue aligned with the visible result set
                                                                    // (search results, album, artist, or folder), not the whole library.
                                                                    askNotifications()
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
                    optionsFor?.let { t ->
                        val plName = if (tab.startsWith("PL:")) tab.removePrefix("PL:") else null
                        TrackOptionsDialog(
                            track = t,
                            favorite = t.mediaId in favorites,
                            inPlaylist = plName,
                            onFavorite = { toggleFavorite(t.mediaId) },
                            onAddToPlaylist = { optionsFor = null; pickerFor = t },
                            onRemoveFromPlaylist = { plName?.let { removeFromPlaylist(it, t.mediaId) } },
                            onDismiss = { optionsFor = null },
                            onEditInfo = { editFor = t; optionsFor = null },
                            onSetLyrics = { lyricsPickFor = t.mediaId; optionsFor = null; lyricsPicker.launch(arrayOf("*/*")) }
                        )
                    }
                    pickerFor?.let { t ->
                        PlaylistPickerDialog(
                            playlists = playlists,
                            trackId = t.mediaId,
                            onPick = { addToPlaylist(it, t.mediaId); pickerFor = null },
                            onNew = { newPlaylistTrack = t; pickerFor = null; newPlaylistOpen = true },
                            onDismiss = { pickerFor = null }
                        )
                    }
                    editFor?.let { t ->
                        MetadataEditDialog(
                            track = t,
                            saved = overrides[t.mediaId],
                            onSave = { saveOverride(t, it); editFor = null },
                            onReset = { saveOverride(t, null); editFor = null },
                            onDismiss = { editFor = null }
                        )
                    }
                    if (sleepDialog) SleepTimerDialog(
                        active = sleepState != 0L,
                        onPick = { setSleepTimer(it); sleepDialog = false },
                        onDismiss = { sleepDialog = false }
                    )
                    if (speedDialog) SpeedDialog(
                        speed = speed,
                        pitchLinked = pitchLinked,
                        onSpeed = { speed = it; prefs.edit().putFloat("speed", it).apply(); applySpeed() },
                        onPitchLinked = { pitchLinked = it; prefs.edit().putBoolean("pitch_linked", it).apply(); applySpeed() },
                        onDismiss = { speedDialog = false }
                    )
                    bulkPickerFor?.let { picked ->
                        PlaylistPickerDialog(
                            playlists = playlists,
                            trackId = -1L,
                            onPick = { addAllToPlaylist(it, picked.map { t -> t.mediaId }); bulkPickerFor = null },
                            onNew = { newPlaylistBulk = picked; newPlaylistOpen = true; bulkPickerFor = null },
                            onDismiss = { bulkPickerFor = null }
                        )
                    }
                    renameTarget?.let { old ->
                        RenamePlaylistDialog(
                            current = old,
                            onRename = { renamePlaylist(old, it); renameTarget = null },
                            onDismiss = { renameTarget = null }
                        )
                    }
                    addSongsFor?.let { name ->
                        val existing = playlists.firstOrNull { it.name == name }?.ids.orEmpty().toSet()
                        AddSongsDialog(
                            candidates = remember(tracks, existing) { tracks.filter { it.mediaId !in existing }.sortedBy { it.title.lowercase() } },
                            onAdd = { ids -> playlists.firstOrNull { it.name == name }?.let { addAllToPlaylist(it, ids) }; addSongsFor = null },
                            onDismiss = { addSongsFor = null }
                        )
                    }
                    if (newPlaylistOpen) NewPlaylistDialog(
                        onCreate = { createPlaylist(it, newPlaylistTrack, newPlaylistBulk); newPlaylistOpen = false; newPlaylistTrack = null; newPlaylistBulk = emptyList() },
                        onDismiss = { newPlaylistOpen = false; newPlaylistTrack = null; newPlaylistBulk = emptyList() }
                    )
                    deleteTarget?.let { name ->
                        AlertDialog(
                            onDismissRequest = { deleteTarget = null },
                            title = { Text("Delete playlist?") },
                            text = { Text("\"$name\" will be deleted. Your songs are not touched.") },
                            confirmButton = { TextButton(onClick = { deletePlaylist(name); backStack.removeAll { it.first == "PL:$name" }; deleteTarget = null; goBack() }) { Text("Delete") } },
                            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
                        )
                    }
                    if (splash && animations) MusvyraSplash(onFinished = { splash = false })
                    else if (splash) LaunchedEffect(Unit) { splash = false }
                }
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

    private fun mediaItems(all: List<TrackEntity>): List<MediaItem> = all.map { row ->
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

    // "Play next" inserts after the current song, "Add to queue" appends at the end.
    private fun enqueue(list: List<TrackEntity>, next: Boolean) {
        if (list.isEmpty()) return
        val c = controller()
        if (c == null) { Toast.makeText(this, "Player is not ready yet", Toast.LENGTH_SHORT).show(); return }
        val items = mediaItems(list)
        runCatching {
            if (c.mediaItemCount == 0) {
                c.setMediaItems(items); c.prepare(); c.play()
            } else if (next) {
                c.addMediaItems(c.currentMediaItemIndex + 1, items)
            } else {
                c.addMediaItems(items)
            }
        }
        Toast.makeText(this, if (next) "Playing next: ${list.size} songs" else "Added ${list.size} songs to queue", Toast.LENGTH_SHORT).show()
    }

    private fun pinPlaylistShortcut(name: String) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(this, "Your launcher doesn't support home-screen shortcuts", Toast.LENGTH_LONG).show()
            return
        }
        val open = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_PLAYLIST, name)
        val info = ShortcutInfoCompat.Builder(this, "playlist_" + name.hashCode())
            .setShortLabel(name.take(20))
            .setLongLabel(name)
            .setIcon(IconCompat.createWithResource(this, applicationInfo.icon))
            .setIntent(open)
            .build()
        ShortcutManagerCompat.requestPinShortcut(this, info, null)
    }

    private fun play(all: List<TrackEntity>, selected: TrackEntity) {
        val index = all.indexOfFirst { it.mediaId == selected.mediaId }
        if (index < 0) return
        val future = controllerFuture ?: return
        // Building thousands of MediaItems and waiting for the controller are slow, so they run off the main thread.
        lifecycleScope.launch {
            val (items, controller) = withContext(Dispatchers.Default) {
                mediaItems(all) to runCatching { future.get() }.getOrNull()
            }
            runCatching {
                controller?.apply {
                    setMediaItems(items, index, 0)
                    prepare()
                    play()
                }
            }
        }
    }

    companion object { const val EXTRA_PLAYLIST = "dev.novyra.music.PLAYLIST" }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }
}

internal fun albumArtworkUri(albumId: Long): Uri? =
    if (albumId > 0L) Uri.parse("content://media/external/audio/albumart/$albumId") else null
