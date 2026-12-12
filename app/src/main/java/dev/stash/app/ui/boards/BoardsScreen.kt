package dev.stash.app.ui.boards

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.db.BoardEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardsScreen(vm: BoardsViewModel, onBack: () -> Unit, onExport: (BoardEntity) -> Unit) {
    val boards by vm.boards.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<BoardEntity?>(null) }
    var deleting by remember { mutableStateOf<BoardEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Boards") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Default.Add, contentDescription = "New board")
            }
        },
    ) { pad ->
        if (boards.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No boards yet.\nTap + to create one (e.g. \"Project X\").", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(boards, key = { it.id }) { b ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(b.name, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { onExport(b) }) { Icon(Icons.Default.IosShare, contentDescription = "Export ${b.name} as Markdown") }
                            IconButton(onClick = { renaming = b }) { Icon(Icons.Default.Edit, contentDescription = "Rename ${b.name}") }
                            IconButton(onClick = { deleting = b }) { Icon(Icons.Default.Delete, contentDescription = "Delete ${b.name}") }
                        }
                    }
                }
            }
        }
    }

    if (creating) NameDialog("New board", "", { creating = false }) { vm.create(it); creating = false }
    renaming?.let { b -> NameDialog("Rename board", b.name, { renaming = null }) { vm.rename(b.id, it); renaming = null } }
    deleting?.let { b ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${b.name}\"?") },
            text = { Text("The board is removed. Its items stay in Stash.") },
            confirmButton = { TextButton(onClick = { vm.delete(b.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
