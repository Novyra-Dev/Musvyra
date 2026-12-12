package dev.stash.app.domain

import dev.stash.app.data.db.ItemEntity
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownExporterTest {
    private fun item(type: String, content: String, lang: String? = null, note: String = "", tags: String = "") =
        ItemEntity(id = 1, type = type, content = content, language = lang, note = note, tags = tags, createdAt = 0)

    @Test fun headerAndCount() {
        val md = MarkdownExporter.export("Proj", listOf(item("TEXT", "hello")), now = 0)
        assertTrue(md.startsWith("# Proj"))
        assertTrue(md.contains("1 item ·"))
        assertTrue(md.contains("> hello"))
    }

    @Test fun fenceIsLongerThanContentBackticks() {
        val md = MarkdownExporter.export("P", listOf(item("CODE", "val x = \"```\"", "kotlin")), now = 0)
        assertTrue(md.contains("````kotlin"))
    }

    @Test fun urlNoteAndTags() {
        val md = MarkdownExporter.export("P", listOf(item("URL", "https://a.dev", note = "read later", tags = "url a.dev")), now = 0)
        assertTrue(md.contains("<https://a.dev>"))
        assertTrue(md.contains("**Note:** read later"))
        assertTrue(md.contains("Tags: `url` `a.dev`"))
    }
}
