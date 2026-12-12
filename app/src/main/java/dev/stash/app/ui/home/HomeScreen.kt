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

private fun ItemType.title() = name.lowercase().replaceFirstChar { it.uppercase() }

private data class Revealed(val item: ItemEntity, val payload: SecretPayload)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: HomeViewModel, onOpenBoards: () -> Unit, onOpenSettings: () -> Unit, onOpenItem: (Long) -> Unit,
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    // A swipe only asks; the change happens after the user confirms.
    var pending by remember { mutableStateOf<Pair<ItemEntity, Boolean>?>(null) } // true = archive
    // Ask for the next page when the last visible row is within 5 of the end.
    val nearEnd by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= items.size - 5 } }
    LaunchedEffect(nearEnd, items.size) { if (nearEnd && items.isNotEmpty()) vm.loadMore() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    // Not saveable on purpose: rotating or recreating the screen closes the decrypted view.
    var revealed by remember { mutableStateOf<Revealed?>(null) }

    fun toast(msg: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(msg, action, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
    }
    LaunchedEffect(Unit) { vm.errors.collect { toast(it) } }

    fun secretsAvailable() = BiometricGate.isAvailable(context)

    /** Runs [block] now if recently unlocked, otherwise after a biometric / screen-lock prompt. */
    fun requireAuth(title: String, block: () -> Unit) {
        if (vm.session.isUnlocked()) { block(); return }
        val a = activity
        if (a == null || !secretsAvailable()) {
            toast("Set up a screen lock or fingerprint to open secrets"); return
        }
        BiometricGate.authenticate(a, title) { r ->
            when (r) {
                AuthResult.Success -> { vm.session.unlock(); block() }
                is AuthResult.Error -> if (!r.userCancelled) toast(r.message)
            }
        }
    }

    fun reveal(item: ItemEntity) = requireAuth("Unlock secret") {
        scope.launch {
            val p = vm.reveal(item)
            if (p == null) toast("Couldn't decrypt this item") else revealed = Revealed(item, p)
        }
    }

    fun copySecret(item: ItemEntity) = requireAuth("Copy secret") {
        scope.launch {
            val p = vm.reveal(item)
            if (p == null) toast("Couldn't decrypt this item")
            else { SecretClipboard.copy(context, p.content); toast("Copied · clears in 45 s") }
        }
    }

    fun menuFor(item: ItemEntity): List<MenuAction> = listOf(
        MenuAction(if (item.pinned) "Unpin" else "Pin to top") { vm.togglePin(item) },
    ) + when {
        item.secret -> listOf(
            MenuAction("Reveal") { reveal(item) },
            MenuAction("Remove secret flag") {
                requireAuth("Remove secret flag") { vm.removeSecret(item.id); toast("No longer secret") }
            },
        )
        item.type == ItemType.IMAGE.name -> emptyList()
        else -> listOf(MenuAction("Mark as secret") {
            if (!secretsAvailable()) toast("Set up a screen lock or fingerprint first")
            else { vm.makeSecret(item.id); toast("Encrypted", "Undo") { vm.removeSecret(item.id) } }
        })
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Composer(
                canSecret = remember { secretsAvailable() },
                pasteSource = { clipboard.getText()?.text.orEmpty() },
                onSend = { text, secret ->
                    vm.capture(text, secret)
                    toast(if (secret) "Saved · encrypted" else "Saved")
                },
            )
        },
    ) { pad ->
        pending?.let { (target, archive) ->
            dev.stash.app.ui.common.ConfirmDialog(
                title = if (archive) "Archive this item?" else "Delete this item?",
                text = if (archive) "You can restore it from Settings > Archive." else "It moves to Trash for 30 days. You can undo right after.",
                confirmLabel = if (archive) "Archive" else "Delete",
                destructive = !archive,
                onConfirm = {
                    pending = null
                    if (archive) { vm.archive(target); toast("Archived", "Undo") { vm.unarchive(target.id) } }
                    else { vm.delete(target); toast("Deleted", "Undo") { vm.restore(target) } }
                },
                onDismiss = { pending = null },
            )
        }
        Column(Modifier.padding(pad)) {
            SearchBar(
                query = query, onQuery = vm::setQuery,
                onOpenBoards = onOpenBoards, onOpenSettings = onOpenSettings,
            )
            FilterBars(vm)
            if (items.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isBlank()) "Nothing here yet.\nType below, or share from WhatsApp or any app." else "No matches.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        SwipeCard(
                            item = item,
                            menu = menuFor(item),
                            highlight = SearchHighlight.terms(query),
                            onOpen = if (item.secret) ({ reveal(item) }) else ({ onOpenItem(item.id) }),
                            onArchive = { pending = item to true },
                            onDelete = { pending = item to false },
                            onCopy = {
                                when {
                                    item.secret -> copySecret(item)
                                    item.content.isBlank() -> toast("No text to copy")
                                    else -> { clipboard.setText(AnnotatedString(item.content)); toast("Copied") }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    revealed?.let { r ->
        SecretDialog(
            payload = r.payload,
            onCopy = { SecretClipboard.copy(context, r.payload.content); toast("Copied · clears in 45 s") },
            onRemoveFlag = { vm.removeSecret(r.item.id); revealed = null; toast("No longer secret") },
            onDismiss = { revealed = null },
        )
    }
}

/** Search box plus the Boards and Settings buttons. */
@Composable
private fun SearchBar(
    query: String, onQuery: (String) -> Unit,
    onOpenBoards: () -> Unit, onOpenSettings: () -> Unit,
) {
    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query, onValueChange = onQuery, modifier = Modifier.weight(1f),
            placeholder = { Text("Search Stash") }, singleLine = true, shape = RoundedCornerShape(16.dp),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            },
        )
        IconButton(onClick = onOpenBoards) { Icon(Icons.Default.Folder, contentDescription = "Boards") }
        IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
    }
}

/** Two chip rows: item type first, then sort, date and boards, separated into visible groups. */
@Composable
private fun FilterBars(vm: HomeViewModel) {
    val filters by vm.filters.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val boards by vm.boards.collectAsStateWithLifecycle()
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(filters.type == null, { vm.setType(null) }, { Text("All") }) }
        items(ItemType.entries) { t ->
            FilterChip(filters.type == t.name, { vm.setType(if (filters.type == t.name) null else t.name) }, { Text(t.title()) })
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            FilterChip(
                selected = sort != SortOrder.NEWEST, onClick = { vm.cycleSort() }, label = { Text("Sort: ${sort.label}") },
                leadingIcon = { Icon(Icons.Default.SwapVert, contentDescription = null, Modifier.size(16.dp)) },
            )
        }
        item { GroupDivider() }
        items(DateFilter.entries) { d -> FilterChip(filters.date == d, { vm.setDate(d) }, { Text(d.label) }) }
        if (boards.isNotEmpty()) item { GroupDivider() }
        items(boards, key = { it.id }) { b ->
            FilterChip(
                selected = filters.boardId == b.id,
                onClick = { vm.setBoard(if (filters.boardId == b.id) null else b.id) },
                label = { Text(b.name) },
                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, Modifier.size(16.dp)) },
            )
        }
    }
}

@Composable
private fun GroupDivider() {
    Box(Modifier.height(24.dp).width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeCard(
    item: ItemEntity, menu: List<MenuAction>, onOpen: (() -> Unit)?,
    onArchive: () -> Unit, onDelete: () -> Unit, onCopy: () -> Unit,
    highlight: List<String> = emptyList(),
) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> { onArchive(); false } // keep the card until confirmed
            SwipeToDismissBoxValue.EndToStart -> { onDelete(); false }
            else -> false
        }
    })
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(
                    if (toRight) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                    RoundedCornerShape(12.dp),
                ).padding(horizontal = 20.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    if (toRight) Icons.Default.Archive else Icons.Default.Delete,
                    contentDescription = if (toRight) "Archive" else "Delete",
                )
            }
        },
    ) { ItemCard(item, onCopy, onOpen, menu, highlight) }
}
