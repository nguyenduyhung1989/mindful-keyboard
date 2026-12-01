// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.core

import java.text.Normalizer
import java.util.Locale

/**
 * Pure JVM/Kotlin Vietnamese text folding for diacritic-insensitive search and ranking.
 * Portable to iOS (Swift `String.folding(options: [.diacriticInsensitive, .caseInsensitive])` + `đ -> d`).
 */
object VietnameseNormalizer {
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when (ch) {
                'đ', 'Đ' -> sb.append('d')
                else -> {
                    val type = Character.getType(ch)
                    if (type != Character.NON_SPACING_MARK.toInt()
                        && type != Character.COMBINING_SPACING_MARK.toInt()
                        && type != Character.ENCLOSING_MARK.toInt()
                    ) {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
            .lowercase(Locale.ROOT)
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    fun tokenize(input: String): List<String> {
        val norm = normalize(input)
        if (norm.isEmpty()) return emptyList()
        val tokens = ArrayList<String>()
        val current = StringBuilder()
        for (ch in norm) {
            if (ch.isLetterOrDigit()) {
                current.append(ch)
            } else if (current.isNotEmpty()) {
                tokens.add(current.toString())
                current.clear()
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }
}
