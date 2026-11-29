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
    private fun channel(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Int) =
        0.2126 * channel((color shr 16) and 0xFF) + 0.7152 * channel((color shr 8) and 0xFF) + 0.0722 * channel(color and 0xFF)

    private fun contrast(a: Int, b: Int): Double {
        val (x, y) = luminance(a) to luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /** [foreground] drawn on the opaque [background], as the keyboard does with the hint colours that have an alpha. */
    private fun blend(foreground: Int, background: Int): Int {
        val a = (foreground ushr 24) / 255.0
        fun mix(shift: Int) = (((foreground shr shift) and 0xFF) * a + ((background shr shift) and 0xFF) * (1 - a)).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun palettes() = MindfulThemes.all.flatMap { choice ->
        listOfNotNull(choice.id to choice.palette, choice.nightPalette?.let { "${choice.id} (night)" to it })
    }

    @Test fun thereAreTheAutomaticThemeTheTwoDefaultsAndEightOfOurOwn() {
        assertEquals(listOf(MindfulThemes.AUTO, KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK), MindfulThemes.all.take(3).map { it.id })
        assertEquals(8, MindfulThemes.own.size)
        assertEquals(MindfulThemes.all.size, MindfulThemes.all.map { it.id }.toSet().size)
    }

    @Test fun ourIdsAreEnglishAndNeverClashWithTheThemesHeliBoardHas() {
        val existing = listOf(
            KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_HOLO_WHITE, KeyboardTheme.THEME_DARK, KeyboardTheme.THEME_DARKER,
            KeyboardTheme.THEME_BLACK, KeyboardTheme.THEME_DYNAMIC, KeyboardTheme.THEME_BLUE_GRAY, KeyboardTheme.THEME_BROWN,
            KeyboardTheme.THEME_CHOCOLATE, KeyboardTheme.THEME_CLOUDY, KeyboardTheme.THEME_FOREST, KeyboardTheme.THEME_INDIGO,
            KeyboardTheme.THEME_OCEAN, KeyboardTheme.THEME_PINK, KeyboardTheme.THEME_SAND, KeyboardTheme.THEME_VIOLETTE,
        )
        MindfulThemes.own.forEach {
            assertTrue(Regex("mk_[a-z]+").matches(it.id), it.id)
            assertTrue(it.id !in existing, it.id)
            assertEquals(it, MindfulThemes.ownById(it.id))
        }
        assertNull(MindfulThemes.ownById(MindfulThemes.AUTO))
        assertNull(MindfulThemes.ownById(KeyboardTheme.THEME_LIGHT))
    }

    @Test fun labelsAreReadableOnEveryKeyBackground() {
        palettes().forEach { (name, p) ->
            listOf("keys" to p.keys, "functional keys" to p.functionalKeys, "space bar" to p.spaceBar, "background" to p.background)
                .forEach { (what, color) ->
                    val ratio = contrast(p.text, color)
                    assertTrue(ratio >= 4.5, "$name: key label on $what has contrast $ratio")
                }
            val suggestion = contrast(p.suggestionText, p.background)
            assertTrue(suggestion >= 4.5, "$name: suggestion text on background has contrast $suggestion")
        }
    }

    @Test fun hintsAndTheSpaceBarTextAreStillLegible() {
        palettes().forEach { (name, p) ->
            val hint = contrast(blend(p.hintText, p.keys), p.keys)
            assertTrue(hint >= 3.0, "$name: hint on keys has contrast $hint")
            val spaceBarText = contrast(blend(p.spaceBarText, p.spaceBar), p.spaceBar)
            assertTrue(spaceBarText >= 3.0, "$name: space bar text has contrast $spaceBarText")
        }
    }

    @Test fun everyThemeHasAllTheColoursAndTheyCanBeTold() {
        palettes().forEach { (name, p) ->
            listOf(p.accent, p.background, p.keys, p.functionalKeys, p.spaceBar, p.text, p.suggestionText, p.gesture).forEach {
                assertEquals(0xFF, it ushr 24, "$name has a transparent colour")
            }
            assertTrue((p.hintText ushr 24) in 1..0xFF, name)
            assertNotEquals(p.background, p.keys, "$name: keys vanish into the background")
            assertNotEquals(p.keys, p.functionalKeys, "$name: functional keys look like letter keys")
            // the accent is the action key and the gesture trail: it must stand out from the background
            assertTrue(contrast(p.accent, p.background) >= 3.0, "$name: accent on background")
        }
    }

    @Test fun ourThemesCoverLightAndDarkAndBothKeyStyles() {
        val dark = MindfulThemes.own.count { luminance(it.palette.background) < 0.2 }
        assertTrue(dark in 2..5, "dark themes: $dark")
        assertTrue(MindfulThemes.own.any { it.style == KeyboardTheme.STYLE_ROUNDED })
        assertTrue(MindfulThemes.own.all { it.style != null && it.borders != null })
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
            val names = listOf("theme_name_auto", "theme_name_light", "theme_name_dark") + MindfulThemes.own.map { "theme_name_${it.id}" } +
                listOf("theme", "my_themes_title", "theme_applied", "theme_create", "theme_more", "theme_favorite_add", "theme_favorite_remove")
            names.forEach { assertTrue(Regex("""<string name="$it"[ >]""").containsMatchIn(strings), "$dir lacks $it") }
        }
        // the Vietnamese names are our own: they differ from the English ones
        val en = File("src/main/res/values/strings.xml").readText()
        val vi = File("src/main/res/values-vi/strings.xml").readText()
        MindfulThemes.own.forEach {
            fun text(s: String) = Regex("""<string name="theme_name_${it.id}"[^>]*>([^<]*)</string>""").find(s)!!.groupValues[1]
            assertNotEquals(text(en), text(vi), it.id)
        }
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
        assertNull(ThemeSelection.selectedId("holo_white", "holo_white", false))
        assertNull(ThemeSelection.selectedId(MindfulThemes.AUTO, MindfulThemes.AUTO, false))
    }

    @Test fun everyBuiltInThemeSetsKeyStyleAndBorders() {
        MindfulThemes.own.forEach {
            val c = ThemeSelection.changesFor(it)
            assertEquals(it.style, c.style)
            assertEquals(it.borders, c.borders)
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
