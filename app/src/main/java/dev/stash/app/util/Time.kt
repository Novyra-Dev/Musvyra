package dev.stash.app.util

import android.text.format.DateUtils

/** "5 min. ago", "Yesterday", ... localized by the platform. */
fun relativeTime(millis: Long, now: Long = System.currentTimeMillis()): String =
    DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
