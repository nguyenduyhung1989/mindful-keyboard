// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.settings.Defaults
import java.io.File
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The built-in themes: colours that stay readable, complete definitions, names in both languages, favourites and persistence. */
class MindfulThemesTest {
    private fun luminance(color: Int) = ThemeTestColors.luminance(color)

    /**
     * The checks a theme of HeliBoard is exempt from, by theme id. HeliBoard's own colours are not ours to change, so a
     * theme that only misses one of these structural checks is still offered; every theme that misses a letter or hint
     * check is left out of the list instead (see MindfulThemes.heliBoardLeftOut and HeliBoardThemesTest).
     */
    private val exempt = mapOf(
        KeyboardTheme.THEME_BLUE_GRAY to setOf(ThemeTestColors.ACCENT_ON_BACKGROUND), // 2.9 instead of 3
        KeyboardTheme.THEME_SAND to setOf(ThemeTestColors.ACCENT_ON_BACKGROUND), // blue accent on beige, 2.2
        KeyboardTheme.THEME_BLACK to setOf(ThemeTestColors.FUNCTIONAL_VS_LETTER_KEYS), // one dark grey for all keys
    )

    /**
     * The picture and background themes show their keys with borders, so the label sits on the key and not on the
     * background; the average colour of a painting says little about the colour under one key. Their label colour is
     * tested against the key over the painting in ImageThemesTest. The strip text is still tested against the background.
     */
    private val imageThemeIds = ImageThemes.all.map { it.id }.toSet()

    private fun failing(name: String, problems: List<String>): List<String> {
        val id = name.substringBefore(" ")
        val skipped = exempt[id].orEmpty() + if (id in imageThemeIds) setOf(ThemeTestColors.TEXT_ON_BACKGROUND) else emptySet()
        return problems.filter { it !in skipped }
    }

    private fun palettes() = MindfulThemes.all.flatMap { choice ->
        listOfNotNull(choice.id to choice.palette, choice.nightPalette?.let { "${choice.id} (night)" to it })
    }

    @Test fun thereAreTheAutomaticThemeTheTwoDefaultsOurOwnAndTheColourThemesOfHeliBoard() {
        assertEquals(listOf(MindfulThemes.AUTO, KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK), MindfulThemes.all.take(3).map { it.id })
        assertEquals(8 + 12 + 14, MindfulThemes.own.size) // the original eight, twelve calm ones, fourteen from Vietnam
        assertEquals(7, MindfulThemes.heliBoard.size)
        assertEquals(3 + MindfulThemes.own.size + MindfulThemes.heliBoard.size + ImageThemes.all.size, MindfulThemes.all.size)
        assertEquals(MindfulThemes.all.size, MindfulThemes.all.map { it.id }.toSet().size)
    }

    @Test fun theOriginalEightKeepTheirIdsAndTheirOrder() {
        assertEquals(
            listOf("mk_green", "mk_sand", "mk_sky", "mk_night", "mk_lotus", "mk_tea", "mk_stone", "mk_ink"),
            MindfulThemes.own.take(8).map { it.id },
        )
    }

    @Test fun everyCategoryHasThemes() {
        val filled = MindfulThemes.all.map { it.category }.toSet()
        ThemeCategory.entries.forEach { assertTrue(it in filled, "no theme in $it") }
        assertEquals(
            listOf("DEFAULT", "LIGHT", "DARK", "VIETNAM", "COLORFUL", "BACKGROUND", "PICTURE"),
            ThemeCategory.entries.map { it.name },
        )
    }

