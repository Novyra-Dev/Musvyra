package dev.stash.app.ui.detail

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.stash.app.reminder.ReminderNotifier
import dev.stash.app.reminder.ReminderTime
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

@Composable
fun ReminderControls(remindAt: Long?, onSet: (Long) -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    var showOptions by remember { mutableStateOf(false) }
    var pendingAt by remember { mutableStateOf<Long?>(null) }

    // Asked the first time a reminder is set. The reminder is saved either way; denial only means no popup.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val at = pendingAt
        pendingAt = null
        if (at != null) {
            onSet(at)
            if (!granted) Toast.makeText(context, "Notifications are off, so this reminder won't pop up.", Toast.LENGTH_LONG).show()
        }
    }

    fun schedule(at: Long) {
        if (at <= System.currentTimeMillis()) {
            Toast.makeText(context, "Pick a time in the future", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ReminderNotifier.canNotify(context) && Build.VERSION.SDK_INT >= 33) {
            pendingAt = at
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSet(at)
        }
    }

    fun pickDateTime() {
        val now = Calendar.getInstance()
        DatePickerDialog(context, { _, y, m, d ->
            TimePickerDialog(context, { _, h, min ->
                schedule(Calendar.getInstance().apply {
                    set(y, m, d, h, min, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis)
            }, 9, 0, true).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Reminder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (remindAt != null) {
            Text(
                "Remind you on ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(remindAt))}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showOptions = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change") }
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove") }
            }
        } else {
            OutlinedButton(
                onClick = { showOptions = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Remind me") }
        }
    }

    if (showOptions) {
        AlertDialog(
            onDismissRequest = { showOptions = false },
            title = { Text("Remind me") },
            text = {
                Column {
                    OptionRow("In 1 hour") {
                        showOptions = false
                        schedule(ReminderTime.inOneHour(System.currentTimeMillis()))
                    }
                    OptionRow("Tomorrow at 9:00") {
                        showOptions = false
                        schedule(ReminderTime.tomorrowNineAm(System.currentTimeMillis()))
                    }
                    OptionRow("Pick date and time") {
                        showOptions = false
                        pickDateTime()
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showOptions = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun OptionRow(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(label, modifier = Modifier.fillMaxWidth())
    }
}
