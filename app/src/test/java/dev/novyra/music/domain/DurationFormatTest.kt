package dev.novyra.music.domain

import dev.novyra.music.ui.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {
    @Test fun formatsMinutesAndSeconds() = assertEquals("3:07", formatDuration(187_000))
    @Test fun formatsZero() = assertEquals("0:00", formatDuration(0))
    @Test fun formatsHours() = assertEquals("1:01:01", formatDuration(3_661_000))
    @Test fun clampsNegativeDurations() = assertEquals("0:00", formatDuration(-500))
}