    @Test fun tiersAndCategoriesAreAsPlanned() {
        val vietnam = MindfulThemes.all.filter { it.category == ThemeCategory.VIETNAM }
        assertEquals(14, vietnam.size)
        assertTrue(vietnam.all { it.tier == ThemeTier.PREMIUM })
        val picture = ThemeCategory.PICTURE
        val background = ThemeCategory.BACKGROUND
        assertTrue(MindfulThemes.all.filter { it.category == picture }.all { it.tier == ThemeTier.PREMIUM })
        val backgrounds = MindfulThemes.all.filter { it.category == background }
        assertEquals(BuiltinBackgrounds.FREE_COUNT, backgrounds.count { it.tier == ThemeTier.FREE })
        assertTrue(backgrounds.take(BuiltinBackgrounds.FREE_COUNT).all { it.tier == ThemeTier.FREE })
        assertTrue(backgrounds.drop(BuiltinBackgrounds.FREE_COUNT).all { it.tier == ThemeTier.PREMIUM })
        assertTrue(MindfulThemes.all.filter { it.category !in listOf(ThemeCategory.VIETNAM, picture, background) }.all { it.tier == ThemeTier.FREE })
        val calm = MindfulThemes.own.drop(8).take(12)
        assertEquals(6, calm.count { it.category == ThemeCategory.LIGHT })
        assertEquals(6, calm.count { it.category == ThemeCategory.DARK })
        assertTrue(MindfulThemes.heliBoard.all { it.category == ThemeCategory.COLORFUL })
        assertTrue(MindfulThemes.all.take(3).all { it.category == ThemeCategory.DEFAULT })
    }

    @Test fun lightThemesAreLightAndDarkThemesAreDark() {
        MindfulThemes.all.filter { it.category == ThemeCategory.LIGHT }.forEach { assertTrue(luminance(it.palette.background) > 0.5, it.id) }
        MindfulThemes.all.filter { it.category == ThemeCategory.DARK }.forEach { assertTrue(luminance(it.palette.background) < 0.2, it.id) }
    }

    @Test fun userThemesAreFree() {
        val theme = UserTheme("user_00000001", "Của tôi", ThemeBackground.Solid(0xFFE8EAED.toInt()), KeyboardTheme.STYLE_ROUNDED, true,
            0xFFFFFFFF.toInt(), 0xFF37474F.toInt())
        assertEquals(ThemeTier.FREE, UserThemes.choice(theme).tier)
    }

    @Test fun ourIdsAreEnglishAndNeverClashWithTheThemesHeliBoardHas() {
        val existing = listOf(
            KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_HOLO_WHITE, KeyboardTheme.THEME_DARK, KeyboardTheme.THEME_DARKER,
            KeyboardTheme.THEME_BLACK, KeyboardTheme.THEME_DYNAMIC, KeyboardTheme.THEME_BLUE_GRAY, KeyboardTheme.THEME_BROWN,
            KeyboardTheme.THEME_CHOCOLATE, KeyboardTheme.THEME_CLOUDY, KeyboardTheme.THEME_FOREST, KeyboardTheme.THEME_INDIGO,
            KeyboardTheme.THEME_OCEAN, KeyboardTheme.THEME_PINK, KeyboardTheme.THEME_SAND, KeyboardTheme.THEME_VIOLETTE,
        )
        MindfulThemes.own.forEach {
            assertTrue(Regex("mk_[a-z]+(_[a-z]+)*").matches(it.id), it.id)
            assertTrue(it.id !in existing, it.id)
            assertEquals(it, MindfulThemes.ownById(it.id))
        }
        assertNull(MindfulThemes.ownById(MindfulThemes.AUTO))
        assertNull(MindfulThemes.ownById(KeyboardTheme.THEME_LIGHT))
    }

    @Test fun labelsAreReadableOnEveryKeyBackground() {
        palettes().forEach { (name, p) -> assertEquals(emptyList(), failing(name, ThemeTestColors.labelProblems(p)), name) }
    }

    @Test fun hintsAndTheSpaceBarTextAreStillLegible() {
        palettes().forEach { (name, p) -> assertEquals(emptyList(), failing(name, ThemeTestColors.hintProblems(p)), name) }
    }

