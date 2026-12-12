package dev.stash.app.domain

/** How the Home list is ordered. Pinned items always come first, whatever the order. [code] is passed to SQL. */
enum class SortOrder(val code: Int, val label: String) {
    NEWEST(0, "Newest"),
    OLDEST(1, "Oldest"),
    TITLE(2, "A–Z");

    fun next(): SortOrder = entries[(ordinal + 1) % entries.size]
}
