package dev.stash.app.ui.secret

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import dev.stash.app.data.secret.SecretPayload

/** Shows decrypted content. The dialog window is FLAG_SECURE: no screenshots or recents thumbnail. */
@Composable
fun SecretDialog(payload: SecretPayload, onCopy: () -> Unit, onRemoveFlag: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Secret") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectionContainer { Text(payload.content, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) }
                if (payload.note.isNotBlank()) Text(
                    payload.note, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onRemoveFlag, Modifier.heightIn(min = 48.dp)) { Text("Remove secret flag") }
            }
        },
        confirmButton = { TextButton(onClick = onCopy, Modifier.heightIn(min = 48.dp)) { Text("Copy") } },
        dismissButton = { TextButton(onClick = onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Close") } },
    )
}
