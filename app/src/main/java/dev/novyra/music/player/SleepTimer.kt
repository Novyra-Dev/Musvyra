package dev.novyra.music.player

/** Length of the fade-out before a timed sleep timer pauses playback. */
internal const val SLEEP_FADE_MS = 8_000L

/** Volume for the last [fadeMs] of a sleep timer: 1.0 while far away, falling to 0.0 at the end. */
internal fun sleepFadeVolume(remainingMs: Long, fadeMs: Long = SLEEP_FADE_MS): Float =
    if (fadeMs <= 0L || remainingMs >= fadeMs) 1f
    else (remainingMs.coerceAtLeast(0L).toFloat() / fadeMs).coerceIn(0f, 1f)

/** Delay before the next timer check: coarse while the end is far away, fine during the fade. */
internal fun sleepNextTickMs(remainingMs: Long, fadeMs: Long = SLEEP_FADE_MS): Long =
    if (remainingMs > fadeMs) (remainingMs - fadeMs).coerceIn(1L, 30_000L) else 200L

/**
 * The sleep timer lives in memory next to the playback service, which owns it: the timer keeps
 * running when the screen is closed, and the Now Playing page only reads it.
 * Times use SystemClock.elapsedRealtime() values that the caller passes in.
 */
internal object SleepTimerState {
    private var endsAtMs = 0L
    private var endOfSong = false

    @Synchronized fun startTimed(minutes: Int, now: Long) { endsAtMs = now + minutes * 60_000L; endOfSong = false }
    @Synchronized fun startEndOfSong() { endsAtMs = 0L; endOfSong = true }
    @Synchronized fun clear() { endsAtMs = 0L; endOfSong = false }
    @Synchronized fun endsAt(): Long = endsAtMs

    /** More than 0: milliseconds left. -1: stops at the end of the current song. 0: no timer. */
    @Synchronized fun remaining(now: Long): Long = when {
        endOfSong -> -1L
        endsAtMs > now -> endsAtMs - now
        else -> 0L
    }
}
