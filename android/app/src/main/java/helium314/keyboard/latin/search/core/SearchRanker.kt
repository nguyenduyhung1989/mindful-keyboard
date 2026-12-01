// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.core

import java.util.Locale

/**
 * Deterministic relevance ranker:
 * exact > prefix > word-start > substring > normalized match > subtitle match + pinned boost + recency boost.
 */
object SearchRanker {
    private const val SCORE_RAW_EXACT = 1000
    private const val SCORE_NORM_EXACT = 900
    private const val SCORE_RAW_PREFIX = 750
    private const val SCORE_NORM_PREFIX = 650
    private const val SCORE_RAW_WORD_START = 550
    private const val SCORE_NORM_WORD_START = 480
    private const val SCORE_RAW_SUBSTRING = 380
    private const val SCORE_NORM_MATCH = 260
    private const val SCORE_RAW_SUBTITLE = 150
    private const val SCORE_NORM_SUBTITLE = 110

    private const val BOOST_PINNED = 60
    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L
    private const val SEVEN_DAYS_MS = 7L * ONE_DAY_MS
    private const val THIRTY_DAYS_MS = 30L * ONE_DAY_MS

    fun score(
        item: SearchResultItem,
        parsed: ParsedQuery,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val rawQuery = parsed.primaryRawText.lowercase(Locale.ROOT).trim()
        val normQuery = parsed.primaryNormalizedText

        val matchScore = if (normQuery.isEmpty()) {
            0
        } else {
            val rawTitle = item.title.lowercase(Locale.ROOT).trim()
            val normTitle = VietnameseNormalizer.normalize(item.title)
            val rawSubtitle = item.subtitle.lowercase(Locale.ROOT).trim()
            val normSubtitle = VietnameseNormalizer.normalize(item.subtitle)
            val rawTitleTokens = tokenizeRawLower(rawTitle)
            val normTitleTokens = VietnameseNormalizer.tokenize(item.title)
            val terms = parsed.primaryIncludeTerms

            when {
                rawQuery.isNotEmpty() && rawTitle == rawQuery -> SCORE_RAW_EXACT
                normTitle == normQuery -> SCORE_NORM_EXACT
                rawQuery.isNotEmpty() && rawTitle.startsWith(rawQuery) -> SCORE_RAW_PREFIX
                normTitle.startsWith(normQuery) -> SCORE_NORM_PREFIX
                rawQuery.isNotEmpty() && rawTitleTokens.any { it.startsWith(rawQuery) } -> SCORE_RAW_WORD_START
                normTitleTokens.any { it.startsWith(normQuery) } -> SCORE_NORM_WORD_START
                rawQuery.isNotEmpty() && rawTitle.contains(rawQuery) -> SCORE_RAW_SUBSTRING
                normTitle.contains(normQuery) -> SCORE_NORM_MATCH
                terms.isNotEmpty() && terms.all { normTitle.contains(it) } -> SCORE_NORM_MATCH
                rawQuery.isNotEmpty() && rawSubtitle.contains(rawQuery) -> SCORE_RAW_SUBTITLE
                normSubtitle.contains(normQuery) -> SCORE_NORM_SUBTITLE
                terms.isNotEmpty() && terms.all { "$normTitle $normSubtitle".contains(it) } -> SCORE_NORM_SUBTITLE
                else -> 0
            }
        }

        val pinnedBoost = if (item.isPinned) BOOST_PINNED else 0
        val recencyBoost = computeRecencyBoost(item.modifiedAtMillis, nowMillis)
        return matchScore + pinnedBoost + recencyBoost
    }

    fun rank(
        items: List<SearchResultItem>,
        parsed: ParsedQuery,
        limit: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<SearchResultItem> {
        if (limit <= 0 || items.isEmpty()) return emptyList()
        return items
            .map { it.copy(score = score(it, parsed, nowMillis)) }
            .sortedWith(
                compareByDescending<SearchResultItem> { it.score }
                    .thenByDescending { it.isPinned }
                    .thenByDescending { it.modifiedAtMillis }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .take(limit)
    }

    private fun computeRecencyBoost(modifiedAtMillis: Long, nowMillis: Long): Int {
        if (modifiedAtMillis <= 0L || nowMillis <= 0L) return 0
        val age = (nowMillis - modifiedAtMillis).coerceAtLeast(0L)
        return when {
            age <= ONE_HOUR_MS -> 40
            age <= ONE_DAY_MS -> 30
            age <= SEVEN_DAYS_MS -> 20
            age <= THIRTY_DAYS_MS -> 10
            else -> 2
        }
    }

    private fun tokenizeRawLower(rawLower: String): List<String> {
        if (rawLower.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in rawLower) {
            if (ch.isLetterOrDigit()) {
                cur.append(ch)
            } else if (cur.isNotEmpty()) {
                out.add(cur.toString())
                cur.clear()
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }
}
