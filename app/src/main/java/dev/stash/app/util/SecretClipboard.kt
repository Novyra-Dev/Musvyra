package dev.stash.app.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies [text] flagged as sensitive (hides the preview in Android 13+ clipboard UI) and clears it
 * again after [clearAfterMs] if our clip is still the current one.
 *
 * Each copy replaces the timer of the copy before it, so the clear always happens [clearAfterMs]
 * after the LAST copy, never earlier.
 */
object SecretClipboard {
    internal const val LABEL = "Stash secret"
    private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    const val CLEAR_AFTER_MS = 45_000L

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var latestCopy = 0L
    private var pendingClear: Runnable? = null

    fun copy(context: Context, text: String, clearAfterMs: Long = CLEAR_AFTER_MS) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(LABEL, text)
        clip.description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
        cm.setPrimaryClip(clip)

        latestCopy += 1
        val myCopy = latestCopy
        pendingClear?.let(handler::removeCallbacks)
        val clear = Runnable {
            val label = cm.primaryClipDescription?.label?.toString()
            if (shouldClear(myCopy, latestCopy, label)) cm.clearPrimaryClip()
            pendingClear = null
        }
        pendingClear = clear
        handler.postDelayed(clear, clearAfterMs)
    }

    /** Only the newest copy may clear, and only while the clipboard still holds our own clip. */
    internal fun shouldClear(myCopy: Long, latestCopy: Long, clipLabel: String?): Boolean =
        myCopy == latestCopy && clipLabel == LABEL
}
