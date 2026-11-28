// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.notes

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The four card colors a note can have. */
enum class NoteColor { WHITE, YELLOW, GREEN, RED }

/** One saved phrase ("ghi chú"). [createdAt] is epoch milliseconds, [id] is unique inside the list. */
@Serializable
data class Note(val id: Long, val text: String, val color: NoteColor = NoteColor.WHITE, val createdAt: Long)

/**
 * The user's notes. They are stored as one JSON string in the app's own preferences (see [NotesStore]),
 * so they never leave the device. All functions here are pure: they take the current list and return the new one.
 */
object Notes {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true // an unknown color becomes white instead of losing the whole list
        encodeDefaults = true
    }

    /** Far more than anyone saves as one phrase, but keeps the stored string and the list rows small. */
    const val MAX_TEXT_LENGTH = 2000

    fun encode(notes: List<Note>): String = json.encodeToString(notes)

    /** Reads the stored list; anything unreadable gives an empty list (the keyboard must keep working). */
    fun decode(stored: String?): List<Note> {
        if (stored.isNullOrBlank()) return emptyList()
        val list = try {
            json.decodeFromString<List<Note>>(stored)
        } catch (_: Exception) {
            return emptyList()
        }
        return list.filter { isValidText(it.text) }.distinctBy { it.id }
    }

    /**
     * The list to show. When nothing has ever been stored ([stored] is null, first run) it is the starter notes;
     * once the user has stored a list, even an empty one, the starter notes never come back.
     */
    fun load(stored: String?, starterTexts: List<String>, now: Long): List<Note> =
        if (stored == null) starters(starterTexts, now) else decode(stored)

    /** The starter notes. They get slightly different times so their order is stable; the first one is the newest. */
    fun starters(texts: List<String>, now: Long): List<Note> =
        texts.mapIndexed { index, text -> Note(texts.size - index.toLong(), text, NoteColor.WHITE, now - index * 1000L) }

    fun isValidText(text: String) = text.isNotBlank() && text.length <= MAX_TEXT_LENGTH

    /** Puts a new note at the top of the list. Invalid text changes nothing. */
    fun add(notes: List<Note>, text: String, color: NoteColor, now: Long): List<Note> {
        val clean = text.trim()
        if (!isValidText(clean)) return notes
        val id = (notes.maxOfOrNull { it.id } ?: 0L) + 1
        return listOf(Note(id, clean, color, now)) + notes
    }

    /** Replaces the text of note [id]; its place, color and time stay. Invalid text changes nothing. */
    fun edit(notes: List<Note>, id: Long, text: String): List<Note> {
        val clean = text.trim()
        if (!isValidText(clean)) return notes
        return notes.map { if (it.id == id) it.copy(text = clean) else it }
    }

    fun delete(notes: List<Note>, id: Long): List<Note> = notes.filter { it.id != id }

    fun setColor(notes: List<Note>, id: Long, color: NoteColor): List<Note> =
        notes.map { if (it.id == id) it.copy(color = color) else it }
}
