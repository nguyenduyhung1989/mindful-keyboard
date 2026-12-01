// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search

import helium314.keyboard.latin.search.core.EverythingHttpProtocol
import helium314.keyboard.latin.search.core.SearchSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EverythingHttpProtocolTest {
    @Test fun buildsSearchUrlAndBasicAuth() {
        val url = EverythingHttpProtocol.buildSearchUrl("http://192.168.1.10:8080/", "báo cáo ext:pdf", 25)
        assertTrue(url.startsWith("http://192.168.1.10:8080/?search="))
        assertTrue(url.contains("json=1&path_column=1&size_column=1&date_modified_column=1&count=25"))
        assertFalse(url.contains(" "))

        assertNull(EverythingHttpProtocol.basicAuthHeader("", ""))
        assertEquals("Basic YWRtaW46c2VjcmV0", EverythingHttpProtocol.basicAuthHeader("admin", "secret"))
        assertNull(EverythingHttpProtocol.normalizeBaseUrl("ftp://example.com"))
    }

    @Test fun parsesJsonResponseAndConvertsFiletime() {
        // 2024-01-01T00:00:00Z -> Unix ms = 1704067200000L -> FILETIME = 133485408000000000L
        assertEquals(1_704_067_200_000L, EverythingHttpProtocol.fileTimeToEpochMillis(133_485_408_000_000_000L))
        assertEquals(0L, EverythingHttpProtocol.fileTimeToEpochMillis(0L))

        val payload = """
            {
              "totalResults": 2,
              "results": [
                {
                  "type": "folder",
                  "name": "TaiLieu",
                  "path": "D:\\Work",
                  "size": "",
                  "date_modified": "133485408000000000"
                },
                {
                  "type": "file",
                  "name": "contract.pdf",
                  "path": "D:\\Work\\TaiLieu",
                  "size": 2048,
                  "date_modified": 133485408000000000
                }
              ]
            }
        """.trimIndent()

        val response = EverythingHttpProtocol.parseResponse(payload)
        assertEquals(2, response.totalResults)
        assertEquals(2, response.items.size)

        val folder = response.items[0]
        assertEquals(SearchSource.PC_EVERYTHING, folder.source)
        assertTrue(folder.isFolder)
        assertEquals("D:\\Work\\TaiLieu", folder.uriOrPath)
        assertEquals(-1L, folder.sizeBytes)
        assertEquals(1_704_067_200_000L, folder.modifiedAtMillis)

        val file = response.items[1]
        assertFalse(file.isFolder)
        assertEquals("D:\\Work\\TaiLieu\\contract.pdf", file.uriOrPath)
        assertEquals(2048L, file.sizeBytes)
        assertTrue(file.subtitle.contains("2.0 KB"))
    }
}
