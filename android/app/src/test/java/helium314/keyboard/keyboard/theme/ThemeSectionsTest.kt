// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How the theme grid is grouped into sections, and who may apply which theme. */
class ThemeSectionsTest {
    private fun userChoice(id: String, name: String = "Của tôi") = UserThemes.choice(
        UserTheme(id, name, ThemeBackground.Solid(0xFFE8EAED.toInt()), KeyboardTheme.STYLE_ROUNDED, true, 0xFFFFFFFF.toInt(), 0xFF37474F.toInt())
    )

    private val users = listOf(userChoice("user_00000002"), userChoice("user_00000001"))
    private val all = users + MindfulThemes.all

    private fun ids(section: ThemeSection) = section.choices.map { it.id }

    // sections

    @Test fun withoutFavouritesTheSectionsAreMineThenTheCategoriesInOrder() {
        val sections = ThemeSections.build(all, emptyList())
        assertEquals(listOf(ThemeSectionKind.MINE) + List(5) { ThemeSectionKind.CATEGORY }, sections.map { it.kind })
        assertEquals(
            listOf(null, ThemeCategory.DEFAULT, ThemeCategory.LIGHT, ThemeCategory.DARK, ThemeCategory.VIETNAM, ThemeCategory.COLORFUL),
            sections.map { it.category },
        )
        assertEquals(listOf("user_00000002", "user_00000001"), ids(sections.first()))
    }

    @Test fun favouritesComeFirstAndAFavouriteIsShownOnlyThere() {
        val favourites = listOf("mk_ink", "user_00000001", "pink")
        val sections = ThemeSections.build(all, favourites)
        assertEquals(ThemeSectionKind.FAVORITES, sections[0].kind)
        // in the order of the list, not of the starring
        assertEquals(listOf("user_00000001", "mk_ink", "pink"), ids(sections[0]))
        assertEquals(ThemeSectionKind.MINE, sections[1].kind)
        assertEquals(listOf("user_00000002"), ids(sections[1]))
        val shownIds = sections.flatMap { s -> ids(s) }
        assertEquals(all.map { it.id }.sorted(), shownIds.sorted()) // every theme exactly once
        assertEquals(shownIds.size, shownIds.toSet().size)
        favourites.forEach { fav -> assertEquals(1, sections.count { fav in ids(it) }, fav) }
    }

    @Test fun emptySectionsAreNotShown() {
        val sections = ThemeSections.build(MindfulThemes.all, emptyList())
        assertTrue(sections.all { it.choices.isNotEmpty() })
        assertTrue(sections.none { it.kind == ThemeSectionKind.FAVORITES || it.kind == ThemeSectionKind.MINE })
        assertTrue(sections.none { it.category == ThemeCategory.BACKGROUND || it.category == ThemeCategory.PICTURE })
        // a favourites section that would be empty (nothing of it exists) is not shown either
        assertTrue(ThemeSections.build(MindfulThemes.all, listOf("gone")).none { it.kind == ThemeSectionKind.FAVORITES })
        // when every theme of a category is a favourite, the category section disappears
        val colorful = MindfulThemes.all.filter { it.category == ThemeCategory.COLORFUL }.map { it.id }
        assertTrue(ThemeSections.build(MindfulThemes.all, colorful).none { it.category == ThemeCategory.COLORFUL })
    }

    @Test fun aCategoryThatAPackageLaterFillsShowsUpInItsPlace() {
        val picture = MindfulThemes.all.first().copy(id = "mk_test_picture", category = ThemeCategory.PICTURE)
        val background = MindfulThemes.all.first().copy(id = "mk_test_background", category = ThemeCategory.BACKGROUND)
        val sections = ThemeSections.build(MindfulThemes.all + picture + background, emptyList())
        assertEquals(listOf(ThemeCategory.COLORFUL, ThemeCategory.BACKGROUND, ThemeCategory.PICTURE), sections.map { it.category }.takeLast(3))
    }

    @Test fun insideASectionTheThemesKeepTheirOrder() {
        val sections = ThemeSections.build(all, listOf("mk_green"))
        val light = sections.first { it.category == ThemeCategory.LIGHT }
        assertEquals(MindfulThemes.all.filter { it.category == ThemeCategory.LIGHT && it.id != "mk_green" }.map { it.id }, ids(light))
    }

    @Test fun aUserThemeNeverLandsInACategorySection() {
        ThemeSections.build(all, emptyList()).filter { it.kind == ThemeSectionKind.CATEGORY }.forEach { section ->
            assertTrue(section.choices.none { it.userTheme != null }, "${section.category}")
        }
    }

    @Test fun everySectionHasAHeadingText() {
        ThemeSections.build(all, listOf("mk_ink")).forEach { assertTrue(it.titleRes != 0) }
        assertEquals(ThemeSections.build(all, listOf("mk_ink")).map { it.titleRes }.size, ThemeSections.build(all, listOf("mk_ink")).map { it.titleRes }.toSet().size)
    }

    // the shorter list on the keyboard

    @Test fun theKeyboardShowsFavouritesFirstThenOwnThemesAndTheCalmOnes() {
        val shown = ThemeSections.forKeyboard(all, listOf("mk_saigon_night"))
        assertEquals("mk_saigon_night", shown.first().id) // a favourite from any section
        assertTrue(users.all { u -> shown.any { it.id == u.id } })
        assertTrue(shown.drop(1).all { it.userTheme != null || it.category in listOf(ThemeCategory.DEFAULT, ThemeCategory.LIGHT, ThemeCategory.DARK) })
        assertFalse(shown.any { it.id == "mk_hoi_an" })
        assertTrue(shown.size < all.size)
    }

    // who may apply which theme

    private val free = MindfulThemes.all.first { it.tier == ThemeTier.FREE }
    private val premium = MindfulThemes.all.first { it.tier == ThemeTier.PREMIUM }

    @Test fun theSwitchIsOffForNow() {
        assertFalse(ThemeAccess.PAYWALL_ENABLED)
    }

    @Test fun withThePaywallOffEveryBuiltInThemeCanBeApplied() {
        MindfulThemes.all.forEach {
            assertTrue(ThemeAccess.canApply(it, owned = false), it.id)
            assertTrue(ThemeAccess.canApply(it, owned = false, paywallEnabled = false), it.id)
        }
        users.forEach { assertTrue(ThemeAccess.canApply(it, owned = false)) }
    }

    @Test fun withThePaywallOnPremiumNeedsOwningAndFreeIsAlwaysAllowed() {
        assertFalse(ThemeAccess.canApply(premium, owned = false, paywallEnabled = true))
        assertTrue(ThemeAccess.canApply(premium, owned = true, paywallEnabled = true))
        assertTrue(ThemeAccess.canApply(free, owned = false, paywallEnabled = true))
        assertTrue(ThemeAccess.canApply(free, owned = true, paywallEnabled = true))
        users.forEach { assertTrue(ThemeAccess.canApply(it, owned = false, paywallEnabled = true)) }
        MindfulThemes.all.forEach {
            assertEquals(it.tier == ThemeTier.FREE, ThemeAccess.canApply(it, owned = false, paywallEnabled = true), it.id)
        }
    }
}
