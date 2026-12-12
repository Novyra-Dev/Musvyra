package dev.stash.app.domain

/**
 * Which parts of an item's text match a search, and what slice of a long text to show.
 * Matching mirrors the FTS prefix search: a term matches the start of a word, ignoring case.
 */
object SearchHighlight {
    const val WINDOW = 400
    private val WORD = Regex("[\\p{L}\\p{N}]+")

    data class Result(val text: String, val marks: List<IntRange>)

    /** Lowercase search words; quotes are dropped the same way the search query drops them. */
    fun terms(query: String): List<String> =
        query.split(Regex("\\s+")).map { it.replace("\"", "").lowercase() }.filter { it.isNotEmpty() }

    /** Ranges of whole words in [text] that start with one of [terms]. Indices refer to [text]. */
    fun matches(text: String, terms: List<String>): List<IntRange> {
        if (terms.isEmpty()) return emptyList()
        return WORD.findAll(text)
            .filter { m -> val w = m.value.lowercase(); terms.any { w.startsWith(it) } }
            .map { it.range }
            .toList()
    }

    /**
     * What to show of [text]: all of it when short, otherwise a [window]-char slice that starts a little
     * before the first match. Ellipses mark cut ends, and [Result.marks] index into [Result.text].
     */
    fun build(text: String, terms: List<String>, window: Int = WINDOW): Result {
        val all = matches(text, terms)
        if (text.length <= window) return Result(text, all)
        val first = all.firstOrNull()?.first ?: 0
        val start = (first - window / 4).coerceIn(0, text.length - window)
        val end = start + window
        val lead = if (start > 0) "…" else ""
        val tail = if (end < text.length) "…" else ""
        val shift = lead.length - start
        val marks = all
            .filter { it.first >= start && it.first < end }
            .map { (it.first + shift)..(minOf(it.last, end - 1) + shift) }
        return Result(lead + text.substring(start, end) + tail, marks)
    }
}
