// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/** A fresh install enables Vietnamese (first) and English (US), whatever the system language is. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class LabanDefaultsTest {
    @Test fun freshInstallEnablesVietnameseThenEnglish() {
        val latinIME = Robolectric.setupService(LatinIME::class.java)
        // SubtypeSettings is a process-wide object: other Robolectric tests in the same JVM call init() again,
        // which appends to the list, so reload it from the (default) preference before checking.
        // Other tests may also leave enabled subtypes in the shared preferences; a fresh install has none.
        latinIME.prefs().edit().remove(Settings.PREF_ENABLED_SUBTYPES).apply()
        SubtypeSettings.reloadEnabledSubtypes(latinIME)
        val enabled = SubtypeSettings.getEnabledSubtypes()
        assertEquals(listOf("vi", "en-US"), enabled.map { it.locale().toLanguageTag() })
    }
}
