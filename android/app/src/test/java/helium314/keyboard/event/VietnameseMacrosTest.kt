// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The text shortcut table: storage format, validation and editing. */
class VietnameseMacrosTest {
    private val vn = VietnameseMacro("vn", "Việt Nam của tôi")
    private val hn = VietnameseMacro("hn", "Hà Nội, 🇻🇳\nthành phố")

    @Test fun encodeThenDecodeKeepsEverything() {
        val table = listOf(vn, hn)
        assertEquals(table, VietnameseMacros.decode(VietnameseMacros.encode(table)))
    }

    @Test fun emptyTableRoundTrips() {
        assertEquals("[]", VietnameseMacros.encode(emptyList()))
        assertEquals(emptyList(), VietnameseMacros.decode("[]"))
    }

    @Test fun missingOrBrokenStorageGivesAnEmptyTable() {
        assertEquals(emptyList(), VietnameseMacros.decode(null))
        assertEquals(emptyList(), VietnameseMacros.decode(""))
        assertEquals(emptyList(), VietnameseMacros.decode("not json"))
        assertEquals(emptyList(), VietnameseMacros.decode("""{"shortcut":"vn"}"""))
    }

    @Test fun decodeDropsEntriesTheEngineCannotUse() {
        val stored = """[{"shortcut":"vn","phrase":"Việt Nam"},{"shortcut":"a b","phrase":"x"},""" +
            """{"shortcut":"","phrase":"x"},{"shortcut":"ok","phrase":""},{"shortcut":"VN","phrase":"dup"}]"""
        assertEquals(listOf(VietnameseMacro("vn", "Việt Nam")), VietnameseMacros.decode(stored))
    }

    @Test fun decodeIgnoresUnknownFields() {
        val stored = """[{"shortcut":"vn","phrase":"Việt Nam","extra":1}]"""
        assertEquals(listOf(VietnameseMacro("vn", "Việt Nam")), VietnameseMacros.decode(stored))
    }

    @Test fun shortcutValidation() {
        assertTrue(VietnameseMacros.isValidShortcut("vn"))
        assertTrue(VietnameseMacros.isValidShortcut("Ab2"))
        assertFalse(VietnameseMacros.isValidShortcut(""))
        assertFalse(VietnameseMacros.isValidShortcut("2fa"))
        assertFalse(VietnameseMacros.isValidShortcut("v n"))
        assertFalse(VietnameseMacros.isValidShortcut("v.n"))
        assertFalse(VietnameseMacros.isValidShortcut("việt"))
        assertFalse(VietnameseMacros.isValidShortcut("a".repeat(VietnameseMacros.MAX_SHORTCUT_LENGTH + 1)))
    }

    @Test fun phraseValidation() {
        assertTrue(VietnameseMacros.isValidPhrase("Việt Nam"))
        assertFalse(VietnameseMacros.isValidPhrase("   "))
        assertFalse(VietnameseMacros.isValidPhrase("x".repeat(VietnameseMacros.MAX_PHRASE_LENGTH + 1)))
    }

    @Test fun addKeepsTheTableSorted() {
        val table = VietnameseMacros.upsert(listOf(vn), null, hn)
        assertEquals(listOf(hn, vn), table)
    }

    @Test fun editReplacesTheOldEntry() {
        val edited = VietnameseMacro("vnm", "Việt Nam")
        assertEquals(listOf(hn, edited), VietnameseMacros.upsert(listOf(vn, hn), vn, edited))
    }

    @Test fun deleteRemovesTheEntry() {
        assertEquals(listOf(hn), VietnameseMacros.remove(listOf(vn, hn), vn))
    }

    @Test fun duplicateDetectionIgnoresCaseAndTheEntryBeingEdited() {
        val table = listOf(vn, hn)
        assertTrue(VietnameseMacros.isTaken(table, "VN"))
        assertFalse(VietnameseMacros.isTaken(table, "VN", except = vn))
        assertFalse(VietnameseMacros.isTaken(table, "xyz"))
    }

    @Test fun configParsesTheStoredTableOnlyWhenItChanges() {
        val json = VietnameseMacros.encode(listOf(vn))
        VietnameseConfig.update(0, false, false, true, true, false, false, json)
        val first = VietnameseConfig.current
        assertEquals(listOf(vn), first.macros)
        assertTrue(first.useMacro)
        VietnameseConfig.update(0, false, false, true, true, true, true, json)
        assertTrue(VietnameseConfig.current.quickStartConsonant)
        assertTrue(VietnameseConfig.current.quickEndConsonant)
        assertTrue(first.macros === VietnameseConfig.current.macros)
        VietnameseConfig.override(VietnameseConfig())
    }
}
