// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.latin.R
import helium314.keyboard.latin.notes.NotesStore
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import java.text.DateFormat
import java.util.Date

class NotesSearchProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.NOTES

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val sourceLabel = context.getString(R.string.notes)
        val candidates = NotesStore.load(context).mapNotNull { note ->
            val subtitle = "$sourceLabel • ${dateFormat.format(Date(note.createdAt))}"
            if (!parsed.matches(note.text, subtitle, extension = "")) return@mapNotNull null
            SearchResultItem(
                id = "note:${note.id}",
                title = note.text.trim(),
                subtitle = subtitle,
                insertText = note.text,
                uriOrPath = null,
                source = SearchSource.NOTES,
                modifiedAtMillis = note.createdAt,
            )
        }
        return SearchProviderResult(
            source = SearchSource.NOTES,
            items = SearchRanker.rank(candidates, parsed, limit),
        )
    }
}
