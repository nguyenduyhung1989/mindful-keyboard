// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.QueryParser
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class MindfulSearchResponse(
    val parsed: ParsedQuery,
    val effectiveSource: SearchSource,
    val items: List<SearchResultItem>,
    val providerResults: List<SearchProviderResult>,
)

class MindfulSearchEngine(private val context: Context) {
    private val everythingProvider = EverythingHttpBridgeProvider(context)
    private val providers: List<SearchProvider> = listOf(
        MediaStoreFileProvider(context),
        InstalledAppsProvider(context),
        ContactsSearchProvider(context),
        NotesSearchProvider(context),
        MacrosSearchProvider(context),
        ClipboardSearchProvider(context),
        MoodJournalSearchProvider(context),
        everythingProvider,
    )

    suspend fun search(
        rawQuery: String,
        selectedSource: SearchSource = SearchSource.ALL,
        limitPerProvider: Int = 30,
        totalLimit: Int = 80,
    ): MindfulSearchResponse = coroutineScope {
        val parsed = QueryParser.parse(rawQuery)
        val effectiveSource = parsed.sourceFilter ?: selectedSource

        val activeProviders = providers.filter { provider ->
            when {
                effectiveSource != SearchSource.ALL -> provider.source == effectiveSource
                provider.source == SearchSource.PC_EVERYTHING -> {
                    // Only query PC Everything during ALL search when enabled AND user typed something
                    EverythingBridgeConfig.load(context).enabled &&
                        (parsed.cleanQueryForRemote.isNotBlank() || parsed.extensions.isNotEmpty())
                }
                else -> true
            }
        }

        val providerResults = activeProviders.map { provider ->
            async(Dispatchers.IO) {
                runCatching { provider.search(parsed, limitPerProvider) }
                    .getOrElse { err ->
                        SearchProviderResult(
                            source = provider.source,
                            items = emptyList(),
                            statusMessage = err.message,
                            isError = true,
                        )
                    }
            }
        }.awaitAll()

        val merged = SearchRanker.rank(
            items = providerResults.flatMap { it.items },
            parsed = parsed,
            limit = totalLimit,
        )

        MindfulSearchResponse(
            parsed = parsed,
            effectiveSource = effectiveSource,
            items = merged,
            providerResults = providerResults,
        )
    }

    suspend fun reindexLocalFiles() = withContext(Dispatchers.IO) {
        LocalFileIndexer.ensureIndexed(context, forceRefresh = true)
    }

    suspend fun testEverythingConnection(config: EverythingBridgeConfig): Pair<Boolean, String> =
        everythingProvider.testConnection(config)
}
