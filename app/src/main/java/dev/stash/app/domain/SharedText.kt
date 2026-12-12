package dev.stash.app.domain

/** Pure helpers for turning what a share intent carries into one item. Kept free of Android so it is unit tested. */
object SharedText {
    private val urlRx = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /**
     * Merges the pieces an app may send: [body] (EXTRA_TEXT), [subject] (EXTRA_SUBJECT / EXTRA_TITLE) and
     * [clip] (text from ClipData). The subject is added in front only when the body doesn't already contain it,
     * so apps that send "title + link" lose nothing and apps that repeat the title don't duplicate it.
     */
    fun combine(body: String?, subject: String?, clip: String?): String? {
        val b = body?.trim()?.takeIf { it.isNotEmpty() }
        val s = subject?.trim()?.takeIf { it.isNotEmpty() }
        val c = clip?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            b == null -> listOfNotNull(s, c).distinct().joinToString("\n\n").ifEmpty { null }
            s != null && !b.contains(s) -> "$s\n\n$b"
            else -> b
        }
    }

    /** First http(s) link in [text], without trailing punctuation. */
    fun firstUrl(text: String): String? =
        urlRx.find(text)?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';', ':')

    /** Short label that ties a shared image back to its post: the link if there is one, else the first line. */
    fun reference(text: String): String =
        firstUrl(text) ?: text.trim().lineSequence().firstOrNull().orEmpty().take(80)
}
