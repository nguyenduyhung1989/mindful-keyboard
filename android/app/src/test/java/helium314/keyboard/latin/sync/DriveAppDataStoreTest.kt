// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Drive calls against a small web server on this computer that plays Google Drive. */
class DriveAppDataStoreTest {
    private class Seen(val method: String, val path: String, val query: String, val headers: Map<String, String>, val body: ByteArray)

    private lateinit var server: HttpServer
    private val seen = mutableListOf<Seen>()
    private var stored: ByteArray? = null
    private var storedId = "file-1"
    private var forcedStatus: Int? = null
    private var forcedBody = ""
    private var updateReturns404 = false

    private val store get() = DriveAppDataStore("secret-token", "http://127.0.0.1:${server.address.port}")

    @BeforeTest fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex -> handle(ex) }
        server.start()
    }

    @AfterTest fun stop() = server.stop(0)

    private fun reply(ex: HttpExchange, code: Int, body: ByteArray = ByteArray(0)) {
        ex.sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) ex.responseBody.use { it.write(body) } else ex.responseBody.close()
    }

    private fun handle(ex: HttpExchange) {
        val body = ex.requestBody.readBytes()
        val headers = ex.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }
        seen += Seen(ex.requestMethod, ex.requestURI.path, URLDecoder.decode(ex.requestURI.rawQuery.orEmpty(), "UTF-8"), headers, body)
        forcedStatus?.let { reply(ex, it, forcedBody.toByteArray()); return }
        val path = ex.requestURI.path
        val query = URLDecoder.decode(ex.requestURI.rawQuery.orEmpty(), "UTF-8")
        when {
            ex.requestMethod == "GET" && path == "/drive/v3/files" ->
                reply(ex, 200, (if (stored != null) """{"files":[{"id":"$storedId","name":"x"}]}""" else """{"files":[]}""").toByteArray())
            ex.requestMethod == "GET" && path == "/drive/v3/files/$storedId" && "alt=media" in query -> reply(ex, 200, stored ?: ByteArray(0))
            ex.requestMethod == "POST" && path == "/upload/drive/v3/files/$storedId" -> {
                if (updateReturns404) reply(ex, 404) else { stored = body; reply(ex, 200, "{}".toByteArray()) }
            }
            ex.requestMethod == "POST" && path == "/upload/drive/v3/files" -> {
                val text = body.toString(Charsets.ISO_8859_1)
                val start = text.indexOf("\r\n\r\n", text.indexOf("application/gzip")) + 4
                val end = text.lastIndexOf("\r\n--")
                stored = text.substring(start, end).toByteArray(Charsets.ISO_8859_1)
                reply(ex, 200, "{}".toByteArray())
            }
            ex.requestMethod == "DELETE" && path == "/drive/v3/files/$storedId" -> { stored = null; reply(ex, 204) }
            else -> reply(ex, 400)
        }
    }

    private val sample = byteArrayOf(0x1f, 0x8b.toByte(), 0, 1, 2, 127, -128, 55)

    @Test fun readsNothingWhenThereIsNoFile() {
        assertNull(store.read())
    }

    @Test fun findsTheFileOnlyInTheHiddenAppFolderAndSendsTheToken() {
        store.read()
        val list = seen.first()
        assertEquals("Bearer secret-token", list.headers["authorization"])
        assertTrue("spaces=appDataFolder" in list.query)
        assertTrue("name = '${LearnedWordsCodec.FILE_NAME}'" in list.query)
        assertTrue("orderBy=createdTime" in list.query)
    }

    @Test fun firstWriteCreatesTheFileInTheAppFolder() {
        store.write(sample)
        val upload = seen.last()
        assertEquals("POST", upload.method)
        assertEquals("/upload/drive/v3/files", upload.path)
        val text = upload.body.toString(Charsets.ISO_8859_1)
        assertTrue("\"parents\":[\"appDataFolder\"]" in text)
        assertTrue("\"name\":\"${LearnedWordsCodec.FILE_NAME}\"" in text)
        assertTrue(upload.headers.getValue("content-type").startsWith("multipart/related; boundary="))
        assertContentEquals(sample, stored)
    }

    @Test fun nextWriteReplacesTheContentOfTheSameFile() {
        store.write(sample)
        val second = byteArrayOf(9, 8, 7)
        store.write(second)
        val update = seen.last()
        assertEquals("/upload/drive/v3/files/file-1", update.path)
        assertEquals("PATCH", update.headers["x-http-method-override"])
        assertEquals("POST", update.method)
        assertContentEquals(second, stored)
        assertEquals(1, seen.count { it.path == "/upload/drive/v3/files" })
    }

    @Test fun fileThatDisappearedBetweenListAndUpdateIsCreatedAgain() {
        store.write(sample)
        updateReturns404 = true
        val third = byteArrayOf(5, 5)
        store.write(third)
        assertEquals(2, seen.count { it.path == "/upload/drive/v3/files" })
        assertContentEquals(third, stored)
    }

    @Test fun readGivesBackTheBytes() {
        store.write(sample)
        assertContentEquals(sample, store.read())
    }

    @Test fun deleteRemovesTheFileAndIsHarmlessWithoutOne() {
        store.delete()
        store.write(sample)
        store.delete()
        assertNull(stored)
        assertEquals("DELETE", seen.last().method)
    }

    @Test fun expiredOrRefusedTokenNeedsSignIn() {
        forcedStatus = 401
        assertEquals(SyncFailure.NEEDS_SIGN_IN, assertFailsWith<SyncException> { store.read() }.failure)
        forcedStatus = 403
        forcedBody = """{"error":{"code":403,"errors":[{"reason":"insufficientPermissions"}]}}"""
        assertEquals(SyncFailure.NEEDS_SIGN_IN, assertFailsWith<SyncException> { store.read() }.failure)
    }

    @Test fun driveNotTurnedOnForTheAppMeansNotAllowedYet() {
        forcedStatus = 403
        forcedBody = """{"error":{"code":403,"errors":[{"reason":"accessNotConfigured"}]}}"""
        assertEquals(SyncFailure.NOT_ALLOWED, assertFailsWith<SyncException> { store.read() }.failure)
    }

    @Test fun busyOrFullDriveIsATryLaterProblem() {
        forcedStatus = 403
        forcedBody = """{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}"""
        assertEquals(SyncFailure.SERVER, assertFailsWith<SyncException> { store.read() }.failure)
        forcedStatus = 503
        forcedBody = ""
        assertEquals(SyncFailure.SERVER, assertFailsWith<SyncException> { store.write(sample) }.failure)
    }

    @Test fun noServerMeansNoNetwork() {
        val port = server.address.port
        server.stop(0)
        val e = assertFailsWith<SyncException> { DriveAppDataStore("t", "http://127.0.0.1:$port").read() }
        assertEquals(SyncFailure.NO_NETWORK, e.failure)
    }
}
