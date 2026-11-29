// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.core.content.edit
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The language key cycles only MindfulKey's own languages, even if an older version stored "switch keyboards too". */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class LanguageKeyTest {
    @Test fun languageKeyNeverLeavesThisKeyboard() {
        val ime = Robolectric.setupService(LatinIME::class.java)
        for (stored in listOf("both", "input_method", "internal")) {
            ime.prefs().edit { putString(Settings.PREF_LANGUAGE_SWITCH_KEY, stored) }
            Settings.getInstance().loadSettings(ime, Settings.getValues().mLocale, Settings.getValues().mInputAttributes)
            assertFalse(Settings.getValues().mLanguageSwitchKeyToOtherImes, "stored: $stored")
            assertTrue(Settings.getValues().mLanguageSwitchKeyToOtherSubtypes, "stored: $stored")
        }
        ime.prefs().edit { remove(Settings.PREF_LANGUAGE_SWITCH_KEY) }
    }

    /** A fresh install shows the language key (it still hides itself when only one language is turned on). */
    @Test fun languageKeyIsShownByDefault() {
        assertTrue(Defaults.PREF_SHOW_LANGUAGE_SWITCH_KEY)
    }
}
