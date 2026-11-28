// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs

/** Reads and writes the chosen theme and the favourite themes in the app's own preferences. Nothing is sent anywhere. */
object ThemeStore {
    fun selectedId(context: Context): String? {
        val prefs = context.prefs()
        return ThemeSelection.selectedId(
            prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS)!!,
            prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT)!!,
            prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT),
        )
    }

    fun favorites(context: Context): List<String> =
        ThemeSelection.decodeFavorites(context.prefs().getString(Settings.PREF_FAVORITE_THEMES, Defaults.PREF_FAVORITE_THEMES))

    /** Toggles the star of [id] and returns the new favourites. */
    fun toggleFavorite(context: Context, id: String): List<String> {
        val new = ThemeSelection.toggleFavorite(favorites(context), id)
        context.prefs().edit { putString(Settings.PREF_FAVORITE_THEMES, ThemeSelection.encodeFavorites(new)) }
        return new
    }

    /** All themes, favourites first. */
    fun sortedChoices(context: Context): List<ThemeChoice> = ThemeSelection.sorted(MindfulThemes.all, favorites(context))

    /** Writes the preferences of [choice] and redraws the keyboard (the background image the user picked is not touched). */
    fun apply(context: Context, choice: ThemeChoice) {
        val changes = ThemeSelection.changesFor(choice)
        context.prefs().edit {
            putString(Settings.PREF_THEME_COLORS, changes.colors)
            putString(Settings.PREF_THEME_COLORS_NIGHT, changes.colorsNight)
            changes.dayNight?.let { putBoolean(Settings.PREF_THEME_DAY_NIGHT, it) }
            changes.style?.let { putString(Settings.PREF_THEME_STYLE, it) }
            changes.borders?.let { putBoolean(Settings.PREF_THEME_KEY_BORDERS, it) }
        }
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
    }
}
