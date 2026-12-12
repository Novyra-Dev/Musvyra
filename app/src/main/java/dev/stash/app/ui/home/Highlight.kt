package dev.stash.app.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/** Blue behind matched words, the same idea as a text selection. Fixed, so it reads on light and dark themes. */
internal val MatchBackground = Color(0x663B82F6)
private val MatchStyle = SpanStyle(background = MatchBackground, fontWeight = FontWeight.SemiBold)

internal fun withMarks(text: AnnotatedString, marks: List<IntRange>): AnnotatedString = buildAnnotatedString {
    append(text)
    for (r in marks) {
        val start = r.first.coerceAtLeast(0)
        val end = (r.last + 1).coerceAtMost(text.length)
        if (start < end) addStyle(MatchStyle, start, end)
    }
}

internal fun withMarks(text: String, marks: List<IntRange>): AnnotatedString =
    withMarks(AnnotatedString(text), marks)

/** Tags as "#tag " with matching tags marked, followed by [suffix] (the time). */
internal fun tagsWithMarks(tags: String, terms: List<String>, suffix: String): AnnotatedString = buildAnnotatedString {
    for (tag in tags.split(" ").filter { it.isNotEmpty() }) {
        val start = length
        append("#")
        append(tag)
        append(" ")
        if (terms.any { tag.lowercase().startsWith(it) }) addStyle(MatchStyle, start + 1, start + 1 + tag.length)
    }
    append(suffix)
}
