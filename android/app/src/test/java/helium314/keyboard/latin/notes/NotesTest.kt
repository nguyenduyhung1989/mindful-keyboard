// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.notes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The notes list: storage format, starter notes on first run, and add / edit / delete / color. */
class NotesTest {
    private val starters = listOf("Chào bạn", "Cảm ơn bạn", "Ngủ ngon")
    private val now = 1_700_000_000_000L

    @Test fun firstRunGivesTheStarterNotes() {
        val notes = Notes.load(null, starters, now)
        assertEquals(starters, notes.map { it.text })
        assertEquals(3, notes.map { it.id }.toSet().size)
        assertTrue(notes.all { it.color == NoteColor.WHITE })
        // the first starter note is the newest
        assertEquals(notes.map { it.createdAt }.sortedDescending(), notes.map { it.createdAt })
    }

    @Test fun anEmptyStoredListStaysEmpty() {
        assertEquals(emptyList(), Notes.load("[]", starters, now))
    }

    @Test fun deletingEverythingDoesNotBringTheStartersBack() {
        var notes = Notes.load(null, starters, now)
        notes.toList().forEach { notes = Notes.delete(notes, it.id) }
        assertEquals(emptyList(), Notes.load(Notes.encode(notes), starters, now))
    }

    @Test fun aStoredListIsKeptAsIs() {
        val stored = Notes.encode(listOf(Note(7, "Của tôi", NoteColor.RED, 5)))
        assertEquals(listOf(Note(7, "Của tôi", NoteColor.RED, 5)), Notes.load(stored, starters, now))
    }

    @Test fun jsonRoundTripKeepsEverything() {
        val notes = listOf(
            Note(2, "Dòng một\nDòng hai, 🇻🇳 \"trích dẫn\"", NoteColor.GREEN, 1234),
            Note(1, "Ghi chú vàng", NoteColor.YELLOW, 99),
            Note(3, "Trắng", NoteColor.WHITE, 0),
        )
        assertEquals(notes, Notes.decode(Notes.encode(notes)))
    }

    @Test fun missingOrBrokenStorageGivesAnEmptyList() {
        assertEquals(emptyList(), Notes.decode(null))
        assertEquals(emptyList(), Notes.decode(""))
        assertEquals(emptyList(), Notes.decode("not json"))
        assertEquals(emptyList(), Notes.decode("""{"id":1}"""))
    }

    @Test fun decodeIgnoresUnknownFieldsAndColors() {
        val stored = """[{"id":1,"text":"a","color":"PURPLE","createdAt":3,"extra":true}]"""
        assertEquals(listOf(Note(1, "a", NoteColor.WHITE, 3)), Notes.decode(stored))
    }

    @Test fun decodeDropsBlankTextTooLongTextAndDuplicateIds() {
        val tooLong = "x".repeat(Notes.MAX_TEXT_LENGTH + 1)
        val stored = """[{"id":1,"text":"ok","color":"RED","createdAt":1},{"id":2,"text":"  ","createdAt":1},""" +
            """{"id":3,"text":"$tooLong","createdAt":1},{"id":1,"text":"again","createdAt":1}]"""
        assertEquals(listOf(Note(1, "ok", NoteColor.RED, 1)), Notes.decode(stored))
    }

    @Test fun addPutsTheNewNoteOnTopWithAFreshId() {
        val notes = Notes.add(Notes.load(null, starters, now), "  Mới  ", NoteColor.YELLOW, now + 5)
        assertEquals(4, notes.size)
        assertEquals(Note(notes[0].id, "Mới", NoteColor.YELLOW, now + 5), notes[0])
        assertEquals(4, notes.map { it.id }.toSet().size)
    }

    @Test fun addToAnEmptyListWorks() {
        assertEquals(listOf(Note(1, "a", NoteColor.WHITE, 9)), Notes.add(emptyList(), "a", NoteColor.WHITE, 9))
    }

    @Test fun addingBlankTextChangesNothing() {
        val notes = Notes.load(null, starters, now)
        assertEquals(notes, Notes.add(notes, "   \n", NoteColor.WHITE, now))
        assertEquals(notes, Notes.add(notes, "x".repeat(Notes.MAX_TEXT_LENGTH + 1), NoteColor.WHITE, now))
    }

    @Test fun editChangesOnlyTheTextOfThatNote() {
        val notes = Notes.setColor(Notes.load(null, starters, now), 2, NoteColor.GREEN)
        val edited = Notes.edit(notes, 2, " Đã sửa ")
        assertEquals(notes.map { it.id }, edited.map { it.id })
        val note = edited.first { it.id == 2L }
        assertEquals("Đã sửa", note.text)
        assertEquals(NoteColor.GREEN, note.color)
        assertEquals(notes.first { it.id == 2L }.createdAt, note.createdAt)
        assertEquals(notes.filter { it.id != 2L }, edited.filter { it.id != 2L })
    }

    @Test fun editWithBlankTextChangesNothing() {
        val notes = Notes.load(null, starters, now)
        assertEquals(notes, Notes.edit(notes, 1, "  "))
    }

    @Test fun deleteRemovesOnlyThatNote() {
        val notes = Notes.load(null, starters, now)
        val after = Notes.delete(notes, 2)
        assertEquals(2, after.size)
        assertNull(after.firstOrNull { it.id == 2L })
        assertEquals(notes, Notes.delete(notes, 99))
    }

    @Test fun colorCanBeSetToEachOfTheFourColors() {
        var notes = Notes.load(null, starters, now)
        for (color in NoteColor.entries) {
            notes = Notes.setColor(notes, 1, color)
            assertEquals(color, notes.first { it.id == 1L }.color)
            assertEquals(color, Notes.decode(Notes.encode(notes)).first { it.id == 1L }.color)
        }
        assertEquals(4, NoteColor.entries.size)
    }

    @Test fun onlyColoredNotesHaveACardColor() {
        assertNull(NoteColor.WHITE.cardColor)
        assertEquals(3, NoteColor.entries.mapNotNull { it.cardColor }.toSet().size)
    }
}
