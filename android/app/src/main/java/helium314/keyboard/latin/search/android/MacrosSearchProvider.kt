// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.event.VietnameseMacros
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

class MacrosSearchProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.MACROS

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        val stored = context.prefs().getString(Settings.PREF_VIETNAMESE_MACROS, Defaults.PREF_VIETNAMESE_MACROS)
        val subtitle = context.getString(R.string.vietnamese_macro_title)
        val candidates = VietnameseMacros.decode(stored).mapNotNull { macro ->
            val title = "${macro.shortcut} → ${macro.phrase}"
            if (!parsed.matches(title, subtitle, extension = "")) return@mapNotNull null
            SearchResultItem(
                id = "macro:${macro.shortcut}",
                title = title,
                subtitle = subtitle,
                insertText = macro.phrase,
                uriOrPath = null,
                source = SearchSource.MACROS,
            )
        }
        return SearchProviderResult(
            source = SearchSource.MACROS,
            items = SearchRanker.rank(candidates, parsed, limit),
        )
    }
}
