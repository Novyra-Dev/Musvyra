package dev.stash.app.reminder

import java.time.Instant
import java.time.ZoneId

/** Pure time math for the quick reminder options, kept free of Android so it can be unit tested. */
object ReminderTime {
    private const val HOUR_MS = 3_600_000L

    fun inOneHour(now: Long): Long = now + HOUR_MS

    /** 09:00 local time on the day after [now]. */
    fun tomorrowNineAm(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
            .atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
}
