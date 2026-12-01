// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.core

import java.util.Locale

data class QueryGroup(
    val includeTerms: List<String>,
    val exactPhrases: List<String>,
    val excludeTerms: List<String>,
    val rawIncludeTerms: List<String>,
) {
    val isEmpty: Boolean
        get() = includeTerms.isEmpty() && exactPhrases.isEmpty() && excludeTerms.isEmpty()
}

data class ParsedQuery(
    val rawQuery: String,
    val sourceFilter: SearchSource?,
    val extensions: Set<String>,
    val orGroups: List<QueryGroup>,
    val cleanQueryForRemote: String,
) {
    val isEmpty: Boolean
        get() = sourceFilter == null && extensions.isEmpty() && orGroups.all { it.isEmpty }

    val primaryRawText: String
        get() = orGroups.firstOrNull { it.rawIncludeTerms.isNotEmpty() || it.exactPhrases.isNotEmpty() }
            ?.let { g ->
                (g.rawIncludeTerms + g.exactPhrases).joinToString(" ").trim()
            }
            ?: ""

    val primaryNormalizedText: String
        get() = VietnameseNormalizer.normalize(primaryRawText)

    val primaryIncludeTerms: List<String>
        get() = orGroups.firstOrNull()?.includeTerms ?: emptyList()

    fun matches(title: String, subtitle: String = "", extension: String? = null): Boolean {
        if (extensions.isNotEmpty()) {
            val ext = (extension ?: extractExtensionFromTitle(title)).trimStart('.').lowercase(Locale.ROOT)
            if (ext.isEmpty() || ext !in extensions) return false
        }

        val activeGroups = orGroups.filterNot { it.isEmpty }
        if (activeGroups.isEmpty()) return true

        val normTitle = VietnameseNormalizer.normalize(title)
        val normSubtitle = VietnameseNormalizer.normalize(subtitle)
        val combined = if (normSubtitle.isEmpty()) normTitle else "$normTitle $normSubtitle"

        return activeGroups.any { group ->
            group.includeTerms.all { term -> combined.contains(term) } &&
                group.exactPhrases.all { phrase -> combined.contains(phrase) } &&
                group.excludeTerms.none { excl -> combined.contains(excl) }
        }
    }

    private fun extractExtensionFromTitle(title: String): String {
        val dot = title.lastIndexOf('.')
        if (dot <= 0 || dot == title.lastIndex) return ""
        val candidate = title.substring(dot + 1)
        return if (candidate.length <= 10 && candidate.none { it.isWhitespace() || it == '/' || it == '\\' }) {
            candidate
        } else {
            ""
        }
    }
}

object QueryParser {
    private val SOURCE_PREFIXES = mapOf(
        "n:" to SearchSource.NOTES,
        "m:" to SearchSource.MACROS,
        "cb:" to SearchSource.CLIPBOARD,
        "mood:" to SearchSource.MOOD,
        "f:" to SearchSource.FILES,
        "a:" to SearchSource.APPS,
        "app:" to SearchSource.APPS,
        "ct:" to SearchSource.CONTACTS,
        "pc:" to SearchSource.PC_EVERYTHING,
    )

    fun parse(rawQuery: String): ParsedQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return ParsedQuery(
                rawQuery = rawQuery,
                sourceFilter = null,
                extensions = emptySet(),
                orGroups = emptyList(),
                cleanQueryForRemote = "",
            )
        }

        val tokens = tokenizeRespectingQuotes(trimmed)
        var detectedSource: SearchSource? = null
        val extensions = LinkedHashSet<String>()
        val remoteTokens = ArrayList<String>()

        // Split tokens into OR-separated groups.
        val groupTokenLists = ArrayList<MutableList<String>>()
        var currentGroupTokens = ArrayList<String>()

        for (token in tokens) {
            if (token == "|") {
                if (currentGroupTokens.isNotEmpty()) {
                    groupTokenLists.add(currentGroupTokens)
                    currentGroupTokens = ArrayList()
                }
                remoteTokens.add("|")
                continue
            }

            val lower = token.lowercase(Locale.ROOT)
            val matchedPrefix = SOURCE_PREFIXES.entries.firstOrNull { (prefix, _) -> lower.startsWith(prefix) }
            if (matchedPrefix != null) {
                if (detectedSource == null) detectedSource = matchedPrefix.value
                val remainder = token.substring(matchedPrefix.key.length)
                if (remainder.isNotEmpty()) {
                    currentGroupTokens.add(remainder)
                    remoteTokens.add(remainder)
                }
                continue
            }

            if (lower.startsWith("ext:") && token.length > 4) {
                val rawExts = token.substring(4)
                rawExts.split(';', ',').forEach { part ->
                    val cleaned = part.trim().trimStart('.').lowercase(Locale.ROOT)
                    if (cleaned.isNotEmpty()) extensions.add(cleaned)
                }
                remoteTokens.add(token)
                continue
            }

            currentGroupTokens.add(token)
            remoteTokens.add(token)
        }

        if (currentGroupTokens.isNotEmpty()) {
            groupTokenLists.add(currentGroupTokens)
        }

        val orGroups = groupTokenLists.mapNotNull { groupTokens ->
            buildGroup(groupTokens)?.takeUnless { it.isEmpty }
        }

        return ParsedQuery(
            rawQuery = rawQuery,
            sourceFilter = detectedSource,
            extensions = extensions,
            orGroups = orGroups,
            cleanQueryForRemote = remoteTokens.joinToString(" ").trim(),
        )
    }

    private fun buildGroup(tokens: List<String>): QueryGroup? {
        val includeTerms = ArrayList<String>()
        val rawIncludeTerms = ArrayList<String>()
        val exactPhrases = ArrayList<String>()
        val excludeTerms = ArrayList<String>()

        for (token in tokens) {
            when {
                token.startsWith("!") -> {
                    val body = unquote(token.substring(1))
                    val norm = VietnameseNormalizer.normalize(body)
                    if (norm.isNotEmpty()) excludeTerms.add(norm)
                }
                token.startsWith("\"") && token.endsWith("\"") && token.length >= 2 -> {
                    val body = unquote(token)
                    val norm = VietnameseNormalizer.normalize(body)
                    if (norm.isNotEmpty()) exactPhrases.add(norm)
                }
                else -> {
                    val norm = VietnameseNormalizer.normalize(token)
                    if (norm.isNotEmpty()) {
                        includeTerms.add(norm)
                        rawIncludeTerms.add(token)
                    }
                }
            }
        }

        val group = QueryGroup(
            includeTerms = includeTerms,
            exactPhrases = exactPhrases,
            excludeTerms = excludeTerms,
            rawIncludeTerms = rawIncludeTerms,
        )
        return if (group.isEmpty) null else group
    }

    private fun unquote(text: String): String {
        return if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text.substring(1, text.length - 1)
        } else {
            text
        }
    }

    private fun tokenizeRespectingQuotes(input: String): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                ch == '|' && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        out.add(current.toString())
                        current.clear()
                    }
                    out.add("|")
                }
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        out.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }
}
