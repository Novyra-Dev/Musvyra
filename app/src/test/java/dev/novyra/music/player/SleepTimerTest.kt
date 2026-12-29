package dev.novyra.music.player

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SleepTimerTest {
    @Before @After fun reset() = SleepTimerState.clear()

    @Test fun fullVolumeWhileFarFromTheEnd() {
        assertEquals(1f, sleepFadeVolume(60_000), 0.0001f)
        assertEquals(1f, sleepFadeVolume(SLEEP_FADE_MS), 0.0001f)
    }

    @Test fun volumeFallsLinearlyDuringTheFade() {
        assertEquals(0.5f, sleepFadeVolume(SLEEP_FADE_MS / 2), 0.0001f)
        assertEquals(0.25f, sleepFadeVolume(SLEEP_FADE_MS / 4), 0.0001f)
    }

    @Test fun volumeNeverGoesBelowZero() {
        assertEquals(0f, sleepFadeVolume(0), 0.0001f)
        assertEquals(0f, sleepFadeVolume(-5_000), 0.0001f)
    }

    @Test fun noFadeWhenFadeLengthIsZero() = assertEquals(1f, sleepFadeVolume(10, fadeMs = 0), 0.0001f)

    @Test fun tickIsCoarseWhenFarAndFineDuringTheFade() {
        assertEquals(30_000L, sleepNextTickMs(10 * 60_000L))
        assertEquals(12_000L, sleepNextTickMs(20_000))
        assertEquals(200L, sleepNextTickMs(SLEEP_FADE_MS))
        assertEquals(200L, sleepNextTickMs(100))
    }

    @Test fun timedTimerCountsDownAndEnds() {
        SleepTimerState.startTimed(minutes = 2, now = 1_000)
        assertEquals(121_000L, SleepTimerState.endsAt())
        assertEquals(120_000L, SleepTimerState.remaining(1_000))
        assertEquals(60_000L, SleepTimerState.remaining(61_000))
        assertEquals(0L, SleepTimerState.remaining(121_000))
    }

    @Test fun endOfSongIsReportedAsMinusOne() {
        SleepTimerState.startEndOfSong()
        assertEquals(-1L, SleepTimerState.remaining(5_000))
        assertEquals(0L, SleepTimerState.endsAt())
    }

    @Test fun startingOneKindReplacesTheOther() {
        SleepTimerState.startEndOfSong()
        SleepTimerState.startTimed(minutes = 1, now = 0)
        assertEquals(60_000L, SleepTimerState.remaining(0))
        SleepTimerState.startEndOfSong()
        assertEquals(-1L, SleepTimerState.remaining(0))
    }

    @Test fun clearTurnsTheTimerOff() {
        SleepTimerState.startTimed(minutes = 5, now = 0)
        SleepTimerState.clear()
        assertEquals(0L, SleepTimerState.remaining(0))
        assertEquals(0L, SleepTimerState.endsAt())
    }
}
