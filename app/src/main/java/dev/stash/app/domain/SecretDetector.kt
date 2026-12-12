package dev.stash.app.domain

/**
 * Heuristic check for credentials (private keys, API tokens, "password = ..."). Items that match are
 * stored encrypted from the very first write, so plaintext never reaches the search index.
 * Biased towards few false positives: ordinary code that merely mentions "password" is not flagged.
 */
object SecretDetector {
    private val patterns = listOf(
        Regex("""-----BEGIN [A-Z ]*PRIVATE KEY( BLOCK)?-----"""),
        Regex("""\b(AKIA|ASIA)[0-9A-Z]{16}\b"""),
        Regex("""\bgh[pousr]_[A-Za-z0-9]{36,}\b"""),
        Regex("""\bgithub_pat_[A-Za-z0-9_]{20,}"""),
        Regex("""\bxox[baprs]-[A-Za-z0-9-]{10,}"""),
        Regex("""\bsk-[A-Za-z0-9_-]{20,}"""),
        Regex("""\bAIza[0-9A-Za-z_-]{35}\b"""),
        Regex("""\b[sr]k_(live|test)_[0-9A-Za-z]{16,}"""),
        Regex("""\beyJ[A-Za-z0-9_-]{8,}\.eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}"""),
        // key = value, where the value has a digit/symbol and is not a call or identifier-like expression
        Regex(
            """(?i)\b(password|passwd|pwd|secret|api[_-]?key|access[_-]?token|auth[_-]?token|client[_-]?secret|private[_-]?key)\b\s*[:=]\s*["']?(?=[^\s"']*[0-9!@#$%^&*+=])[^\s"'()]{6,}"""
        ),
    )

    fun looksSensitive(text: String): Boolean = patterns.any { it.containsMatchIn(text) }
}
