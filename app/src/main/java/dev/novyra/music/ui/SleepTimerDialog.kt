package dev.novyra.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Choices for the sleep timer: minutes, or -1 for "end of this song". */
internal val SLEEP_CHOICES = listOf(
    15 to "15 minutes",
    30 to "30 minutes",
    45 to "45 minutes",
    60 to "1 hour",
    -1 to "End of this song"
)

/** Calls [onPick] with minutes (> 0), -1 for end of song, or 0 to turn the timer off. */
@Composable
internal fun SleepTimerDialog(active: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
                SLEEP_CHOICES.forEach { (value, label) ->
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(value) }.padding(vertical = 12.dp)
                    )
                }
                Text(
                    "Music fades out and pauses when the time is up.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = if (active) ({ TextButton(onClick = { onPick(0) }) { Text("Turn off timer") } }) else null
    )
}
