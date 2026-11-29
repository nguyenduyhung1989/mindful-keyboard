// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MindfulSettingsTest {
    @Test fun defaultsAreAllOnWithAFourHourCheckIn() {
        assertTrue(Defaults.PREF_MINDFUL_ENABLED && Defaults.PREF_MINDFUL_NUDGES && Defaults.PREF_MINDFUL_SEND_PAUSE && Defaults.PREF_MINDFUL_JOURNAL)
        assertEquals(4, Defaults.PREF_MINDFUL_CHECK_IN_HOURS)
        assertEquals(0L, Defaults.PREF_MINDFUL_LAST_CHECK_IN)
    }

    @Test fun keysAreTheDocumentedOnes() {
        assertEquals(
            listOf("mindful_enabled", "mindful_nudges", "mindful_send_pause", "mindful_check_in_hours", "mindful_journal", "mindful_last_check_in"),
            listOf(
                Settings.PREF_MINDFUL_ENABLED, Settings.PREF_MINDFUL_NUDGES, Settings.PREF_MINDFUL_SEND_PAUSE,
                Settings.PREF_MINDFUL_CHECK_IN_HOURS, Settings.PREF_MINDFUL_JOURNAL, Settings.PREF_MINDFUL_LAST_CHECK_IN,
            )
        )
    }

    @Test fun onlyTheOfferedCheckInChoicesAreAccepted() {
        assertEquals(listOf(0, 2, 4, 24), MindfulSettings.CHECK_IN_HOURS_CHOICES)
        for (h in MindfulSettings.CHECK_IN_HOURS_CHOICES) assertEquals(h, MindfulSettings.sanitizeCheckInHours(h))
        for (h in listOf(-1, 1, 3, 5, 12, 48, 1000)) assertEquals(4, MindfulSettings.sanitizeCheckInHours(h))
    }
}
