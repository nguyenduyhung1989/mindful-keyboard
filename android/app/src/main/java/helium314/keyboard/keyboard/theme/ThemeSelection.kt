// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.internal.TouchEffects
import helium314.keyboard.latin.utils.KeySounds

/** The preferences a theme choice writes. A null value leaves that preference as the user set it. */
data class ThemePrefChanges(
    val colors: String,
    val colorsNight: String,
    val dayNight: Boolean?,
    val style: String?,
    val borders: Boolean?,
    val sound: String? = null,
    val effect: String? = null,
)

/** Pure rules for applying a theme choice, finding the chosen one again, sorting by favourites and storing the favourites. */
object ThemeSelection {
    private const val SEPARATOR = ","

    /**
     * What to write so [choice] is shown. A fixed theme is written for day and night, so it stays whatever the
     * system mode is. The automatic theme uses the light default by day and the dark default at night.
     */
    fun changesFor(choice: ThemeChoice): ThemePrefChanges =
        if (choice.id == MindfulThemes.AUTO)
            ThemePrefChanges(KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK, true, choice.style, choice.borders)
        else
            ThemePrefChanges(
                choice.id, choice.id, null, choice.style, choice.borders,
                // only a theme of the user can bring a sound and an effect; built-in themes leave the user's choice alone
                sound = choice.userTheme?.sound?.let(KeySounds::resolve),
                effect = choice.userTheme?.effect?.let(TouchEffects::resolve),
            )

    /** The id of the choice (a built-in one or, by [isUserTheme], one the user made) that the stored preferences show, or null if they hold something else (e.g. the user's own colours). */
    fun selectedId(colors: String, colorsNight: String, dayNight: Boolean, isUserTheme: (String) -> Boolean = { false }): String? = when {
        dayNight && colors == KeyboardTheme.THEME_LIGHT && colorsNight == KeyboardTheme.THEME_DARK -> MindfulThemes.AUTO
        colors == colorsNight -> colors.takeIf { it != MindfulThemes.AUTO && (MindfulThemes.byId(it) != null || isUserTheme(it)) }
        else -> null
    }

    fun decodeFavorites(stored: String?): List<String> =
        stored.orEmpty().split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun encodeFavorites(favorites: List<String>): String = favorites.distinct().joinToString(SEPARATOR)

    /** Adds [id] to the favourites if it is not one yet, removes it otherwise. */
    fun toggleFavorite(favorites: List<String>, id: String): List<String> =
        if (id in favorites) favorites - id else favorites + id

    /** Favourites first, everything else after, each group in its original order. */
    fun sorted(choices: List<ThemeChoice>, favorites: Collection<String>): List<ThemeChoice> {
        val (fav, other) = choices.partition { it.id in favorites }
        return fav + other
    }
}
