// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.notes

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

/** Reads and writes the notes in the app's own preferences. Nothing is sent anywhere. */
object NotesStore {
    fun load(context: Context): List<Note> {
        val prefs = context.prefs()
        val stored = prefs.getString(Settings.PREF_NOTES, null)
        val notes = Notes.load(stored, starterTexts(context), System.currentTimeMillis())
        // keep the starter notes' ids and times: they are only created once
        if (stored == null) save(context, notes)
        return notes
    }

    fun save(context: Context, notes: List<Note>) {
        context.prefs().edit { putString(Settings.PREF_NOTES, Notes.encode(notes)) }
    }

    private fun starterTexts(context: Context) = listOf(
        context.getString(R.string.note_starter_greeting),
        context.getString(R.string.note_starter_thanks),
        context.getString(R.string.note_starter_good_night),
    )
}
