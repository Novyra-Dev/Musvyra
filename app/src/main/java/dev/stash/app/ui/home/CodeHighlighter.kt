package dev.stash.app.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

data class CodePalette(val keyword: Color, val string: Color, val number: Color, val comment: Color)

/**
 * Tiny dependency-free syntax highlighter (comments, strings, numbers, keywords).
 * Good enough for card previews; avoids an extra library and keeps the APK small.
 */
object CodeHighlighter {
    val DefaultPalette = CodePalette(
        keyword = Color(0xFF39FF88), string = Color(0xFFA5D6A7),
        number = Color(0xFF80CBC4), comment = Color(0xFF6B7F70),
    )
    private const val MAX = 2000

    private val keywords = listOf(
        "fun", "val", "var", "class", "object", "interface", "data", "suspend", "return", "if", "else", "when", "for", "while",
        "import", "package", "def", "self", "lambda", "from", "in", "is", "as", "try", "catch", "except", "finally", "throw",
        "const", "let", "function", "async", "await", "new", "public", "private", "static", "void", "int", "string", "true",
        "false", "null", "None", "fn", "mut", "impl", "struct", "func", "go", "type", "select", "from", "where", "insert",
        "into", "create", "table", "update", "delete", "join", "order", "by", "group", "limit", "fi", "then", "do", "done",
    ).distinct().joinToString("|")

    private fun build(comment: String, ignoreCase: Boolean): Regex {
        val str = "\"(?:\\\\.|[^\"\\\\\\n])*\"" + "|" + "'(?:\\\\.|[^'\\\\\\n])*'"
        val pattern = "($comment)|($str)|(\\b\\d+(?:\\.\\d+)?\\b)|(\\b(?:$keywords)\\b)"
        return if (ignoreCase) Regex(pattern, RegexOption.IGNORE_CASE) else Regex(pattern)
    }

    private val slash = build("/\\*[\\s\\S]*?\\*/|//[^\\n]*", false)
    private val hash = build("#[^\\n]*", false)
    private val sql = build("/\\*[\\s\\S]*?\\*/|--[^\\n]*", true)

    fun highlight(code: String, language: String?, p: CodePalette = DefaultPalette): AnnotatedString {
        val text = code.take(MAX)
        val rx = when (language) { "python", "bash" -> hash; "sql" -> sql; else -> slash }
        return buildAnnotatedString {
            var last = 0
            for (m in rx.findAll(text)) {
                append(text.substring(last, m.range.first))
                val color = when {
                    m.groups[1] != null -> p.comment
                    m.groups[2] != null -> p.string
                    m.groups[3] != null -> p.number
                    else -> p.keyword
                }
                withStyle(SpanStyle(color = color)) { append(m.value) }
                last = m.range.last + 1
            }
            append(text.substring(last))
        }
    }
}
