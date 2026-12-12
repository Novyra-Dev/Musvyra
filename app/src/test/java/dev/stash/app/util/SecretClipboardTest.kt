package dev.stash.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretClipboardTest {
    @Test fun newestCopyClearsWhenClipboardStillHoldsOurClip() {
        assertTrue(SecretClipboard.shouldClear(myCopy = 2, latestCopy = 2, clipLabel = SecretClipboard.LABEL))
    }

    @Test fun olderCopyNeverClearsASecondSecret() {
        assertFalse(SecretClipboard.shouldClear(myCopy = 1, latestCopy = 2, clipLabel = SecretClipboard.LABEL))
    }

    @Test fun userCopyingSomethingElseIsNotCleared() {
        assertFalse(SecretClipboard.shouldClear(myCopy = 2, latestCopy = 2, clipLabel = "Notes"))
    }

    @Test fun emptyLabelIsNotCleared() {
        assertFalse(SecretClipboard.shouldClear(myCopy = 1, latestCopy = 1, clipLabel = null))
    }
}
