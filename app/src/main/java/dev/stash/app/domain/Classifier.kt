package dev.stash.app.domain

enum class ItemType { CODE, COMMAND, URL, ERROR, IDEA, TEXT, IMAGE }

data class Classification(val type: ItemType, val language: String? = null)

/** Rule-based classifier. Pure Kotlin (no Android deps) so it is trivially unit-testable. */
object Classifier {
    private val urlRx = Regex("""^(https?://|www\.)\S+$""", RegexOption.IGNORE_CASE)
    private val errorRx = Regex(
        """(Exception\b|Traceback \(most recent|\bFATAL\b|\bpanic:|Segmentation fault|^\s*at [\w.$<>]+\(.*:\d+\)|\berror(\[\w+\])?:|npm ERR!|\bE/\w+:)""",
        RegexOption.MULTILINE
    )
    private val cmdPrefixes = setOf(
        "git", "npm", "npx", "yarn", "pnpm", "adb", "docker", "kubectl", "sudo", "apt", "brew", "pip", "pip3",
        "cargo", "gradle", "./gradlew", "curl", "wget", "ssh", "scp", "cd", "ls", "grep", "chmod", "make",
    )
    private val ideaRx = Regex("""^(idea|hook|todo|thought|title|what if)\b[:\s]""", RegexOption.IGNORE_CASE)

    /** Language -> signature patterns; the language with most hits (min 2) wins. */
    private val langs: Map<String, List<Regex>> = mapOf(
        "kotlin" to listOf(Regex("""\bfun\s+\w+\s*\("""), Regex("""\b(val|var)\s+\w+\s*[:=]"""), Regex("""\bdata class\b"""), Regex("""\bsuspend\b""")),
        "java" to listOf(Regex("""\bpublic\s+(static\s+)?(class|void|\w+)\s+\w+"""), Regex("""System\.out\.print"""), Regex("""@Override""")),
        "python" to listOf(Regex("""^\s*def\s+\w+\(.*\):""", RegexOption.MULTILINE), Regex("""^\s*import\s+\w+""", RegexOption.MULTILINE), Regex("""^\s*from\s+\w+\s+import\b""", RegexOption.MULTILINE), Regex("""\bself\b"""), Regex("""print\(""")),
        "javascript" to listOf(Regex("""\b(const|let)\s+\w+\s*="""), Regex("""=>"""), Regex("""\bfunction\s*\w*\("""), Regex("""console\.log"""), Regex("""\brequire\(""")),
        "typescript" to listOf(Regex("""\binterface\s+\w+\s*\{"""), Regex(""":\s*(string|number|boolean)\b"""), Regex("""\btype\s+\w+\s*=""")),
        "rust" to listOf(Regex("""\bfn\s+\w+"""), Regex("""\blet\s+mut\b"""), Regex("""\bimpl\b"""), Regex("""println!\(""")),
        "go" to listOf(Regex("""\bfunc\s+\w*\("""), Regex("""^package\s+\w+""", RegexOption.MULTILINE), Regex(""":=""")),
        "sql" to listOf(Regex("""\bSELECT\b[\s\S]+\bFROM\b""", RegexOption.IGNORE_CASE), Regex("""\bINSERT INTO\b""", RegexOption.IGNORE_CASE), Regex("""\bCREATE TABLE\b""", RegexOption.IGNORE_CASE)),
        "html" to listOf(Regex("""</?(div|span|html|body|head|p|a|ul|li)\b[^>]*>""", RegexOption.IGNORE_CASE)),
        "bash" to listOf(Regex("""^#!/(usr/)?bin/(env )?(ba)?sh""", RegexOption.MULTILINE), Regex("""\bfi\b|\bdone\b|\besac\b"""), Regex("""\$\{?\w+\}?""")),
    )

    fun detectLanguage(text: String): String? =
        langs.map { (name, rxs) -> name to rxs.count { it.containsMatchIn(text) } }
            .filter { it.second >= 2 }
            .maxByOrNull { it.second }?.first

    fun classify(input: String): Classification {
        val text = input.trim()
        if (text.isEmpty()) return Classification(ItemType.TEXT)
        if (!text.contains('\n') && urlRx.matches(text)) return Classification(ItemType.URL)
        if (errorRx.containsMatchIn(text)) return Classification(ItemType.ERROR)
        if (looksLikeCommand(text)) return Classification(ItemType.COMMAND)
        val lang = detectLanguage(text)
        if (lang != null) return Classification(ItemType.CODE, lang)
        if (ideaRx.containsMatchIn(text) || (text.length < 140 && !text.contains('\n') && text.endsWith("?")))
            return Classification(ItemType.IDEA)
        if (looksLikeCodeStructure(text)) return Classification(ItemType.CODE, null)
        return Classification(ItemType.TEXT)
    }

    private fun looksLikeCommand(text: String): Boolean {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.size > 5) return false
        return lines.all { l ->
            val t = l.trim()
            t.startsWith("$ ") || t.removePrefix("> ").substringBefore(' ') in cmdPrefixes
        }
    }

    /** Fallback: several lines with braces/semicolons/indentation. */
    private fun looksLikeCodeStructure(text: String): Boolean {
        val lines = text.lines()
        if (lines.size < 3) return false
        val hits = lines.count { it.endsWith(";") || it.endsWith("{") || it.trim() == "}" || it.startsWith("    ") || it.startsWith("\t") }
        return hits * 2 >= lines.size
    }
}
