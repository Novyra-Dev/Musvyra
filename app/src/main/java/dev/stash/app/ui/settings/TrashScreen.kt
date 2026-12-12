package dev.stash.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.stash.app.data.db.ItemEntity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.ItemRepository
import dev.stash.app.ui.home.ItemCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(vm: TrashViewModel, onBack: () -> Unit) {
    var pendingForever by remember { mutableStateOf<ItemEntity?>(null) }
    val items by vm.items.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmEmpty by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    pendingForever?.let { target ->
        dev.stash.app.ui.common.ConfirmDialog(
            title = "Delete for good?",
            text = "This cannot be undone.",
            confirmLabel = "Delete for good", destructive = true,
            onConfirm = { vm.deleteForever(target.id); toast("Deleted for good"); pendingForever = null },
            onDismiss = { pendingForever = null },
        )
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Trash") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (items.isNotEmpty()) IconButton(onClick = { confirmEmpty = true }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Empty trash")
                    }
                },
            )
        },
    ) { pad ->
        if (items.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "The trash is empty.\nDeleted items stay here for ${ItemRepository.TRASH_DAYS} days.",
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
                        ItemCard(item, onCopy = { toast("Restore it to Home to copy it") })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.restore(item); toast("Restored to Home") }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Icon(Icons.Default.Restore, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp)); Text("Restore")
                            }
                            TextButton(
                                onClick = { pendingForever = item },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp)); Text("Delete forever")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) AlertDialog(
        onDismissRequest = { confirmEmpty = false },
        title = { Text("Empty the trash?") },
        text = { Text("All ${items.size} items in the trash will be deleted for good. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { vm.emptyTrash(); confirmEmpty = false }) { Text("Empty trash") } },
        dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
    )
}
