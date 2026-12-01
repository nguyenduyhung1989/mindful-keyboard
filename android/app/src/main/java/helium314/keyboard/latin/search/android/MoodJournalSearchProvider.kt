// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.MoodJournal
import helium314.keyboard.latin.mindful.MoodSource
import helium314.keyboard.latin.mindful.wordRes
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import java.text.DateFormat
import java.util.Date

class MoodJournalSearchProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.MOOD

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val events = MoodJournal.getInstance(context).events().asReversed()
        val candidates = events.mapIndexedNotNull { idx, event ->
            val moodRes = event.mood.wordRes() ?: return@mapIndexedNotNull null
            val moodLabel = context.getString(moodRes).replaceFirstChar { it.uppercase() }
            val whenText = dateFormat.format(Date(event.timeMillis))
            val intensityText = context.getString(R.string.quick_search_mood_intensity, event.intensity)
            val sourceText = context.getString(
                if (event.source == MoodSource.CHECK_IN) R.string.quick_search_mood_checkin
                else R.string.quick_search_mood_typing
            )
            val title = "$moodLabel • $whenText"
            val subtitle = "$intensityText • $sourceText"
            if (!parsed.matches(title, subtitle, extension = "")) return@mapIndexedNotNull null
            SearchResultItem(
                id = "mood:${event.timeMillis}:$idx",
                title = title,
                subtitle = subtitle,
                insertText = null,
                uriOrPath = null,
                source = SearchSource.MOOD,
                modifiedAtMillis = event.timeMillis,
            )
        }
        return SearchProviderResult(
            source = SearchSource.MOOD,
            items = SearchRanker.rank(candidates, parsed, limit),
        )
    }
}
