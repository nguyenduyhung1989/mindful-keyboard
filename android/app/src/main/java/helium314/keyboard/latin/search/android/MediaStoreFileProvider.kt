// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource

class MediaStoreFileProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.FILES

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult {
        if (StorageAccess.hasFullStorageAccess(context)) {
            LocalFileIndexer.ensureIndexed(context)
            val indexedResults = LocalFileIndexer.search(parsed, limit)
            val count = LocalFileIndexer.indexedCount()
            val statusMessage = when {
                indexedResults.isEmpty() && count == 0 ->
                    context.getString(R.string.quick_search_files_empty_hint)
                indexedResults.isEmpty() ->
                    context.getString(R.string.quick_search_files_indexed_empty, count)
                parsed.isEmpty ->
                    context.getString(R.string.quick_search_files_indexed_status, count)
                else -> null
            }
            return SearchProviderResult(
                source = SearchSource.FILES,
                items = indexedResults,
                statusMessage = statusMessage,
                isError = false,
            )
        }

        // Fallback when full storage permission is not granted yet: query MediaStore safely
        val collected = ArrayList<SearchResultItem>()
        val seenIds = HashSet<String>()
        var hitSecurityException = false

        val collections = buildList {
            add(MediaStore.Files.getContentUri("external"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }

        val scanLimit = maxOf(limit * 4, 150)
        for (collectionUri in collections) {
            if (collected.size >= scanLimit) break
            try {
                queryCollection(collectionUri, parsed, scanLimit - collected.size, collected, seenIds)
            } catch (_: SecurityException) {
                hitSecurityException = true
            } catch (_: Exception) {
                // Keep searching fallback collections without crashing
            }
        }

        val ranked = SearchRanker.rank(collected, parsed, limit)
        val statusMessage = if (hitSecurityException || ranked.isEmpty()) {
            context.getString(R.string.quick_search_files_permission_hint)
        } else {
            null
        }
        return SearchProviderResult(
            source = SearchSource.FILES,
            items = ranked,
            statusMessage = statusMessage,
            isError = false,
        )
    }

    private fun queryCollection(
        collectionUri: Uri,
        parsed: ParsedQuery,
        maxRows: Int,
        out: MutableList<SearchResultItem>,
        seenIds: MutableSet<String>,
    ) {
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION")
            MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            pathColumn,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

        // Narrow at SQL level when a simple raw ASCII token or ext filter exists so PDFs aren't hidden past row 400
        val firstExt = parsed.extensions.firstOrNull()
        val firstRaw = parsed.orGroups.firstOrNull()?.rawIncludeTerms?.firstOrNull()
        val (selection, selectionArgs) = when {
            firstExt != null -> "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" to arrayOf("%.$firstExt")
            !firstRaw.isNullOrBlank() && firstRaw.all { it.code < 128 } ->
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" to arrayOf("%$firstRaw%")
            else -> null to null
        }

        context.contentResolver.query(collectionUri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val pathIdx = cursor.getColumnIndex(pathColumn)
            val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)

            var scanned = 0
            while (cursor.moveToNext() && out.size < maxRows && scanned < MAX_CURSOR_SCAN) {
                scanned++
                val id = cursor.getLong(idIdx)
                val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
                if (!seenIds.add(contentUri)) continue

                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val rawPath = if (pathIdx >= 0) cursor.getString(pathIdx).orEmpty() else ""
                val sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else -1L
                val dateSec = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L

                val item = mapMediaStoreRow(
                    id = id,
                    contentUri = contentUri,
                    displayName = displayName,
                    relativeOrDataPath = rawPath,
                    sizeBytes = sizeBytes,
                    dateModifiedSeconds = dateSec,
                ) ?: continue

                val ext = item.title.substringAfterLast('.', "").lowercase()
                if (parsed.matches(item.title, item.subtitle, extension = ext)) {
                    out.add(item)
                }
            }
        }
    }

    companion object {
        private const val MAX_CURSOR_SCAN = 800

        internal fun mapMediaStoreRow(
            id: Long,
            contentUri: String,
            displayName: String,
            relativeOrDataPath: String,
            sizeBytes: Long,
            dateModifiedSeconds: Long,
        ): SearchResultItem? {
            val cleanName = displayName.trim().ifEmpty {
                relativeOrDataPath.substringAfterLast('/').trim()
            }
            if (cleanName.isEmpty()) return null
            val subtitle = relativeOrDataPath.trim().ifEmpty { contentUri }
            return SearchResultItem(
                id = "file:$id:$contentUri",
                title = cleanName,
                subtitle = subtitle,
                insertText = cleanName,
                uriOrPath = contentUri,
                source = SearchSource.FILES,
                sizeBytes = sizeBytes,
                modifiedAtMillis = if (dateModifiedSeconds > 0L) dateModifiedSeconds * 1000L else 0L,
            )
        }
    }
}
