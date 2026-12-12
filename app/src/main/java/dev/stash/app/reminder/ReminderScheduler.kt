package dev.stash.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Arms one alarm per item. Uses inexact alarms (no SCHEDULE_EXACT_ALARM permission): Android may
 * delay them by a few minutes, which is fine for reminders and keeps the app's permissions minimal.
 * Alarms don't survive reboot or app update; BootReceiver re-arms them.
 */
@Singleton
class ReminderScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(itemId: Long, at: Long) {
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fireIntent(itemId))
    }

    fun cancel(itemId: Long) {
        alarms.cancel(fireIntent(itemId))
    }

    private fun fireIntent(itemId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        itemId.toInt(),
        Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(EXTRA_ID, itemId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val EXTRA_ID = "item_id"
    }
}
