// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.EverythingHttpProtocol
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchProvider
import helium314.keyboard.latin.search.core.SearchProviderResult
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownServiceException

class EverythingHttpBridgeProvider(private val context: Context) : SearchProvider {
    override val source: SearchSource = SearchSource.PC_EVERYTHING

    override suspend fun search(parsed: ParsedQuery, limit: Int): SearchProviderResult = withContext(Dispatchers.IO) {
        val config = EverythingBridgeConfig.load(context)
        if (!config.enabled) {
            return@withContext SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = emptyList(),
                statusMessage = context.getString(R.string.quick_search_pc_disabled),
                isError = false,
            )
        }
        if (config.url.isBlank()) {
            return@withContext SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = emptyList(),
                statusMessage = context.getString(R.string.quick_search_pc_no_url),
                isError = true,
            )
        }
        val normalizedUrl = EverythingHttpProtocol.normalizeBaseUrl(config.url)
        if (normalizedUrl == null) {
            return@withContext SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = emptyList(),
                statusMessage = context.getString(R.string.quick_search_pc_invalid_url),
                isError = true,
            )
        }

        val remoteQuery = parsed.cleanQueryForRemote
        executeQuery(normalizedUrl, config, remoteQuery, parsed, limit)
    }

    suspend fun testConnection(config: EverythingBridgeConfig): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (config.url.isBlank()) {
            return@withContext false to context.getString(R.string.quick_search_pc_no_url)
        }
        val normalizedUrl = EverythingHttpProtocol.normalizeBaseUrl(config.url)
            ?: return@withContext false to context.getString(R.string.quick_search_pc_invalid_url)

        val requestUrl = EverythingHttpProtocol.buildSearchUrl(normalizedUrl, "", 1)
        try {
            val response = fetchRaw(requestUrl, config)
            if (response.code == 401) {
                return@withContext false to context.getString(R.string.quick_search_pc_auth_failed)
            }
            if (response.code !in 200..299) {
                return@withContext false to context.getString(R.string.quick_search_pc_http_error, response.code)
            }
            val parsedResponse = EverythingHttpProtocol.parseResponse(response.body)
            true to context.getString(R.string.quick_search_pc_test_ok, parsedResponse.totalResults)
        } catch (_: UnknownServiceException) {
            false to context.getString(R.string.quick_search_pc_cleartext_blocked)
        } catch (e: Exception) {
            false to context.getString(
                R.string.quick_search_pc_offline,
                e.message ?: e.javaClass.simpleName,
            )
        }
    }

    private fun executeQuery(
        baseUrl: String,
        config: EverythingBridgeConfig,
        remoteQuery: String,
        parsed: ParsedQuery,
        limit: Int,
    ): SearchProviderResult {
        val requestUrl = EverythingHttpProtocol.buildSearchUrl(baseUrl, remoteQuery, limit)
        return try {
            val response = fetchRaw(requestUrl, config)
            if (response.code == 401) {
                return SearchProviderResult(
                    source = SearchSource.PC_EVERYTHING,
                    items = emptyList(),
                    statusMessage = context.getString(R.string.quick_search_pc_auth_failed),
                    isError = true,
                )
            }
            if (response.code !in 200..299) {
                return SearchProviderResult(
                    source = SearchSource.PC_EVERYTHING,
                    items = emptyList(),
                    statusMessage = context.getString(R.string.quick_search_pc_http_error, response.code),
                    isError = true,
                )
            }
            val parsedResponse = EverythingHttpProtocol.parseResponse(response.body)
            SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = SearchRanker.rank(parsedResponse.items, parsed, limit),
            )
        } catch (_: UnknownServiceException) {
            SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = emptyList(),
                statusMessage = context.getString(R.string.quick_search_pc_cleartext_blocked),
                isError = true,
            )
        } catch (e: Exception) {
            SearchProviderResult(
                source = SearchSource.PC_EVERYTHING,
                items = emptyList(),
                statusMessage = context.getString(
                    R.string.quick_search_pc_offline,
                    e.message ?: e.javaClass.simpleName,
                ),
                isError = true,
            )
        }
    }

    private data class RawHttpResponse(val code: Int, val body: String)

    private fun fetchRaw(requestUrl: String, config: EverythingBridgeConfig): RawHttpResponse {
        val conn = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            EverythingHttpProtocol.basicAuthHeader(config.username, config.password)?.let { auth ->
                setRequestProperty("Authorization", auth)
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            RawHttpResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 2500
    }
}
