// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.notes.NotesStore
import helium314.keyboard.latin.personalization.PersonalizationHelper
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.sync.LearnedWordsSync
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.prefs

/** What "Thiết lập lại cài đặt" does for each choice of the box "also delete my data". */
data class ResetPlan(
    val emptyNotes: Boolean,
    val emptyTextShortcuts: Boolean,
    val deleteUserThemes: Boolean,
    val clearClipboard: Boolean,
    val deleteLearnedWords: Boolean,
)

object SettingsReset {
    /**
     * Preferences that are the user's own work and not a setting: notes, text shortcuts and user themes.
     * Reset never removes them; deleting them means writing an empty list (a missing list of notes would bring back the starter notes).
     */
    val personalDataKeys: Set<String> = setOf(Settings.PREF_NOTES, Settings.PREF_VIETNAMESE_MACROS, ThemeStore.PREF_USER_THEMES)

    /**
     * Kept always: the version the app last started with (without it the app would run its upgrade code again), and the time of the
     * last "delete learned words" (without it the sync would bring the deleted words back from Google Drive).
     */
    val bookkeepingKeys: Set<String> = setOf(Settings.PREF_VERSION_CODE, Settings.PREF_SYNC_RESET_EPOCH)

    fun plan(deletePersonalData: Boolean) = ResetPlan(
        emptyNotes = deletePersonalData,
        emptyTextShortcuts = deletePersonalData,
        deleteUserThemes = deletePersonalData,
        clearClipboard = deletePersonalData,
        deleteLearnedWords = deletePersonalData,
    )

    /** Of all stored preference keys, the ones to remove so that they fall back to their defaults. Never depends on the box. */
    fun keysToRemove(allKeys: Collection<String>): Set<String> =
        allKeys.filterTo(HashSet()) { it !in personalDataKeys && it !in bookkeepingKeys }

    /** Forgets everything the keyboard learned from typing: next word history and the words people start sentences with. */
    fun deleteLearnedWords(context: Context) {
        PersonalizationHelper.removeAllUserHistoryDictionaries(context)
        LearnedWordsSync.recordReset(context) // so that the sync does not bring the words back from another phone or Google Drive
    }

    /** Puts every setting back to its default. Only with [deletePersonalData] it also deletes what the user made (see [plan]). */
    fun resetAll(context: Context, deletePersonalData: Boolean) {
        val plan = plan(deletePersonalData)
        val prefs = context.prefs()
        if (plan.deleteUserThemes) ThemeStore.userThemes(context).forEach { ThemeStore.deleteUserTheme(context, it.id) }
        if (plan.emptyNotes) NotesStore.save(context, emptyList())
        if (plan.emptyTextShortcuts) prefs.edit { putString(Settings.PREF_VIETNAMESE_MACROS, "[]") }
        if (plan.clearClipboard) ClipboardDao.getInstance(context)?.let { dao ->
            dao.clear()
            ClipboardDao.clipFilesDir.listFiles()?.forEach { it.delete() }
        }
        if (plan.deleteLearnedWords) deleteLearnedWords(context)
        // the background picture and font that were set up are settings too
        Settings.getCustomBackgroundFile(context, false, false).delete()
        Settings.getCustomBackgroundFile(context, true, false).delete()
        Settings.getCustomBackgroundFile(context, false, true).delete()
        Settings.getCustomBackgroundFile(context, true, true).delete()
        Settings.getCustomFontFile(context).delete()
        Settings.getCustomEmojiFontFile(context).delete()
        Settings.clearCachedBackgroundImages()
        val remove = keysToRemove(prefs.all.keys.filterNotNull())
        prefs.edit { remove.forEach { remove(it) } }
        SubtypeSettings.reloadEnabledSubtypes(context)
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }
}
