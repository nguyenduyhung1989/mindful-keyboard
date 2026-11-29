// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.content.SharedPreferences
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings

/**
 * The user's choices for the mindfulness layer ("Chánh niệm" in the settings), read once from the preferences.
 * Read it again (cheap) whenever a text field starts; do not keep an old copy for long, the user can change it any time.
 *
 * [enabled] is the master switch: when it is off, nothing else here does anything.
 * [checkInHours] is 0 (never ask), 2, 4 or 24.
 */
data class MindfulSettings(
    val enabled: Boolean,
    val nudges: Boolean,
    val sendPause: Boolean,
    val checkInHours: Int,
    val journal: Boolean,
) {
    companion object {
        /** The choices of "Hỏi thăm tâm trạng", in the order the screen shows them. */
        val CHECK_IN_HOURS_CHOICES: List<Int> = listOf(0, 2, 4, 24)

        /** Anything that is not one of [CHECK_IN_HOURS_CHOICES] (a hand-edited backup, an old value) becomes the default. */
        fun sanitizeCheckInHours(hours: Int): Int =
            if (hours in CHECK_IN_HOURS_CHOICES) hours else Defaults.PREF_MINDFUL_CHECK_IN_HOURS

        @JvmStatic
        fun from(prefs: SharedPreferences) = MindfulSettings(
            enabled = prefs.getBoolean(Settings.PREF_MINDFUL_ENABLED, Defaults.PREF_MINDFUL_ENABLED),
            nudges = prefs.getBoolean(Settings.PREF_MINDFUL_NUDGES, Defaults.PREF_MINDFUL_NUDGES),
            sendPause = prefs.getBoolean(Settings.PREF_MINDFUL_SEND_PAUSE, Defaults.PREF_MINDFUL_SEND_PAUSE),
            checkInHours = sanitizeCheckInHours(readHours(prefs)),
            journal = prefs.getBoolean(Settings.PREF_MINDFUL_JOURNAL, Defaults.PREF_MINDFUL_JOURNAL),
        )

        private fun readHours(prefs: SharedPreferences): Int = try {
            prefs.getInt(Settings.PREF_MINDFUL_CHECK_IN_HOURS, Defaults.PREF_MINDFUL_CHECK_IN_HOURS)
        } catch (_: ClassCastException) {
            Defaults.PREF_MINDFUL_CHECK_IN_HOURS // stored as something else: ignore it
        }

        /** When the user last answered the check-in question or skipped it with "×"; 0 = never. Feed it to [MindfulPolicy.shouldCheckIn]. */
        @JvmStatic
        fun lastCheckInMillis(prefs: SharedPreferences): Long = try {
            prefs.getLong(Settings.PREF_MINDFUL_LAST_CHECK_IN, Defaults.PREF_MINDFUL_LAST_CHECK_IN)
        } catch (_: ClassCastException) {
            Defaults.PREF_MINDFUL_LAST_CHECK_IN
        }

        /** Call when the user answers the check-in question or skips it with "×" (a skip counts, so the question waits a full interval). */
        @JvmStatic
        fun markCheckIn(prefs: SharedPreferences, nowMillis: Long) {
            prefs.edit { putLong(Settings.PREF_MINDFUL_LAST_CHECK_IN, nowMillis) }
        }
    }
}
