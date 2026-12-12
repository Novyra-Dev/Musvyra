package dev.stash.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.stash.app.data.backup.ImportMode
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val MIN_PASSWORD = 8
private val CARD_SHAPE = RoundedCornerShape(20.dp)
private val BUTTON_HEIGHT = 52.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: BackupViewModel, onBack: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    // Passwords live in memory only (never rememberSaveable) and are cleared after use.
    var exportPw by remember { mutableStateOf("") }
    var exportPw2 by remember { mutableStateOf("") }
    var importPw by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var pendingPw by remember { mutableStateOf<CharArray?>(null) }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pw = pendingPw
        pendingPw = null
        if (uri != null && pw != null) vm.exportBackup(uri, pw) else pw?.fill('\u0000')
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingImport = uri
        } else {
            pendingPw?.fill('\u0000')
            pendingPw = null
        }
    }

    fun finishImport(mode: ImportMode) {
        val pw = pendingPw
        val uri = pendingImport
        pendingPw = null
        pendingImport = null
        if (uri != null && pw != null) vm.importBackup(uri, pw, mode) else pw?.fill('\u0000')
    }

    fun cancelImport() {
        pendingPw?.fill('\u0000')
        pendingPw = null
        pendingImport = null
    }

    val mismatch = exportPw2.isNotEmpty() && exportPw != exportPw2
    val exportOk = exportPw.length >= MIN_PASSWORD && exportPw == exportPw2 && !busy
    val visual: VisualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation()

    @Composable
    fun ShowToggle() {
        IconButton(onClick = { showPw = !showPw }, modifier = Modifier.size(48.dp)) {
            Icon(
                if (showPw) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (showPw) "Hide password" else "Show password",
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Backup") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Export ----
            Card(
                shape = CARD_SHAPE,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Export", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Saves items, boards, images and secret items into one encrypted file. " +
                            "Save it anywhere, including a folder that Syncthing syncs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = exportPw,
                        onValueChange = { exportPw = it },
                        singleLine = true,
                        label = { Text("Password (at least $MIN_PASSWORD characters)") },
                        visualTransformation = visual,
                        trailingIcon = { ShowToggle() },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = exportPw2,
                        onValueChange = { exportPw2 = it },
                        singleLine = true,
                        label = { Text("Repeat password") },
                        isError = mismatch,
                        supportingText = { if (mismatch) Text("Passwords don't match") },
                        visualTransformation = visual,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Calm warning: tonal container instead of alarm-red text.
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            "There is no password recovery. Without the password, the backup can't be opened.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    Button(
                        onClick = {
                            pendingPw = exportPw.toCharArray()
                            exportPw = ""
                            exportPw2 = ""
                            exportLauncher.launch("stash-backup-${LocalDateTime.now().format(STAMP)}.stashbk")
                        },
                        enabled = exportOk,
                        modifier = Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
                    ) { Text("Export backup") }
                }
            }

            // ---- Restore ----
            Card(
                shape = CARD_SHAPE,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Restore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Enter the password of the backup you want to restore, then choose the file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = importPw,
                        onValueChange = { importPw = it },
                        singleLine = true,
                        label = { Text("Backup password") },
                        visualTransformation = visual,
                        trailingIcon = { ShowToggle() },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            pendingPw = importPw.toCharArray()
                            importPw = ""
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = importPw.isNotEmpty() && !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
                    ) { Text("Choose backup file") }
                }
            }
        }
    }

    pendingImport?.let {
        AlertDialog(
            onDismissRequest = { cancelImport() },
            title = { Text("Restore backup") },
            text = {
                Text(
                    "Merge adds the backup's items next to what you already have. " +
                        "Replace deletes everything in Stash first, then restores the backup."
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { finishImport(ImportMode.MERGE) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Merge")
                    }
                    TextButton(
                        onClick = { finishImport(ImportMode.REPLACE) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Replace all") }
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelImport() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            },
        )
    }
}

private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
