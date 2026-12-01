// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.latin.R
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import java.text.DateFormat
import java.util.Date

class ClipboardSearchProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.CLIPBOARD

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        val dao = ClipboardDao.getInstance(context) ?: return SearchProviderResult(SearchSource.CLIPBOARD, emptyList())
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val clipLabel = context.getString(R.string.panel_tab_clipboard)
        val pinnedLabel = context.getString(R.string.quick_search_clipboard_pinned)

        val entries = synchronized(dao) { dao.getAll().toList() }
        val candidates = entries.mapNotNull { entry ->
            val text = entry.text?.takeIf { it.isNotBlank() }
            val filename = entry.filename?.takeIf { it.isNotBlank() }
            val title = text ?: filename ?: return@mapNotNull null
            val subtitle = buildString {
                append(clipLabel)
                if (entry.isPinned) {
                    append(" • ")
                    append(pinnedLabel)
                }
                append(" • ")
                append(dateFormat.format(Date(entry.timeStamp)))
            }
            val ext = if (text == null && filename != null) filename.substringAfterLast('.', "") else ""
            if (!parsed.matches(title, subtitle, extension = ext)) return@mapNotNull null
            val uri = if (filename != null) runCatching { entry.getContentUri(context)?.toString() }.getOrNull() else null
            SearchResultItem(
                id = "cb:${entry.id}",
                title = title,
                subtitle = subtitle,
                insertText = text,
                uriOrPath = uri,
                source = SearchSource.CLIPBOARD,
                modifiedAtMillis = entry.timeStamp,
                isPinned = entry.isPinned,
            )
        }
        return SearchProviderResult(
            source = SearchSource.CLIPBOARD,
            items = SearchRanker.rank(candidates, parsed, limit),
        )
    }
}
