// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search

import helium314.keyboard.latin.search.core.QueryParser
import helium314.keyboard.latin.search.core.SearchSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueryParserTest {
    @Test fun parsesSourcePrefixes() {
        assertEquals(SearchSource.NOTES, QueryParser.parse("n: chao").sourceFilter)
        assertEquals(SearchSource.MACROS, QueryParser.parse("m:dc").sourceFilter)
        assertEquals(SearchSource.CLIPBOARD, QueryParser.parse("cb: address").sourceFilter)
        assertEquals(SearchSource.MOOD, QueryParser.parse("mood: vui").sourceFilter)
        assertEquals(SearchSource.FILES, QueryParser.parse("f: report").sourceFilter)
        assertEquals(SearchSource.APPS, QueryParser.parse("a: zalo").sourceFilter)
        assertEquals(SearchSource.APPS, QueryParser.parse("app: chrome").sourceFilter)
        assertEquals(SearchSource.CONTACTS, QueryParser.parse("ct: hung").sourceFilter)
        assertEquals(SearchSource.PC_EVERYTHING, QueryParser.parse("pc: invoice").sourceFilter)
        assertNull(QueryParser.parse("hello world").sourceFilter)
        assertEquals("invoice", QueryParser.parse("pc: invoice").cleanQueryForRemote)
    }

    @Test fun parsesExtensionsAndMatches() {
        val parsed = QueryParser.parse("f: ext:pdf;md bao cao")
        assertEquals(SearchSource.FILES, parsed.sourceFilter)
        assertEquals(setOf("pdf", "md"), parsed.extensions)

        assertTrue(parsed.matches("Báo cáo quý 1.pdf", "Documents"))
        assertTrue(parsed.matches("bao_cao.MD", "Notes"))
        assertFalse(parsed.matches("Báo cáo quý 1.docx", "Documents"))
        assertFalse(parsed.matches("Báo cáo quý 1", "Notes", extension = ""))
    }

    @Test fun supportsExactPhraseExcludeAndOrGroups() {
        val phraseQuery = QueryParser.parse("\"hop dong\" !nhap")
        assertTrue(phraseQuery.matches("Hợp đồng lao động 2026"))
        assertFalse(phraseQuery.matches("Hợp tác đồng thuận"))
        assertFalse(phraseQuery.matches("Hợp đồng bản nháp"))

        val orQuery = QueryParser.parse("bien ban | hop dong !huy")
        assertTrue(orQuery.matches("Biên bản họp"))
        assertTrue(orQuery.matches("Hợp đồng chính thức"))
        assertFalse(orQuery.matches("Hợp đồng đã hủy"))
        assertFalse(orQuery.matches("Ghi chú cá nhân"))
    }
}