    @Test fun everyThemeHasAllTheColoursAndTheyCanBeTold() {
        palettes().forEach { (name, p) ->
            // only the keys over a painting are see-through (ImageThemes.PICTURE_KEY_ALPHA); everything else is opaque
            val seeThrough = if (name in imageThemeIds && name.startsWith(ImageThemes.ART_PREFIX)) setOf(p.keys, p.functionalKeys, p.spaceBar) else emptySet()
            listOf(p.accent, p.background, p.keys, p.functionalKeys, p.spaceBar, p.text, p.suggestionText, p.gesture).filter { it !in seeThrough }.forEach {
                assertEquals(0xFF, it ushr 24, "$name has a transparent colour")
            }
            assertTrue((p.hintText ushr 24) in 1..0xFF, name)
            // keys must not vanish into the background, the accent (action key, gesture trail) must stand out from it
            assertEquals(emptyList(), failing(name, ThemeTestColors.structureProblems(p)), name)
        }
    }

    @Test fun ourThemesCoverLightAndDarkAndBothKeyStyles() {
        val dark = MindfulThemes.own.count { luminance(it.palette.background) < 0.2 }
        val light = MindfulThemes.own.count { luminance(it.palette.background) > 0.5 }
        assertTrue(dark >= 10, "dark themes: $dark")
        assertTrue(light >= 10, "light themes: $light")
        for (style in listOf(KeyboardTheme.STYLE_MATERIAL, KeyboardTheme.STYLE_ROUNDED))
            for (borders in listOf(true, false))
                assertTrue(MindfulThemes.own.any { it.style == style && it.borders == borders }, "$style, borders $borders")
        assertTrue(MindfulThemes.own.all { it.style != null && it.borders != null })
        // the Vietnam themes mix light and dark too
        val vietnam = MindfulThemes.own.filter { it.category == ThemeCategory.VIETNAM }
        assertTrue(vietnam.any { luminance(it.palette.background) < 0.2 } && vietnam.any { luminance(it.palette.background) > 0.5 })
    }

    @Test fun theTwoDefaultPalettesMatchTheColoursOfTheKeyboard() {
        val colors = File("src/main/res/values/colors.xml").readText()
        fun color(name: String) = Regex("""<color name="$name">#([0-9A-Fa-f]{6,8})</color>""").find(colors)!!.groupValues[1]
            .let { if (it.length == 6) "FF$it" else it }.toLong(16).toInt()
        val light = MindfulThemes.LIGHT_PALETTE
        assertEquals(color("keyboard_background_lxx_light_border"), light.background)
        assertEquals(color("key_background_normal_lxx_light_border"), light.keys)
        assertEquals(color("key_background_functional_lxx_light_border"), light.functionalKeys)
        assertEquals(color("key_text_color_lxx_light"), light.text)
        assertEquals(color("key_hint_letter_color_lxx_light"), light.hintText)
        assertEquals(color("gesture_trail_color_lxx_light"), light.accent)
        val dark = MindfulThemes.DARK_PALETTE
        assertEquals(color("key_text_color_lxx_dark"), dark.text)
        assertEquals(color("key_hint_letter_color_lxx_dark"), dark.hintText)
        assertEquals(color("gesture_trail_color_lxx_dark"), dark.accent)
    }

    @Test fun everyThemeHasANameInEnglishAndVietnamese() {
        listOf("values", "values-vi").forEach { dir ->
            val strings = File("src/main/res/$dir/strings.xml").readText()
            val names = MindfulThemes.all.map { if (it.id == MindfulThemes.AUTO) "theme_name_auto" else "theme_name_${it.id}" } +
                listOf("theme", "my_themes_title", "theme_applied", "theme_create", "theme_more", "theme_favorite_add", "theme_favorite_remove") +
                ThemeCategory.entries.map { resourceName(it) } + listOf("theme_section_favorites", "theme_section_mine")
            names.forEach { assertTrue(Regex("""<string name="$it"[ >]""").containsMatchIn(strings), "$dir lacks $it") }
        }
        // the Vietnamese names are our own: they differ from the English ones
        val en = File("src/main/res/values/strings.xml").readText()
        val vi = File("src/main/res/values-vi/strings.xml").readText()
        MindfulThemes.own.forEach {
            fun text(s: String) = Regex("""<string name="theme_name_${it.id}"[^>]*>([^<]*)</string>""").find(s)!!.groupValues[1]
            assertNotEquals(text(en), text(vi), it.id)
            assertTrue(text(en).isNotBlank() && text(vi).isNotBlank(), it.id)
        }
    }

