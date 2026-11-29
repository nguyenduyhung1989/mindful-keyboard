// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The one file of learned words in the hidden "app data" folder of the user's Google Drive, through the Drive v3 web interface.
 * The folder cannot be seen by the user in Drive and not by other apps. [accessToken] only carries the scope drive.appdata.
 * Used on a background thread; every problem is thrown as a [SyncException].
 */
class DriveAppDataStore(
    private val accessToken: String,
    private val baseUrl: String = "https://www.googleapis.com",
    private val fileName: String = LearnedWordsCodec.FILE_NAME,
) : RemoteStore {

    override fun read(): ByteArray? {
        val id = findFileId() ?: return null
        val response = request("GET", "/drive/v3/files/$id?alt=media")
        if (response.code == 404) return null
        response.requireOk()
        return response.body
    }

    override fun write(bytes: ByteArray) {
        val id = findFileId()
        if (id != null) {
            // HttpURLConnection cannot send PATCH, Google accepts a POST that says it is one
            val update = request(
                "POST", "/upload/drive/v3/files/$id?uploadType=media", bytes, MEDIA_TYPE,
                mapOf("X-HTTP-Method-Override" to "PATCH"),
            )
            if (update.code != 404) {
                update.requireOk()
                return
            }
        }
        val boundary = "mindfulkey-" + System.nanoTime()
        val metadata = JsonObject(mapOf(
            "name" to JsonPrimitive(fileName),
            "parents" to JsonArray(listOf(JsonPrimitive(APP_DATA_FOLDER))),
        )).toString()
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n".toByteArray())
            write("--$boundary\r\nContent-Type: $MEDIA_TYPE\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        request("POST", "/upload/drive/v3/files?uploadType=multipart", body, "multipart/related; boundary=$boundary").requireOk()
    }

    override fun delete() {
        val id = findFileId() ?: return
        val response = request("DELETE", "/drive/v3/files/$id")
        if (response.code != 404) response.requireOk()
    }

    /** The oldest file of that name (every phone picks the same one when two were created at the same time). */
    private fun findFileId(): String? {
        val query = URLEncoder.encode("name = '$fileName' and trashed = false", "UTF-8")
        val response = request(
            "GET",
            "/drive/v3/files?spaces=$APP_DATA_FOLDER&q=$query&orderBy=createdTime&pageSize=10&fields=files(id,name)",
        )
        response.requireOk()
        val files = (Json.parseToJsonElement(response.body.toString(Charsets.UTF_8)) as? JsonObject)?.get("files") as? JsonArray
        return files?.firstNotNullOfOrNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull }
    }

    private class Response(val code: Int, val body: ByteArray) {
        fun requireOk() {
            if (code in 200..299) return
            throw failureOf(code, body)
        }
    }

    private fun request(
        method: String, path: String, body: ByteArray? = null, contentType: String? = null, extraHeaders: Map<String, String> = emptyMap(),
    ): Response {
        val connection = try {
            URL(baseUrl + path).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw SyncException(SyncFailure.OTHER, "Bad address", e)
        }
        try {
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
            connection.readTimeout = READ_TIMEOUT_MILLIS
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Accept-Encoding", "identity")
            extraHeaders.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType ?: MEDIA_TYPE)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            return Response(code, stream?.use { readLimited(it) } ?: ByteArray(0))
        } catch (e: SyncException) {
            throw e
        } catch (e: IOException) {
            throw SyncException(SyncFailure.NO_NETWORK, "No network: ${e.javaClass.simpleName}", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_DOWNLOAD_BYTES) throw SyncException(SyncFailure.BAD_REMOTE_DATA, "The file in Google Drive is too large")
        }
        return out.toByteArray()
    }

    companion object {
        const val APP_DATA_FOLDER = "appDataFolder"
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val MEDIA_TYPE = "application/gzip"
        private const val CONNECT_TIMEOUT_MILLIS = 15_000
        private const val READ_TIMEOUT_MILLIS = 30_000
        private const val MAX_DOWNLOAD_BYTES = 64L * 1024 * 1024

        /** What a failed answer of Drive means for the user. */
        fun failureOf(code: Int, body: ByteArray): SyncException {
            val reason = errorReason(body)
            val kind = when {
                code == 401 -> SyncFailure.NEEDS_SIGN_IN
                code == 403 && reason == "accessNotConfigured" -> SyncFailure.NOT_ALLOWED
                code == 403 && reason in TRY_LATER_REASONS -> SyncFailure.SERVER
                code == 403 -> SyncFailure.NEEDS_SIGN_IN
                else -> SyncFailure.SERVER
            }
            return SyncException(kind, "Google Drive answered $code${if (reason.isEmpty()) "" else " ($reason)"}")
        }

        private val TRY_LATER_REASONS = setOf(
            "rateLimitExceeded", "userRateLimitExceeded", "dailyLimitExceeded", "quotaExceeded", "storageQuotaExceeded", "backendError",
        )

        private fun errorReason(body: ByteArray): String = try {
            val error = (Json.parseToJsonElement(body.toString(Charsets.UTF_8)) as? JsonObject)?.get("error") as? JsonObject
            val first = (error?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject
            (first?.get("reason") as? JsonPrimitive)?.contentOrNull.orEmpty()
        } catch (e: Exception) {
            ""
        }
    }
}
