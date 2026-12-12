package dev.stash.app.data.secret

import javax.inject.Inject
import javax.inject.Singleton

/** Short "just authenticated" window so copying/revealing several secrets doesn't prompt every time. */
@Singleton
class SecretSession @Inject constructor() {
    @Volatile private var unlockedAt = Long.MIN_VALUE

    fun unlock(now: Long = System.nanoTime()) { unlockedAt = now }
    fun lock() { unlockedAt = Long.MIN_VALUE }
    fun isUnlocked(now: Long = System.nanoTime()): Boolean =
        unlockedAt != Long.MIN_VALUE && now - unlockedAt in 0..WINDOW_NANOS

    companion object { const val WINDOW_NANOS = 30_000_000_000L }
}
