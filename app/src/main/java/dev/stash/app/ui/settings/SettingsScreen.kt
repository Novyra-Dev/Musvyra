package dev.stash.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.settings.AppSettings
import dev.stash.app.data.settings.ClipboardMode
import dev.stash.app.data.settings.FontSize
import dev.stash.app.data.settings.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit, onOpenArchive: () -> Unit, onOpenTrash: () -> Unit, onOpenBackup: () -> Unit) {
    val loaded by vm.settings.collectAsStateWithLifecycle()
    val boards by vm.boards.collectAsStateWithLifecycle()
    val s = loaded ?: AppSettings()
    val ctx = LocalContext.current
    // A default board that no longer exists is shown (and treated) as "None".
    val defaultBoard = boards.firstOrNull { it.id == s.defaultBoardId }?.id

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Section("Appearance")
            Subheading("Theme")
            ThemeMode.entries.forEach { m ->
                RadioRow(m.label, m.description, s.theme == m) { vm.setTheme(m) }
            }
            Subheading("Font size")
            FontSize.entries.forEach { f ->
                RadioRow(f.label, null, s.fontSize == f) { vm.setFontSize(f) }
            }

            Section("Capture")
            Subheading("Clipboard button")
            ClipboardMode.entries.forEach { mode ->
                RadioRow(mode.label, mode.description, s.clipboardMode == mode) { vm.setClipboardMode(mode) }
            }
            Subheading("Default board")
            RadioRow("None", "New items are left unassigned", defaultBoard == null) { vm.setDefaultBoard(null) }
            boards.forEach { b -> RadioRow(b.name, null, defaultBoard == b.id) { vm.setDefaultBoard(b.id) } }
            if (boards.isEmpty()) Text(
                "Create a board first to pick a default.",
                Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            ListItem(
                headlineContent = { Text("Close automatically after saving") },
                supportingContent = { Text("When you haven't typed or changed anything, the Save to Stash sheet closes by itself.") },
                trailingContent = { Switch(checked = s.autoCloseShare, onCheckedChange = null) },
                modifier = Modifier.heightIn(min = 56.dp).clickable { vm.setAutoCloseShare(!s.autoCloseShare) },
            )

            Section("Data")
            ListItem(
                headlineContent = { Text("Archive") },
                supportingContent = { Text("Items you swiped away. Restore or delete them.") },
                leadingContent = { Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onOpenArchive),
            )
            ListItem(
                headlineContent = { Text("Trash") },
                supportingContent = { Text("Deleted items stay here for 30 days, then they are removed for good.") },
                leadingContent = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onOpenTrash),
            )
            ListItem(
                headlineContent = { Text("Backup and restore") },
                supportingContent = { Text("One encrypted file with your items, boards and images.") },
                leadingContent = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onOpenBackup),
            )

            Section("Storage")
            ListItem(
                headlineContent = { Text("Move to SD card") },
                supportingContent = {
                    Text("Opens the Android app info. Tap Storage, then Change, if your phone supports moving apps to an SD card. Many phones do not.")
                },
                leadingContent = { Icon(Icons.Default.SdStorage, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.heightIn(min = 56.dp).clickable {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
            )

            Section("Privacy")
            Text(
                "Stash has no internet permission, no account, no analytics and no ads. Everything stays on this device.",
                Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )

            Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("from", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                Text("Novyra", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
    )
}

/** One selectable row; the whole row is the touch target (min 48dp) and announces as a radio button. */
@Composable
private fun RadioRow(label: String, supporting: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) Text(
                supporting, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Subheading(title: String) {
    Text(
        title, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
    )
}