    private fun resourceName(category: ThemeCategory) = "theme_section_" + when (category) {
        ThemeCategory.DEFAULT -> "default"
        ThemeCategory.LIGHT -> "light"
        ThemeCategory.DARK -> "dark"
        ThemeCategory.VIETNAM -> "vietnam"
        ThemeCategory.COLORFUL -> "colorful"
        ThemeCategory.BACKGROUND -> "background"
        ThemeCategory.PICTURE -> "picture"
    }

    @Test fun displayNamesAreUniqueInEachLanguage() {
        listOf("values", "values-vi").forEach { dir ->
            val strings = File("src/main/res/$dir/strings.xml").readText()
            val names = MindfulThemes.all.map {
                val resource = if (it.id == MindfulThemes.AUTO) "theme_name_auto" else "theme_name_${it.id}"
                it.id to Regex("""<string name="$resource"[^>]*>([^<]*)</string>""").find(strings)!!.groupValues[1].trim()
            }
            names.groupBy({ it.second }, { it.first }).forEach { (name, ids) -> assertEquals(1, ids.size, "$dir: \"$name\" is the name of $ids") }
        }
    }

    @Test fun theSectionHeadingsAreInTheOrderTheSectionsAppearInBothLanguages() {
        val expectedVi = listOf("Mặc định", "Sáng dịu", "Tối dịu", "Việt Nam", "Nhiều màu", "Nền", "Tranh ảnh")
        val vi = File("src/main/res/values-vi/strings.xml").readText()
        val headings = ThemeCategory.entries.map { Regex("""<string name="${resourceName(it)}"[^>]*>([^<]*)</string>""").find(vi)!!.groupValues[1] }
        assertEquals(expectedVi, headings)
        assertEquals("Yêu thích", Regex("""<string name="theme_section_favorites">([^<]*)""").find(vi)!!.groupValues[1])
        assertEquals("Của tôi", Regex("""<string name="theme_section_mine">([^<]*)""").find(vi)!!.groupValues[1])
    }

    // favourites

    @Test fun favouritesSortFirstAndKeepTheirOrderOtherwise() {
        val sorted = ThemeSelection.sorted(MindfulThemes.all, listOf("mk_ink", "mk_green"))
        assertEquals(listOf("mk_green", "mk_ink"), sorted.take(2).map { it.id })
        assertEquals(MindfulThemes.all.map { it.id }.filter { it != "mk_green" && it != "mk_ink" }, sorted.drop(2).map { it.id })
        assertEquals(MindfulThemes.all, ThemeSelection.sorted(MindfulThemes.all, emptyList()))
    }

    @Test fun starringTwiceRemovesTheStar() {
        var fav = emptyList<String>()
        fav = ThemeSelection.toggleFavorite(fav, "mk_sky")
        fav = ThemeSelection.toggleFavorite(fav, "mk_tea")
        assertEquals(listOf("mk_sky", "mk_tea"), fav)
        fav = ThemeSelection.toggleFavorite(fav, "mk_sky")
        assertEquals(listOf("mk_tea"), fav)
    }

    @Test fun favouritesSurviveBeingStoredAndRead() {
        val fav = listOf("mk_lotus", "dark", "auto")
        assertEquals(fav, ThemeSelection.decodeFavorites(ThemeSelection.encodeFavorites(fav)))
        assertEquals(emptyList(), ThemeSelection.decodeFavorites(null))
        assertEquals(emptyList(), ThemeSelection.decodeFavorites(""))
        assertEquals(listOf("a", "b"), ThemeSelection.decodeFavorites(" a,,b , a"))
    }

