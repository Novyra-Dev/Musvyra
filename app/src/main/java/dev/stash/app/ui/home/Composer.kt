package dev.stash.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Always-visible input at the bottom of the home screen, like a chat box: type or paste, press send.
 * It replaces the "+" button so saving something takes one step instead of three.
 */
@Composable
internal fun Composer(canSecret: Boolean, pasteSource: () -> String, onSend: (text: String, secret: Boolean) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var secret by rememberSaveable { mutableStateOf(false) }
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            IconButton(onClick = { text = (text + pasteSource()) }) {
                Icon(Icons.Default.ContentPaste, contentDescription = "Paste from clipboard")
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f),
                placeholder = { Text(if (secret) "Save a secret (encrypted)" else "Save something…") },
                maxLines = 5, shape = RoundedCornerShape(24.dp),
            )
            if (canSecret) IconButton(onClick = { secret = !secret }) {
                Icon(
                    if (secret) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = if (secret) "Secret: on" else "Secret: off",
                    tint = if (secret) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledIconButton(
                onClick = { onSend(text, secret); text = ""; secret = false },
                enabled = text.isNotBlank(),
                modifier = Modifier.padding(start = 4.dp, end = 8.dp, bottom = 4.dp),
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Save") }
        }
    }
}
