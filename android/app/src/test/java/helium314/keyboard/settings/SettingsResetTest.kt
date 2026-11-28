// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.keyboard.theme.ThemeBackground
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.keyboard.theme.UserTheme
import helium314.keyboard.keyboard.theme.UserThemes
import helium314.keyboard.latin.App
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Thiết lập lại cài đặt": settings go back to defaults; the user's own data goes only when the extra box is ticked. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class SettingsResetTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()
    private val notesJson = """[{"id":1,"text":"Của tôi","color":"WHITE","createdAt":5}]"""
    private val macrosJson = """[{"shortcut":"tks","phrase":"cảm ơn"}]"""
    private val theme = UserTheme("user_00000001", "Của tôi", ThemeBackground.Solid(0xFF112233.toInt()), keyColor = 0xFF445566.toInt(), labelColor = 0xFF000000.toInt())
    private val themesJson = UserThemes.encode(listOf(theme))

    private fun fill() {
        ctx.prefs().edit {
            clear()
            putString(Settings.PREF_NOTES, notesJson)
            putString(Settings.PREF_VIETNAMESE_MACROS, macrosJson)
            putString(ThemeStore.PREF_USER_THEMES, themesJson)
            putInt(Settings.PREF_VERSION_CODE, 4242)
            putInt(Settings.PREF_VIETNAMESE_INPUT_TYPE, 1)
            putBoolean(Settings.PREF_VIETNAMESE_USE_MACRO, true)
            putString(Settings.PREF_THEME_COLORS, "dark")
        }
    }

    // ---- the rules ----

    @Test fun theBoxChangesOnlyWhatIsDeleted() {
        assertEquals(ResetPlan(false, false, false, false, false), SettingsReset.plan(false))
        assertEquals(ResetPlan(true, true, true, true, true), SettingsReset.plan(true))
    }

    @Test fun settingsGoAndTheUsersWorkStays() {
        val keys = listOf(
            Settings.PREF_NOTES, Settings.PREF_VIETNAMESE_MACROS, ThemeStore.PREF_USER_THEMES, Settings.PREF_VERSION_CODE,
            Settings.PREF_VIETNAMESE_INPUT_TYPE, Settings.PREF_THEME_COLORS, "some_key_added_later",
        )
        assertEquals(
            setOf(Settings.PREF_VIETNAMESE_INPUT_TYPE, Settings.PREF_THEME_COLORS, "some_key_added_later"),
            SettingsReset.keysToRemove(keys)
        )
    }

    // ---- the real thing on stored preferences ----

    @Test fun resetWithoutTheBoxKeepsNotesShortcutsThemesClipboardAndLearnedWords() {
        fill()
        val dao = ClipboardDao.getInstance(ctx)
        assertNotNull(dao)
        dao.clear()
        dao.addClip(1000L, false, "đã chép")
        val learned = File(ctx.filesDir, "UserHistoryDictionary.vi.dict").also { it.writeText("x") }
        SettingsReset.resetAll(ctx, deletePersonalData = false)
        val prefs = ctx.prefs()
        assertEquals(notesJson, prefs.getString(Settings.PREF_NOTES, null))
        assertEquals(macrosJson, prefs.getString(Settings.PREF_VIETNAMESE_MACROS, null))
        assertEquals(themesJson, prefs.getString(ThemeStore.PREF_USER_THEMES, null))
        assertEquals(4242, prefs.getInt(Settings.PREF_VERSION_CODE, 0))
        assertFalse(prefs.contains(Settings.PREF_VIETNAMESE_INPUT_TYPE))
        assertFalse(prefs.contains(Settings.PREF_VIETNAMESE_USE_MACRO))
        assertFalse(prefs.contains(Settings.PREF_THEME_COLORS))
        assertEquals(1, dao.count())
        assertTrue(learned.exists())
    }

    @Test fun resetWithTheBoxAlsoDeletesTheUsersData() {
        fill()
        val dao = ClipboardDao.getInstance(ctx)
        assertNotNull(dao)
        dao.clear()
        dao.addClip(1000L, true, "đã ghim") // pinned items go too
        dao.addClip(2000L, false, "đã chép")
        val learned = File(ctx.filesDir, "UserHistoryDictionary.vi.dict").also { it.writeText("x") }
        SettingsReset.resetAll(ctx, deletePersonalData = true)
        val prefs = ctx.prefs()
        // empty lists, not missing ones: a missing list of notes would bring the starter notes back
        assertEquals("[]", prefs.getString(Settings.PREF_NOTES, null))
        assertEquals("[]", prefs.getString(Settings.PREF_VIETNAMESE_MACROS, null))
        assertEquals(emptyList(), UserThemes.decode(prefs.getString(ThemeStore.PREF_USER_THEMES, null)))
        assertEquals(4242, prefs.getInt(Settings.PREF_VERSION_CODE, 0))
        assertFalse(prefs.contains(Settings.PREF_VIETNAMESE_INPUT_TYPE))
        assertEquals(0, dao.count())
        assertFalse(learned.exists())
    }
}
