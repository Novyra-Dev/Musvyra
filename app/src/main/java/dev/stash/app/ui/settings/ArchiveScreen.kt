package dev.stash.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.stash.app.data.db.ItemEntity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.ui.home.ItemCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(vm: ArchiveViewModel, onBack: () -> Unit) {
    var pendingDelete by remember { mutableStateOf<ItemEntity?>(null) }
    val items by vm.items.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun toast(msg: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(msg, action, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onAction()
        }
    }

    pendingDelete?.let { target ->
        dev.stash.app.ui.common.ConfirmDialog(
            title = "Delete this item?",
            text = "It moves to Trash for 30 days. You can undo right after.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = { vm.delete(target); toast("Deleted", "Undo") { vm.restore(target) }; pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Archive") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        if (items.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Nothing archived.\nSwipe a card right on Home to archive it.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                Modifier.padding(pad), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    Column {
                        ItemCard(item, onCopy = {
                            if (item.secret) toast("Locked. Restore it to Home to open it.")
                            else if (item.content.isBlank()) toast("No text to copy")
                            else { clipboard.setText(AnnotatedString(item.content)); toast("Copied") }
                        })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.unarchive(item.id); toast("Restored to Home") }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Icon(Icons.Default.Unarchive, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp)); Text("Restore")
                            }
                            TextButton(
                                onClick = { pendingDelete = item },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp)); Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
