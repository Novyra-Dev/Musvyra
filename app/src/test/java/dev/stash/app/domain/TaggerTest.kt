package dev.stash.app.domain

import dev.stash.app.data.ItemRepository
import org.junit.Assert.*
import org.junit.Test

class TaggerTest {
    @Test fun urlGetsDomain() {
        val t = "https://www.example.com/a"
        assertTrue("example.com" in Tagger.tags(t, Classifier.classify(t)))
    }
    @Test fun hashtagsAndLanguage() {
        val t = "fun main() { val x = 1 } #Android"
        val tags = Tagger.tags(t, Classifier.classify(t))
        assertTrue("android" in tags); assertTrue("kotlin" in tags)
    }
    @Test fun capped() {
        val t = "#a1 #b2 #c3 #d4 #e5 #f6 #g7 #h8"
        assertTrue(Tagger.tags(t, Classifier.classify(t)).size <= Tagger.MAX)
    }
    @Test fun ftsQuerySanitized() {
        assertEquals("\"git\"* \"comm\"*", ItemRepository.toFtsQuery("git  comm"))
        assertEquals("\"drop\"*", ItemRepository.toFtsQuery("\"drop"))
        assertNull(ItemRepository.toFtsQuery("  "))
    }
}
