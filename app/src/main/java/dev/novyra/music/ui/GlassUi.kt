package dev.novyra.music.ui

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.composed
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import dev.novyra.music.data.TrackEntity

private val DefaultTint = Color(0xFF7A1636)

/** Average color of the current cover, used to tint the whole app. */
@Composable
internal fun rememberArtworkTint(uri: Uri?): Color {
    val context = LocalContext.current
    var tint by remember { mutableStateOf(DefaultTint) }
    LaunchedEffect(uri) {
        val result = uri?.let {
            context.imageLoader.execute(ImageRequest.Builder(context).data(it).allowHardware(false).size(64).build())
        }
        val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        tint = if (bitmap == null) DefaultTint
        else Color(Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0))
    }
    return animateColorAsState(tint, tween(600), label = "tint").value
}

@Composable
internal fun tintBrush(tint: Color, dark: Boolean): Brush {
    val base = MaterialTheme.colorScheme.background
    val top = if (dark) 0.85f else 0.30f
    // Very light covers would hide white text in dark mode.
    val safe = if (dark && tint.luminance() > 0.12f) lerp(Color.Black, tint, 0.12f / tint.luminance()) else tint
    return Brush.verticalGradient(listOf(lerp(base, safe, top), lerp(base, safe, top / 2.5f), base))
}

@Composable
internal fun glass(): Color =
    if (LocalGlass.current) GlassBlue.copy(alpha = 0.13f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.09f)

/** Thin light rim that makes panels read as glass. Does nothing in the other themes. */
internal fun Modifier.glassEdge(shape: Shape): Modifier = composed {
    if (LocalGlass.current) border(1.dp, GlassRim, shape) else this
}

@Composable
internal fun Cover(uri: Uri?, modifier: Modifier) {
    Box(modifier.background(glass()), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.MusicNote, null)
        if (uri != null) AsyncImage(uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Surface(onClick = onClick, interactionSource = source, shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = if (LocalGlass.current) .55f else .94f), modifier = Modifier.size(58.dp).bounce(source).glassEdge(CircleShape)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label) }
    }
}

/** Floating bar: home, mini player pill, search. */
@Composable
internal fun FloatingBar(
    track: TrackEntity?, playing: Boolean,
    onHome: () -> Unit, onSearch: () -> Unit, onOpen: () -> Unit, onToggle: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically
    ) {
        RoundButton(Icons.Default.Home, "Home", onHome)
        if (track == null) Spacer(Modifier.weight(1f))
        else Surface(onClick = onOpen, shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = if (LocalGlass.current) .55f else .94f), modifier = Modifier.weight(1f).height(58.dp).glassEdge(CircleShape)) {
            Row(Modifier.padding(horizontal = 7.dp).appear(track.mediaId), verticalAlignment = Alignment.CenterVertically) {
                val angle = remember { Animatable(0f) }
                val motion = LocalMotion.current
                LaunchedEffect(playing, motion) {
                    while (playing && motion) {
                        angle.animateTo(angle.value + 360f, tween(9000, easing = LinearEasing))
                    }
                }
                Cover(albumArtworkUri(track.albumId), Modifier.size(44.dp).graphicsLayer { rotationZ = angle.value }.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp).clip(CircleShape))
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onToggle) { PopIcon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") }
            }
        }
        RoundButton(Icons.Default.Search, "Search", onSearch)
    }
}

private class Shortcut(val label: String, val count: Int, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))

@Composable
private fun BigCard(title: String, subtitle: String, uri: Uri?, icon: ImageVector, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(150.dp).appear(title).bounce(source).clickable(source, indication = null, onClick = onClick)) {
        Box(Modifier.size(150.dp).clip(RoundedCornerShape(22.dp)).background(glass()).glassEdge(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(52.dp))
            if (uri != null) AsyncImage(uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun HomeScreen(
    songs: List<TrackEntity>, byId: Map<Long, TrackEntity>,
    libraryCount: Int, folderCount: Int, favoriteCount: Int, recentCount: Int, mostCount: Int,
    playlists: List<Playlist>,
    newest: List<TrackEntity>, mostPlayed: List<TrackEntity>,
    onPlay: (TrackEntity) -> Unit, onMore: (TrackEntity) -> Unit,
    onPlayAll: () -> Unit, onShuffleAll: () -> Unit,
    onLibrary: () -> Unit, onFolders: () -> Unit, onFavorites: () -> Unit, onRecent: () -> Unit, onMost: () -> Unit,
    onPlaylist: (Playlist) -> Unit, onNewPlaylist: () -> Unit
) {
    val shortcuts = listOf(
        Shortcut("Library", libraryCount, Icons.Default.MusicNote, onLibrary),
        Shortcut("Folders", folderCount, Icons.Default.Folder, onFolders),
        Shortcut("Favorites", favoriteCount, Icons.Default.Favorite, onFavorites),
        Shortcut("Recent", recentCount, Icons.Default.History, onRecent),
        Shortcut("Most played", mostCount, Icons.Default.GraphicEq, onMost)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        if (songs.isNotEmpty()) {
            val playSource = remember { MutableInteractionSource() }
            val shuffleSource = remember { MutableInteractionSource() }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).appear(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlayAll, modifier = Modifier.weight(1f).height(52.dp).bounce(playSource), interactionSource = playSource) {
                    Icon(Icons.Default.PlayArrow, null)
                    Text("Play all", Modifier.padding(start = 6.dp))
                }
                FilledTonalButton(onClick = onShuffleAll, modifier = Modifier.weight(1f).height(52.dp).bounce(shuffleSource), interactionSource = shuffleSource) {
                    Icon(Icons.Default.Shuffle, null)
                    Text("Shuffle", Modifier.padding(start = 6.dp))
                }
            }
            SectionTitle("Songs")
            Column(Modifier.appear(delayMs = 60).clip(RoundedCornerShape(24.dp)).background(glass()).glassEdge(RoundedCornerShape(24.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                songs.forEach { t ->
                    TrackCard(t.title, "${t.artist} • ${t.album}", null, "", t.mediaId, albumArtworkUri(t.albumId), { onPlay(t) }, { onMore(t) })
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { SectionTitle("Your playlists") }
            IconButton(onClick = onNewPlaylist) { Icon(Icons.Default.Add, "New playlist") }
        }
        if (playlists.isEmpty()) Text("No playlists yet. Tap + to create one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(Modifier.appear(delayMs = 140), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            items(playlists, key = { it.name }) { p ->
                val uri = p.ids.firstNotNullOfOrNull { byId[it] }?.let { albumArtworkUri(it.albumId) }
                BigCard(p.name, "${p.ids.size} songs", uri, Icons.Default.QueueMusic) { onPlaylist(p) }
            }
        }
        SectionTitle("Browse")
        LazyRow(Modifier.appear(delayMs = 140), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            items(shortcuts, key = { it.label }) { s -> BigCard(s.label, "${s.count}", null, s.icon, s.onClick) }
        }
        // Newest songs, then most played, without headings.
        val resize = if (LocalMotion.current) Modifier.animateContentSize() else Modifier
        listOf(newest, mostPlayed).forEachIndexed { index, group ->
            if (group.isNotEmpty()) {
                Spacer(Modifier.height(Space.lg))
                Column(Modifier.fillMaxWidth().appear(delayMs = 200 + index * 80).then(resize).clip(RoundedCornerShape(24.dp)).background(glass()).glassEdge(RoundedCornerShape(24.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                    group.forEach { t ->
                        TrackCard(t.title, "${t.artist} • ${t.album}", null, "", t.mediaId, albumArtworkUri(t.albumId), { onPlay(t) }, { onMore(t) })
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
