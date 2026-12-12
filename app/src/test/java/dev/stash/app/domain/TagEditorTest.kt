package dev.stash.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagEditorTest {
    @Test fun splitsLowercasesAndStripsHash() {
        assertEquals(listOf("git", "android", "fix-it"), TagEditor.normalize("  #Git, android\n#Fix-It  "))
    }
    @Test fun removesDuplicatesAndEmpty() {
        assertEquals(listOf("a1"), TagEditor.normalize("a1 A1 ### , ,"))
    }
    @Test fun reservedSecretTagIsDropped() {
        assertEquals(listOf("work"), TagEditor.normalize("secret #SECRET work"))
    }
    @Test fun dropsQuotesAndOperatorsThatBreakSearch() {
        assertEquals(listOf("drop", "table"), TagEditor.normalize("\"drop\" table*"))
    }
    @Test fun keepsNonLatinLetters() {
        assertEquals(listOf("مشروع"), TagEditor.normalize("#مشروع"))
    }
    @Test fun capsCountAndLength() {
        val many = (1..30).joinToString(" ") { "t$it" }
        assertEquals(TagEditor.MAX_TAGS, TagEditor.normalize(many).size)
        assertTrue(TagEditor.normalize("x".repeat(100)).single().length == TagEditor.MAX_LENGTH)
    }
    @Test fun emptyInputGivesNoTags() {
        assertTrue(TagEditor.normalize("   ").isEmpty())
    }
}
