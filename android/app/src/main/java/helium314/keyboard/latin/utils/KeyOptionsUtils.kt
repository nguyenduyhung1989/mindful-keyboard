// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.content.SharedPreferences
import helium314.keyboard.latin.settings.Settings
import java.util.Locale

/** What long pressing the space bar does ("Nhấn giữ phím cách"). */
enum class SpaceLongPressAction(val pref: String) {
    MOVE_CURSOR("cursor"), KEYBOARD_PICKER("picker");

    companion object {
        fun fromPref(value: String?): SpaceLongPressAction = entries.firstOrNull { it.pref == value } ?: MOVE_CURSOR

        /** Action to use, given the new preference and the boolean preference of older versions (null if never set). */
        fun resolve(actionPref: String?, legacyLongPressForPicker: Boolean?): SpaceLongPressAction {
            if (actionPref != null) return fromPref(actionPref)
            return if (legacyLongPressForPicker == true) KEYBOARD_PICKER else MOVE_CURSOR
        }

        /** Action from the preferences, taking the boolean preference of older versions into account. */
        @JvmStatic
        fun read(prefs: SharedPreferences): SpaceLongPressAction = resolve(
            prefs.getString(Settings.PREF_SPACE_LONG_PRESS, null),
            if (prefs.contains(Settings.PREF_SPACE_TO_CHANGE_LANG)) prefs.getBoolean(Settings.PREF_SPACE_TO_CHANGE_LANG, false) else null
        )
    }
}

/** Where the row with arrow and Home / End keys is shown ("Hàng phím điều hướng"). */
enum class NavigationRowMode(val pref: String) {
    HIDDEN("hidden"), TOP("top"), BOTTOM("bottom");

    companion object {
        fun fromPref(value: String?): NavigationRowMode = entries.firstOrNull { it.pref == value } ?: HIDDEN
    }
}

/**
 * Extra keys that are part of the keyboard layout (and so of the keyboard cache key): the hide-keyboard and the
 * language-code keys next to the space bar, and the navigation row.
 */
data class ExtraKeysConfig(
    val hideKeyboardKey: Boolean = false,
    val languageCodeKey: Boolean = false,
    val navigationRow: NavigationRowMode = NavigationRowMode.HIDDEN,
)

/** Text of the language switch key next to the space bar, e.g. "VI" or "EN". */
fun languageCodeLabel(locale: Locale): String =
    locale.language.ifEmpty { locale.toString() }.uppercase(Locale.ROOT)
