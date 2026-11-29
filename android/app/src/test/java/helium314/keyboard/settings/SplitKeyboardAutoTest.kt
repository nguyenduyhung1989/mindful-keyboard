// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Split keyboard "Tự động theo kích thước màn hình" (Laban Key's default): split on tablet-sized screens only. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class SplitKeyboardAutoTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()
    private val manualKeys = listOf(
        Settings.PREF_ENABLE_SPLIT_KEYBOARD, Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE,
        Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED_LANDSCAPE,
    )

    @Before fun clean() {
        ctx.prefs().edit { remove(Settings.PREF_SPLIT_KEYBOARD_AUTO); manualKeys.forEach { remove(it) } }
    }

    private fun split(landscape: Boolean) = Settings.readSplitKeyboardEnabled(ctx.prefs(), landscape, false)

    @Test fun automaticIsTheDefault() {
        assertTrue(Defaults.PREF_SPLIT_KEYBOARD_AUTO)
    }

    @Test fun tabletSizedScreensSplitPhonesDoNot() {
        assertFalse(Settings.splitAutomatically(360)) // the owner's phone
        assertFalse(Settings.splitAutomatically(599))
        assertTrue(Settings.splitAutomatically(600)) // small tablet, unfolded foldable
        assertTrue(Settings.splitAutomatically(800))
    }

    @Test @Config(qualifiers = "sw360dp")
    fun automaticKeepsAPhoneWholeInBothOrientations() {
        assertFalse(split(false))
        assertFalse(split(true))
    }

    @Test @Config(qualifiers = "sw800dp")
    fun automaticSplitsATabletInBothOrientations() {
        assertTrue(split(false))
        assertTrue(split(true))
    }

    @Test @Config(qualifiers = "sw800dp")
    fun automaticIgnoresTheManualSwitches() {
        ctx.prefs().edit { manualKeys.forEach { putBoolean(it, false) } }
        assertTrue(split(false))
    }

    @Test @Config(qualifiers = "sw360dp")
    fun manualModeUsesTheSwitchOfEachScreen() {
        ctx.prefs().edit { putBoolean(Settings.PREF_SPLIT_KEYBOARD_AUTO, false); putBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_LANDSCAPE, true) }
        assertFalse(split(false))
        assertTrue(split(true))
    }

    @Test @Config(qualifiers = "sw800dp")
    fun theToolbarKeyEndsAutomaticAndKeepsTheOtherScreensAsTheyWere() {
        // on a tablet everything was split automatically; the user un-splits landscape with the toolbar key
        Settings.getInstance().writeSplitKeyboardEnabled(false, true, false)
        assertFalse(ctx.prefs().getBoolean(Settings.PREF_SPLIT_KEYBOARD_AUTO, true))
        assertFalse(split(true))
        assertTrue(split(false)) // portrait stays split, as it was a moment ago
        assertEquals(true, ctx.prefs().getBoolean(Settings.PREF_ENABLE_SPLIT_KEYBOARD_FOLDED, false))
    }

    @Test @Config(qualifiers = "sw360dp")
    fun theToolbarKeyOnAPhoneSplitsOnlyThisScreen() {
        Settings.getInstance().writeSplitKeyboardEnabled(true, true, false)
        assertTrue(split(true))
        assertFalse(split(false))
    }
}
