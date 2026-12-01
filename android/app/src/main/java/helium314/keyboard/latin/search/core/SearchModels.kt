// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.core

enum class SearchSource {
    ALL,
    FILES,
    APPS,
    CONTACTS,
    NOTES,
    MACROS,
    CLIPBOARD,
    MOOD,
    PC_EVERYTHING,
}

data class SearchResultItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val insertText: String?,
    val uriOrPath: String?,
    val source: SearchSource,
    val sizeBytes: Long = -1L,
    val modifiedAtMillis: Long = 0L,
    val isPinned: Boolean = false,
    val isFolder: Boolean = false,
    val score: Int = 0,
)

data class SearchProviderResult(
    val source: SearchSource,
    val items: List<SearchResultItem>,
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

interface SearchProvider {
    val source: SearchSource
    suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult
}