    // applying and finding the chosen theme again

    @Test fun everyChoiceIsFoundAgainFromWhatItWrites() {
        MindfulThemes.all.forEach {
            val c = ThemeSelection.changesFor(it)
            val dayNight = c.dayNight ?: false
            assertEquals(it.id, ThemeSelection.selectedId(c.colors, c.colorsNight, dayNight), it.id)
        }
    }

    @Test fun aFixedThemeIsWrittenForDayAndNightAndLeavesTheDayNightSwitchAlone() {
        val c = ThemeSelection.changesFor(MindfulThemes.ownById("mk_night")!!)
        assertEquals("mk_night", c.colors)
        assertEquals("mk_night", c.colorsNight)
        assertNull(c.dayNight)
        // chosen whatever the day / night switch says
        assertEquals("mk_night", ThemeSelection.selectedId(c.colors, c.colorsNight, true))
        assertEquals("mk_night", ThemeSelection.selectedId(c.colors, c.colorsNight, false))
    }

    @Test fun theAutomaticThemeFollowsTheSystemWithTheTwoDefaults() {
        val c = ThemeSelection.changesFor(MindfulThemes.byId(MindfulThemes.AUTO)!!)
        assertEquals(KeyboardTheme.THEME_LIGHT, c.colors)
        assertEquals(KeyboardTheme.THEME_DARK, c.colorsNight)
        assertEquals(true, c.dayNight)
        // with the day / night switch off the keyboard stays light, which is a different choice
        assertNull(ThemeSelection.selectedId(c.colors, c.colorsNight, false))
    }

    @Test fun colourThemesFromElsewhereAreNotShownAsChosen() {
        assertNull(ThemeSelection.selectedId("my own colours", "my own colours", true))
        assertNull(ThemeSelection.selectedId("mk_green", "mk_night", false))
        // the colour themes of HeliBoard that are offered in the list are recognised; the ones left out are not
        assertEquals("pink", ThemeSelection.selectedId("pink", "pink", false))
        MindfulThemes.heliBoardLeftOut.forEach { assertNull(ThemeSelection.selectedId(it, it, false), it) }
        assertNull(ThemeSelection.selectedId("holo_white", "holo_white", false))
        assertNull(ThemeSelection.selectedId("dynamic", "dynamic", false))
        assertNull(ThemeSelection.selectedId(MindfulThemes.AUTO, MindfulThemes.AUTO, false))
    }

    @Test fun everyBuiltInThemeSetsKeyStyleAndBorders() {
        (MindfulThemes.own + MindfulThemes.heliBoard).forEach {
            val c = ThemeSelection.changesFor(it)
            assertEquals(it.style, c.style)
            assertEquals(it.borders, c.borders)
            assertTrue(c.style != null && c.borders != null, it.id)
        }
        // HeliBoard's colour themes bring the fresh-install look like the defaults
        MindfulThemes.heliBoard.forEach {
            assertEquals(Defaults.PREF_THEME_STYLE, it.style, it.id)
            assertEquals(Defaults.PREF_THEME_KEY_BORDERS, it.borders, it.id)
        }
        // the defaults bring back the look of a fresh install (rounded keys with a frame), whatever theme came before
        listOf(MindfulThemes.AUTO, KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK).forEach {
            val c = ThemeSelection.changesFor(MindfulThemes.byId(it)!!)
            assertEquals(Defaults.PREF_THEME_STYLE, c.style)
            assertEquals(Defaults.PREF_THEME_KEY_BORDERS, c.borders)
        }
    }

    @Test fun freshInstallHasRoundedKeysWithAFrame() {
        assertEquals(KeyboardTheme.STYLE_ROUNDED, Defaults.PREF_THEME_STYLE)
        assertTrue(Defaults.PREF_THEME_KEY_BORDERS)
    }
}
