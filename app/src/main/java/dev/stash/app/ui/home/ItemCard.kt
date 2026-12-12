package dev.stash.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.data.secret.SecretPayload
import dev.stash.app.domain.ItemType
import dev.stash.app.domain.SortOrder
import dev.stash.app.domain.SearchHighlight
import dev.stash.app.ui.secret.AuthResult
import dev.stash.app.ui.secret.BiometricGate
import dev.stash.app.ui.secret.SecretDialog
import dev.stash.app.ui.theme.LocalCodePalette
import dev.stash.app.util.SecretClipboard
import dev.stash.app.util.findFragmentActivity
import dev.stash.app.util.relativeTime
import kotlinx.coroutines.launch

internal fun iconFor(type: String) = when (type) {
    ItemType.CODE.name -> Icons.Default.Code
    ItemType.COMMAND.name -> Icons.Default.Terminal
    ItemType.URL.name -> Icons.Default.Link
    ItemType.ERROR.name -> Icons.Default.ErrorOutline
    ItemType.IDEA.name -> Icons.Default.Lightbulb
    else -> Icons.Default.Description
}

/** One entry of a card's overflow menu. */
internal data class MenuAction(val label: String, val onClick: () -> Unit)

/** A saved item. Secret items render as a locked placeholder; their content is never in the list state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ItemCard(
    item: ItemEntity,
    onCopy: () -> Unit,
    onOpen: (() -> Unit)? = null,
    menu: List<MenuAction> = emptyList(),
    highlight: List<String> = emptyList(),
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    if (onOpen != null) {
        Card(onClick = onOpen, Modifier.fillMaxWidth(), colors = colors) { ItemCardBody(item, onCopy, menu, highlight) }
    } else {
        Card(Modifier.fillMaxWidth(), colors = colors) { ItemCardBody(item, onCopy, menu, highlight) }
    }
}

@Composable
private fun ItemCardBody(item: ItemEntity, onCopy: () -> Unit, menu: List<MenuAction>, highlight: List<String>) {
    val mono = item.type in setOf(ItemType.CODE.name, ItemType.COMMAND.name, ItemType.ERROR.name, ItemType.IMAGE.name)
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
        if (item.secret) Icon(Icons.Default.Lock, contentDescription = "secret", tint = MaterialTheme.colorScheme.primary)
        else Icon(iconFor(item.type), contentDescription = item.type.lowercase(), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.secret) {
                Text("Secret item", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Locked · tap to reveal", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                item.imagePath?.let { Thumbnail(it) }
                if (item.type == ItemType.CODE.name) {
                    val palette = LocalCodePalette.current
                    val rendered = remember(item.id, item.content, item.language, highlight, palette) {
                        val snip = SearchHighlight.build(item.content, highlight)
                        withMarks(CodeHighlighter.highlight(snip.text, item.language, palette), snip.marks)
                    }
                    Text(
                        rendered,
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                        maxLines = 8, overflow = TextOverflow.Ellipsis,
                    )
                } else if (item.content.isNotBlank()) {
                    val rendered = remember(item.id, item.content, highlight) {
                        val snip = SearchHighlight.build(item.content, highlight)
                        withMarks(snip.text, snip.marks)
                    }
                    Text(
                        rendered,
                        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.note.isNotBlank()) Text(
                    withMarks(item.note, SearchHighlight.matches(item.note, highlight)),
                    fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                tagsWithMarks(item.tags, highlight, "· " + (if (item.pinned) "Pinned · " else "") + relativeTime(item.createdAt)),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCopy) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy to clipboard") }
        if (menu.isNotEmpty()) Box {
            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More actions") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                menu.forEach { a -> DropdownMenuItem(text = { Text(a.label) }, onClick = { menuOpen = false; a.onClick() }) }
            }
        } else Spacer(Modifier.width(4.dp))
    }
}

