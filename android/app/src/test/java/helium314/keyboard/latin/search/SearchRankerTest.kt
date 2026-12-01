// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search

import helium314.keyboard.latin.search.core.QueryParser
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchRankerTest {
    private val now = 1_700_000_000_000L

    private fun item(
        id: String,
        title: String,
        subtitle: String = "",
        pinned: Boolean = false,
        modifiedAt: Long = 0L,
    ) = SearchResultItem(
        id = id,
        title = title,
        subtitle = subtitle,
        insertText = title,
        uriOrPath = null,
        source = SearchSource.NOTES,
        modifiedAtMillis = modifiedAt,
        isPinned = pinned,
    )

    @Test fun ordersExactPrefixWordStartSubstringNormalizedSubtitle() {
        val parsed = QueryParser.parse("hợp")
        val items = listOf(
            item("sub", "Khác", subtitle = "Nội dung hợp lệ"),
            item("norm", "tong hop bao cao"),
            item("substr", "Tổng hợp báo cáo"),
            item("word", "Bản hợp đồng"),
            item("prefix", "Hợp đồng mới"),
            item("exact", "hợp"),
        )

        val ranked = SearchRanker.rank(items, parsed, limit = 10, nowMillis = now)
        assertEquals(
            listOf("exact", "prefix", "word", "substr", "norm", "sub"),
            ranked.map { it.id },
        )
    }

    @Test fun appliesPinnedAndRecencyBoostsForTieBreaking() {
        val parsed = QueryParser.parse("bao cao")
        val oldUnpinned = item("old", "Báo cáo tuần", pinned = false, modifiedAt = now - 60L * 86_400_000L)
        val recentUnpinned = item("recent", "Báo cáo tuần", pinned = false, modifiedAt = now - 60_000L)
        val pinnedOld = item("pinned", "Báo cáo tuần", pinned = true, modifiedAt = now - 60L * 86_400_000L)

        val ranked = SearchRanker.rank(listOf(oldUnpinned, recentUnpinned, pinnedOld), parsed, limit = 10, nowMillis = now)
        assertEquals(listOf("pinned", "recent", "old"), ranked.map { it.id })
        assertTrue(ranked[0].score > ranked[1].score)
        assertTrue(ranked[1].score > ranked[2].score)
    }
}
