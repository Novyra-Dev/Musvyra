package dev.stash.app.domain

import dev.stash.app.data.db.ItemEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Renders a board as a Markdown document. Pure function, no Android dependencies. */
object MarkdownExporter {
    private val fenced = setOf(ItemType.CODE.name, ItemType.COMMAND.name, ItemType.ERROR.name)

    fun export(boardName: String, items: List<ItemEntity>, now: Long = System.currentTimeMillis()): String = buildString {
        appendLine("# $boardName")
        appendLine()
        appendLine("_Exported from Stash · ${items.size} item${if (items.size == 1) "" else "s"} · ${format(now)}_")
        appendLine()
        items.forEachIndexed { i, item ->
            appendLine("## ${i + 1}. ${label(item)}")
            appendLine()
            appendLine(body(item))
            appendLine()
            if (item.note.isNotBlank()) { appendLine("**Note:** ${item.note.trim()}"); appendLine() }
            if (item.tags.isNotBlank()) {
                appendLine("Tags: " + item.tags.split(" ").filter { it.isNotEmpty() }.joinToString(" ") { "`$it`" })
                appendLine()
            }
            appendLine("Saved: ${format(item.createdAt)}")
            appendLine()
            appendLine("---")
            appendLine()
        }
    }

    private fun label(item: ItemEntity): String = when (item.type) {
        ItemType.CODE.name -> "Code" + (item.language?.let { " ($it)" } ?: "")
        ItemType.COMMAND.name -> "Command"
        ItemType.URL.name -> "URL"
        ItemType.ERROR.name -> "Error"
        ItemType.IDEA.name -> "Idea"
        ItemType.IMAGE.name -> "Image"
        else -> "Text"
    }

    private fun body(item: ItemEntity): String = when {
        item.type == ItemType.URL.name -> "<${item.content.trim()}>"
        item.type == ItemType.IMAGE.name ->
            if (item.content.isBlank()) "_Image (no text recognized)_"
            else "_Image · recognized text:_\n\n" + item.content.trim().lines().joinToString("\n") { "> $it" }
        item.type in fenced -> {
            // The fence must be longer than any backtick run inside the content.
            val longest = Regex("`+").findAll(item.content).maxOfOrNull { it.value.length } ?: 0
            val fence = "`".repeat(maxOf(3, longest + 1))
            "$fence${item.language.orEmpty()}\n${item.content.trimEnd()}\n$fence"
        }
        else -> item.content.trim().lines().joinToString("\n") { "> $it" }
    }

    private fun format(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(ms)) + " UTC"
}
