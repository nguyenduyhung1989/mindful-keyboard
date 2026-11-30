// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import androidx.annotation.StringRes
import helium314.keyboard.latin.R

/**
 * The sections of the theme list, declared in the order they are shown ([BACKGROUND] and [PICTURE] hold the themes of
 * [ImageThemes]); empty sections are not shown. A theme the user made has no category of its own: it gets [DEFAULT] and is
 * recognised by [ThemeChoice.isUserMade], so [ThemeSections] never puts it in a category section.
 */
enum class ThemeCategory(@StringRes val titleRes: Int) {
    DEFAULT(R.string.theme_section_default),
    LIGHT(R.string.theme_section_light),
    DARK(R.string.theme_section_dark),
    VIETNAM(R.string.theme_section_vietnam),
    COLORFUL(R.string.theme_section_colorful),
    BACKGROUND(R.string.theme_section_background),
    PICTURE(R.string.theme_section_picture),
}

/** What a [ThemeSection] holds: the favourites, the themes the user made, or one built-in category. */
enum class ThemeSectionKind { FAVORITES, MINE, CATEGORY }

class ThemeSection(val kind: ThemeSectionKind, val category: ThemeCategory?, val choices: List<ThemeChoice>) {
    @get:StringRes val titleRes: Int
        get() = when (kind) {
            ThemeSectionKind.FAVORITES -> R.string.theme_section_favorites
            ThemeSectionKind.MINE -> R.string.theme_section_mine
            ThemeSectionKind.CATEGORY -> category!!.titleRes
        }
}

/** Pure rules that turn the list of themes and the favourites into the sections of the grid. */
object ThemeSections {
    /**
     * Favourites first, then the themes the user made, then the built-in categories in the order of [ThemeCategory].
     * A favourite is shown in the favourites section only. Empty sections are left out; inside a section the themes keep
     * the order of [choices].
     */
    fun build(choices: List<ThemeChoice>, favorites: Collection<String>): List<ThemeSection> {
        val (fav, rest) = choices.partition { it.id in favorites }
        val (mine, builtIn) = rest.partition { it.isUserMade } // MindfulKey: a built-in picture theme also has a userTheme
        val sections = mutableListOf<ThemeSection>()
        if (fav.isNotEmpty()) sections += ThemeSection(ThemeSectionKind.FAVORITES, null, fav)
        if (mine.isNotEmpty()) sections += ThemeSection(ThemeSectionKind.MINE, null, mine)
        val byCategory = builtIn.groupBy { it.category }
        for (category in ThemeCategory.entries) {
            val inCategory = byCategory[category].orEmpty()
            if (inCategory.isNotEmpty()) sections += ThemeSection(ThemeSectionKind.CATEGORY, category, inCategory)
        }
        return sections
    }

    /**
     * The shorter list on the keyboard itself: favourites, then the themes the user made, then the default and the calm
     * light and dark themes. Everything else is one tap away behind "More themes".
     */
    fun forKeyboard(choices: List<ThemeChoice>, favorites: Collection<String>): List<ThemeChoice> {
        val shown = setOf(ThemeCategory.DEFAULT, ThemeCategory.LIGHT, ThemeCategory.DARK)
        return ThemeSelection.sorted(choices.filter { it.id in favorites || it.isUserMade || it.category in shown }, favorites)
    }
}
