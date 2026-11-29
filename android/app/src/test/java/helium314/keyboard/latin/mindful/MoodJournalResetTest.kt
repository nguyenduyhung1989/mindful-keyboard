// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsReset
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The mood journal is the user's own record: "Xoá từ đã học" and "Thiết lập lại cài đặt" never touch it, only its own delete button does. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class MoodJournalResetTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()

    private fun journal() = MoodJournal(File(ctx.noBackupFilesDir, "mindful"))

    private fun fill(journal: MoodJournal): List<MoodEvent> {
        journal.clear()
        val now = System.currentTimeMillis()
        val events = listOf(
            MoodEvent(now - 60_000, Mood.SAD, 2, MoodSource.CHECK_IN),
            MoodEvent(now - 30_000, Mood.ANGRY, 3, MoodSource.TYPING),
        )
        events.forEach { journal.record(it) }
        return events
    }

    @Test fun theInstanceUsesTheFolderThatBackupAndRestoreSkip() {
        assertEquals(File(ctx.noBackupFilesDir, "mindful"), MoodJournal.getInstance(ctx).file.parentFile)
    }

    @Test fun deletingLearnedWordsLeavesTheJournal() {
        val journal = journal()
        val events = fill(journal)
        SettingsReset.deleteLearnedWords(ctx)
        assertEquals(events, journal().events())
    }

    @Test fun resetAllLeavesTheJournalWithOrWithoutDeletingPersonalData() {
        val journal = journal()
        val events = fill(journal)
        SettingsReset.resetAll(ctx, deletePersonalData = false)
        assertEquals(events, journal().events())
        SettingsReset.resetAll(ctx, deletePersonalData = true)
        assertEquals(events, journal().events())
        assertTrue(journal.file.exists())
    }

    @Test fun resetAllPutsTheMindfulSettingsBackToDefaultsButKeepsTheJournal() {
        val journal = journal()
        val events = fill(journal)
        ctx.prefs().edit { putBoolean(Settings.PREF_MINDFUL_JOURNAL, false); putInt(Settings.PREF_MINDFUL_CHECK_IN_HOURS, 24) }
        SettingsReset.resetAll(ctx, deletePersonalData = false)
        val settings = MindfulSettings.from(ctx.prefs())
        assertTrue(settings.journal)
        assertEquals(4, settings.checkInHours)
        assertEquals(events, journal().events())
    }

    @Test fun onlyItsOwnDeleteWipesIt() {
        val journal = journal()
        fill(journal)
        journal.clear()
        assertFalse(journal.file.exists())
    }
}
