package dev.stash.app.domain

/** Cleans up tags typed by the user. Pure Kotlin so it can be unit-tested without Android. */
object TagEditor {
    const val MAX_TAGS = 12
    const val MAX_LENGTH = 30

    /** Reserved: only really encrypted items may carry it, otherwise a plain item would look locked. */
    private const val RESERVED = "secret"

    /**
     * Splits on spaces/commas, drops a leading '#', lowercases, keeps letters, digits, '_' and '-',
     * removes duplicates and the reserved tag, and caps the count and length.
     */
    fun normalize(input: String): List<String> =
        input.split(Regex("[\\s,]+"))
            .map { raw -> raw.trimStart('#').lowercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(MAX_LENGTH) }
            .filter { it.isNotEmpty() && it != RESERVED }
            .distinct()
            .take(MAX_TAGS)
}
