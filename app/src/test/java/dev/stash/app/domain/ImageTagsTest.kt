package dev.stash.app.domain

import dev.stash.app.util.sampleSizeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageTagsTest {
    @Test fun emptyOcrOnlyImageTag() = assertEquals(listOf("image"), Tagger.imageTags("  "))

    @Test fun errorScreenshotGetsErrorTag() {
        val tags = Tagger.imageTags("java.lang.NullPointerException\n\tat a.B.c(B.java:1)")
        assertTrue("image" in tags && "error" in tags)
    }

    @Test fun plainTextScreenshotIsJustImage() = assertEquals(listOf("image"), Tagger.imageTags("Buy milk tomorrow"))

    @Test fun tagsAreCapped() = assertTrue(Tagger.imageTags("#a1 #b2 #c3 #d4 #e5 #f6 #g7 #h8").size <= Tagger.MAX)

    @Test fun sampleSizes() {
        assertEquals(1, sampleSizeFor(1000, 500, 2048))
        assertEquals(2, sampleSizeFor(4000, 3000, 2048))
        assertEquals(4, sampleSizeFor(8000, 6000, 2048))
    }
}
