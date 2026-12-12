package dev.stash.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.stash.app.data.ItemRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the alarm (show the notification) and the notification's "Done" button. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: ItemRepository

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> fire(context, id)
                    ACTION_DONE -> {
                        repo.clearReminder(id)
                        ReminderNotifier.cancel(context, id)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun fire(context: Context, id: Long) {
        val item = repo.reminderTarget(id) ?: return // deleted in the meantime
        val due = item.remindAt ?: return           // cancelled in the meantime
        if (due > System.currentTimeMillis() + 60_000L) return // rescheduled to a later time
        ReminderNotifier.show(context, item)
        repo.clearReminder(id)
    }

    companion object {
        const val ACTION_FIRE = "dev.stash.app.reminder.FIRE"
        const val ACTION_DONE = "dev.stash.app.reminder.DONE"
    }
}
