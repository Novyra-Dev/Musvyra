package dev.stash.app.domain

import java.net.URI

/** Generates up to [MAX] lowercase, FTS-friendly tags (no spaces). */
object Tagger {
    const val MAX = 6
    private val hashtagRx = Regex("""(?<![\w&])#([A-Za-z][\w-]{1,30})""")
    private val wordRx = Regex("""[A-Za-z][A-Za-z0-9]+""")
    private val known = setOf(
        "docker", "kubernetes", "git", "android", "compose", "room", "hilt", "gradle", "react", "vue", "nodejs",
        "linux", "sql", "postgres", "sqlite", "api", "regex", "youtube", "seo", "thumbnail", "script", "bug",
    )

    fun tags(text: String, c: Classification): List<String> {
        val out = LinkedHashSet<String>()
        out += c.type.name.lowercase()
        c.language?.let { out += it }
        if (c.type == ItemType.URL) domainOf(text.trim())?.let { out += it }
        else SharedText.firstUrl(text)?.let { u -> domainOf(u)?.let { out += it } }
        hashtagRx.findAll(text).forEach { out += it.groupValues[1].lowercase() }
        val words = wordRx.findAll(text).map { it.value.lowercase() }.toSet()
        known.filter { it in words }.forEach { out += it }
        return out.take(MAX)
    }

    /** Tags for an image item from its OCR text: always "image", plus what the text looks like (e.g. "error"). */
    fun imageTags(ocrText: String): List<String> {
        val text = ocrText.trim()
        val out = LinkedHashSet<String>()
        out += "image"
        if (text.isEmpty()) return out.toList()
        val c = Classifier.classify(text)
        if (c.type != ItemType.TEXT) out += c.type.name.lowercase()
        out += tags(text, Classification(ItemType.IMAGE, c.language))
        return out.take(MAX)
    }

    fun domainOf(url: String): String? = runCatching {
        val u = if (url.startsWith("http", true)) url else "https://$url"
        URI(u).host?.removePrefix("www.")?.lowercase()
    }.getOrNull()
}
