package dev.stash.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightTest {
    private fun t(q: String) = SearchHighlight.terms(q)

    @Test fun termsAreTrimmedLowercasedAndQuotesDropped() {
        assertEquals(listOf("git", "comm"), t("  \"Git\"   COMM "))
    }

    @Test fun blankQueryHasNoTerms() {
        assertEquals(emptyList<String>(), t("   "))
    }

    @Test fun matchesWordStartsOnly() {
        assertEquals(listOf(4..9), SearchHighlight.matches("git commit", t("comm")))
        assertEquals(emptyList<IntRange>(), SearchHighlight.matches("unicommit", t("commit")))
    }

    @Test fun arabicWordsMatch() {
        assertEquals(listOf(0..4), SearchHighlight.matches("مرحبا بالعالم", t("مرح")))
    }

    @Test fun shortTextIsShownWhole() {
        val r = SearchHighlight.build("hello world", t("world"))
        assertEquals("hello world", r.text)
        assertEquals(listOf(6..10), r.marks)
    }

    @Test fun longTextWindowsAroundTheFirstMatch() {
        val text = "a".repeat(1000) + " needle " + "b".repeat(1000)
        val r = SearchHighlight.build(text, t("needle"), window = 100)
        assertTrue(r.text.startsWith("…"))
        assertTrue(r.text.endsWith("…"))
        assertEquals(1, r.marks.size)
        assertEquals("needle", r.text.substring(r.marks[0].first, r.marks[0].last + 1))
    }

    @Test fun longTextWithoutMatchStartsAtTheBeginning() {
        val r = SearchHighlight.build("x".repeat(1000), emptyList(), window = 100)
        assertFalse(r.text.startsWith("…"))
        assertTrue(r.text.endsWith("…"))
        assertTrue(r.marks.isEmpty())
    }
}
