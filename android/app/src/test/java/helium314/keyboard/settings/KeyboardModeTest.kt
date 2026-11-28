// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.core.content.edit
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.KeyboardMode
import helium314.keyboard.latin.settings.KeyboardModes
import helium314.keyboard.latin.settings.ModeAction
import helium314.keyboard.latin.settings.ModeFlags
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.settings.findIndexOfDefaultSetting
import helium314.keyboard.latin.settings.isFloatingKeyboardEnabled
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Chế độ bàn phím": Thường / Một tay / Thả nổi / Trên cao. One mode at a time, shared with the toolbar buttons. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class KeyboardModeTest {
    private val allFlags = listOf(false, true).flatMap { a -> listOf(false, true).flatMap { b -> listOf(false, true).map { c -> ModeFlags(a, b, c) } } }
    private val allActions = KeyboardMode.entries.map { ModeAction.Pick(it) } +
        listOf(true, false).flatMap { listOf(ModeAction.SetOneHanded(it), ModeAction.SetFloating(it)) }

    private fun count(f: ModeFlags) = listOf(f.oneHanded, f.floating, f.top).count { it }

    private fun modeAfter(flags: ModeFlags, action: ModeAction) = KeyboardModes.resolve(KeyboardModes.transition(flags, action))

    // ---- the rules (pure) ----

    @Test fun everyActionFromEveryStateLeavesAtMostOneModeOn() {
        for (flags in allFlags) for (action in allActions) {
            val result = KeyboardModes.transition(flags, action)
            assertTrue(count(result) <= 1, "$flags + $action -> $result")
        }
    }

    @Test fun pickingAModeTurnsExactlyThatModeOn() {
        for (flags in allFlags) for (mode in KeyboardMode.entries)
            assertEquals(mode, modeAfter(flags, ModeAction.Pick(mode)))
        assertEquals(ModeFlags(), KeyboardModes.transition(ModeFlags(floating = true), ModeAction.Pick(KeyboardMode.NORMAL)))
    }

    @Test fun toolbarTogglesFollowTheSameRules() {
        // one-handed button while floating or raised leaves that mode
        assertEquals(KeyboardMode.ONE_HANDED, modeAfter(ModeFlags(floating = true), ModeAction.SetOneHanded(true)))
        assertEquals(KeyboardMode.ONE_HANDED, modeAfter(ModeFlags(top = true), ModeAction.SetOneHanded(true)))
        // floating button while one-handed or raised leaves that mode
        assertEquals(KeyboardMode.FLOATING, modeAfter(ModeFlags(oneHanded = true), ModeAction.SetFloating(true)))
        assertEquals(KeyboardMode.FLOATING, modeAfter(ModeFlags(top = true), ModeAction.SetFloating(true)))
        // turning a mode off goes back to normal, but turning off a mode that is not active changes nothing
        assertEquals(KeyboardMode.NORMAL, modeAfter(ModeFlags(oneHanded = true), ModeAction.SetOneHanded(false)))
        assertEquals(KeyboardMode.NORMAL, modeAfter(ModeFlags(floating = true), ModeAction.SetFloating(false)))
        assertEquals(KeyboardMode.FLOATING, modeAfter(ModeFlags(floating = true), ModeAction.SetOneHanded(false)))
        assertEquals(KeyboardMode.TOP, modeAfter(ModeFlags(top = true), ModeAction.SetFloating(false)))
    }

    @Test fun contradictingFlagsResolveFloatingThenTopThenOneHanded() {
        assertEquals(KeyboardMode.FLOATING, KeyboardModes.resolve(ModeFlags(oneHanded = true, floating = true, top = true)))
        assertEquals(KeyboardMode.TOP, KeyboardModes.resolve(ModeFlags(oneHanded = true, top = true)))
        assertEquals(KeyboardMode.ONE_HANDED, KeyboardModes.resolve(ModeFlags(oneHanded = true)))
        assertEquals(KeyboardMode.NORMAL, KeyboardModes.resolve(ModeFlags()))
    }

    @Test fun raisedHeightIsClamped() {
        val min = KeyboardModes.TOP_HEIGHT_MIN_DP
        val max = KeyboardModes.TOP_HEIGHT_MAX_DP
        assertEquals(min, KeyboardModes.clampTopHeightDp(-5))
        assertEquals(min, KeyboardModes.clampTopHeightDp(0))
        assertEquals(60, KeyboardModes.clampTopHeightDp(60))
        assertEquals(max, KeyboardModes.clampTopHeightDp(5000))
        // short screens (landscape) get a lower maximum: a quarter of the screen height
        assertEquals(100, KeyboardModes.clampTopHeightDp(5000, screenHeightDp = 400))
        assertEquals(min, KeyboardModes.clampTopHeightDp(5000, screenHeightDp = 60))
        assertTrue(KeyboardModes.maxTopHeightDp(400) < max)
    }

    // ---- stored prefs ----

    private fun service() = Robolectric.setupService(LatinIME::class.java)

    private fun reset(ime: LatinIME) = ime.prefs().edit { clear() }

    @Test fun oldPrefsStillLoad() {
        val ime = service()
        val prefs = ime.prefs()
        reset(ime)
        // a settings file from before this change: no raised-mode keys at all
        assertEquals(KeyboardMode.NORMAL, KeyboardModes.readMode(ime, false, false))
        // old one-handed pref (HeliBoard key format)
        val oneHandedKey = createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, findIndexOfDefaultSetting(false, false, false), 3)
        prefs.edit { putBoolean(oneHandedKey, true) }
        assertEquals(KeyboardMode.ONE_HANDED, KeyboardModes.readMode(ime, false, false))
        assertFalse(KeyboardModes.readTopEnabled(prefs, false, false))
        // old floating pref wins over a leftover one-handed pref, as it did before
        prefs.edit { putBoolean(Settings.PREF_FLOATING_ENABLED_PREFIX + ime.resources.displayMetrics.widthPixels, true) }
        assertEquals(KeyboardMode.FLOATING, KeyboardModes.readMode(ime, false, false))
        reset(ime)
    }

    @Test fun settingAndToolbarStayInSync() {
        val ime = service()
        val prefs = ime.prefs()
        reset(ime)
        fun values() = Settings.getValues()

        KeyboardModes.apply(ime, false, false, ModeAction.SetOneHanded(true)) // toolbar button
        assertEquals(KeyboardMode.ONE_HANDED, KeyboardModes.readMode(ime, false, false))
        assertTrue(Settings.readOneHandedModeEnabled(prefs, false, false, false)) // what the keyboard itself reads
        assertTrue(values().mOneHandedModeEnabled)

        KeyboardModes.apply(ime, false, false, ModeAction.SetFloating(true)) // toolbar button
        assertEquals(KeyboardMode.FLOATING, KeyboardModes.readMode(ime, false, false))
        assertTrue(isFloatingKeyboardEnabled(ime))
        assertFalse(Settings.readOneHandedModeEnabled(prefs, false, false, false))
        assertTrue(values().mIsFloatingKeyboard)
        assertFalse(values().mOneHandedModeEnabled)

        KeyboardModes.apply(ime, false, false, ModeAction.Pick(KeyboardMode.TOP)) // settings
        assertEquals(KeyboardMode.TOP, KeyboardModes.readMode(ime, false, false))
        assertFalse(isFloatingKeyboardEnabled(ime))
        assertTrue(values().mTopModeEnabled)
        assertFalse(values().mIsFloatingKeyboard)
        assertFalse(values().mOneHandedModeEnabled)

        KeyboardModes.apply(ime, false, false, ModeAction.SetOneHanded(true)) // toolbar button while raised
        assertEquals(KeyboardMode.ONE_HANDED, KeyboardModes.readMode(ime, false, false))
        assertFalse(values().mTopModeEnabled)
        assertTrue(values().mOneHandedModeEnabled)

        KeyboardModes.apply(ime, false, false, ModeAction.Pick(KeyboardMode.NORMAL)) // settings or "Về chế độ thường"
        assertEquals(KeyboardMode.NORMAL, KeyboardModes.readMode(ime, false, false))
        assertFalse(values().mOneHandedModeEnabled || values().mIsFloatingKeyboard || values().mTopModeEnabled)
        reset(ime)
    }

    @Test fun raisedHeightIsRememberedAndClamped() {
        val ime = service()
        val prefs = ime.prefs()
        reset(ime)
        assertEquals(56, KeyboardModes.readTopHeightDp(prefs, false, false)) // default
        assertEquals(80, KeyboardModes.writeTopHeightDp(prefs, false, false, 80))
        assertEquals(80, KeyboardModes.readTopHeightDp(prefs, false, false))
        assertEquals(KeyboardModes.TOP_HEIGHT_MAX_DP, KeyboardModes.writeTopHeightDp(prefs, false, false, 9999))
        assertEquals(KeyboardModes.TOP_HEIGHT_MAX_DP, KeyboardModes.readTopHeightDp(prefs, false, false))
        // portrait and landscape are remembered separately; landscape still has its own (smaller) default
        assertEquals(KeyboardModes.TOP_HEIGHT_MIN_DP, KeyboardModes.readTopHeightDp(prefs, true, false))
        // a value stored out of range (hand-edited backup) is clamped on reading
        prefs.edit { putInt("top_mode_height_dp_false_false", 1) }
        assertEquals(KeyboardModes.TOP_HEIGHT_MIN_DP, KeyboardModes.readTopHeightDp(prefs, false, false))
        reset(ime)
    }
}
