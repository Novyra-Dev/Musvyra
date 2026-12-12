package dev.stash.app.ui.detail

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.ImageStore
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.domain.ItemType
import dev.stash.app.ui.home.CodeHighlighter
import dev.stash.app.ui.theme.LocalCodePalette
import dev.stash.app.util.decodeSampled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Full view of one (non-secret) item with editable note, board and tags.
 * Secret items never reach this screen: Home opens them through the unlock + reveal dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: DetailViewModel, itemId: Long, onBack: () -> Unit) {
    val stored by vm.item.collectAsStateWithLifecycle()
    val boards by vm.boards.collectAsStateWithLifecycle()
    // The state flow keeps the previous item until the new one loads; never show someone else's content.
    val item = stored?.takeIf { it.id == itemId && !it.secret }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun toast(msg: String) {
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg, duration = SnackbarDuration.Short) }
    }
    LaunchedEffect(Unit) { vm.errors.collect { toast(it) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(item?.type?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (item != null && item.content.isNotBlank()) IconButton(onClick = {
                        clipboard.setText(AnnotatedString(item.content)); toast("Copied")
                    }) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy to clipboard") }
                },
            )
        },
    ) { pad ->
        if (item == null) {
            Box(Modifier.padding(pad).fillMaxSize())
        } else {
            DetailBody(item, boards.map { it.id to it.name }, vm, Modifier.padding(pad))
        }
    }
}

@Composable
private fun DetailBody(item: ItemEntity, boards: List<Pair<Long, String>>, vm: DetailViewModel, modifier: Modifier) {
    val mono = item.type in setOf(ItemType.COMMAND.name, ItemType.ERROR.name, ItemType.IMAGE.name)
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item.imagePath?.let { FullImage(it) }

        if (item.content.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (item.imagePath != null) Label("Recognized text")
                SelectionContainer {
                    if (item.type == ItemType.CODE.name) {
                        Text(
                            CodeHighlighter.highlight(item.content, item.language, LocalCodePalette.current),
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            item.content,
                            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        NoteEditor(item, onSave = { vm.saveNote(item.id, it) })
        TagsEditor(item, onSave = { vm.saveTags(item.id, it) })
        BoardPicker(item.boardId, boards, onPick = { vm.setBoard(item.id, it) })
        ReminderControls(
            remindAt = item.remindAt,
            onSet = { vm.setReminder(item.id, it) },
            onClear = { vm.clearReminder(item.id) },
        )

        Text(
            buildString {
                append(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.createdAt)))
                item.language?.let { append(" · ").append(it) }
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun Label(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)

/** Text field with an explicit Save button that only shows while the text differs from what is stored. */
@Composable
private fun SaveableField(
    label: String, stored: String, placeholder: String, minLines: Int, onSave: (String) -> Unit,
) {
    // Keyed on the stored value so a saved (or externally changed) value resets the draft.
    var draft by remember(stored) { mutableStateOf(stored) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text(label) }, placeholder = { Text(placeholder) }, minLines = minLines, maxLines = 8,
        )
        if (draft != stored) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { draft = stored }, Modifier.heightIn(min = 48.dp)) { Text("Discard") }
            TextButton(onClick = { onSave(draft) }, Modifier.heightIn(min = 48.dp)) { Text("Save") }
        }
    }
}

@Composable
private fun NoteEditor(item: ItemEntity, onSave: (String) -> Unit) =
    SaveableField("Note", item.note, "Add a note", minLines = 2, onSave = onSave)

@Composable
private fun TagsEditor(item: ItemEntity, onSave: (String) -> Unit) =
    SaveableField("Tags", item.tags, "Separate tags with spaces", minLines = 1, onSave = onSave)

@Composable
private fun BoardPicker(boardId: Long?, boards: List<Pair<Long, String>>, onPick: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = boards.firstOrNull { it.first == boardId }?.second ?: "No board"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label("Board")
        Box {
            OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(current, Modifier.weight(1f))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("No board") }, onClick = { open = false; onPick(null) })
                boards.forEach { (id, name) ->
                    DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(id) })
                }
            }
        }
    }
}

/** Large preview decoded off the main thread (longest side about 1600 px). */
@Composable
private fun FullImage(fileName: String) {
    val ctx = LocalContext.current.applicationContext
    val bitmap = produceState<ImageBitmap?>(initialValue = null, key1 = fileName) {
        value = withContext(Dispatchers.IO) { decodeSampled(ImageStore.file(ctx, fileName), 1600)?.asImageBitmap() }
    }.value
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF0B0F0C)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = "Saved image", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
        } else Spacer(Modifier.height(140.dp))
    }
}
