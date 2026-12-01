// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder

data class EverythingResponse(
    val totalResults: Int,
    val items: List<SearchResultItem>,
)

/**
 * Pure Kotlin protocol adapter for Voidtools Everything HTTP Server JSON API.
 */
object EverythingHttpProtocol {
    // 100-nanosecond intervals between 1601-01-01 and 1970-01-01
    private const val FILETIME_EPOCH_DIFF_100NS = 116_444_736_000_000_000L
    private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun normalizeBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            null
        }
    }

    fun buildSearchUrl(baseUrl: String, search: String, limit: Int): String {
        val normalizedBase = normalizeBaseUrl(baseUrl)
            ?: throw IllegalArgumentException("Base URL must start with http:// or https://")
        val count = limit.coerceIn(1, 200)
        val encoded = URLEncoder.encode(search, "UTF-8").replace("+", "%20")
        return "$normalizedBase/?search=$encoded&json=1&path_column=1&size_column=1&date_modified_column=1&count=$count"
    }

    fun basicAuthHeader(username: String, password: String): String? {
        if (username.isEmpty() && password.isEmpty()) return null
        val bytes = "$username:$password".encodeToByteArray()
        return "Basic ${encodeBase64(bytes)}"
    }

    fun fileTimeToEpochMillis(fileTime: Long): Long {
        if (fileTime <= FILETIME_EPOCH_DIFF_100NS) return 0L
        return (fileTime - FILETIME_EPOCH_DIFF_100NS) / 10_000L
    }

    fun parseResponse(jsonBody: String): EverythingResponse {
        if (jsonBody.isBlank()) return EverythingResponse(0, emptyList())
        val root = json.parseToJsonElement(jsonBody).jsonObject
        val totalResults = (root["totalResults"] as? JsonPrimitive)?.intOrNull ?: 0
        val resultsArray = root["results"] as? JsonArray ?: return EverythingResponse(totalResults, emptyList())

        val items = resultsArray.mapIndexedNotNull { idx, elem ->
            val obj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val name = obj.stringValue("name")?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
            val path = obj.stringValue("path").orEmpty()
            val type = obj.stringValue("type").orEmpty()
            val isFolder = type.equals("folder", ignoreCase = true)
            val sizeBytes = if (isFolder) -1L else (obj.longValue("size") ?: -1L)
            val rawModified = obj.longValue("date_modified") ?: 0L
            val modifiedMillis = fileTimeToEpochMillis(rawModified)
            val fullPath = joinPath(path, name)
            val subtitle = buildString {
                append(if (path.isNotBlank()) path else fullPath)
                if (!isFolder && sizeBytes >= 0L) {
                    append(" • ")
                    append(formatBytes(sizeBytes))
                }
            }
            SearchResultItem(
                id = "pc:$fullPath#$idx",
                title = name,
                subtitle = subtitle,
                insertText = null,
                uriOrPath = fullPath,
                source = SearchSource.PC_EVERYTHING,
                sizeBytes = sizeBytes,
                modifiedAtMillis = modifiedMillis,
                isPinned = false,
                isFolder = isFolder,
            )
        }
        return EverythingResponse(totalResults = totalResults, items = items)
    }

    private fun joinPath(parent: String, name: String): String {
        if (parent.isBlank()) return name
        return if (parent.endsWith('\\') || parent.endsWith('/')) {
            "$parent$name"
        } else if (parent.contains('\\')) {
            "$parent\\$name"
        } else {
            "$parent/$name"
        }
    }

    private fun JsonObject.stringValue(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.longValue(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${(kb * 10).toInt() / 10.0} KB"
        val mb = kb / 1024.0
        if (mb < 1024.0) return "${(mb * 10).toInt() / 10.0} MB"
        val gb = mb / 1024.0
        return "${(gb * 10).toInt() / 10.0} GB"
    }

    internal fun encodeBase64(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(BASE64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(BASE64_ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) BASE64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) BASE64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }
}
