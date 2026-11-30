// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import androidx.core.content.edit
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The colour themes of HeliBoard that sit in the theme list: the preview palette must be what the keyboard really draws,
 * and the ones that are left out must really be hard to read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class HeliBoardThemesTest {
    private val ime by lazy { Robolectric.setupService(LatinIME::class.java) }

    /** What the keyboard draws for the colour theme [id], in the key look of a fresh install. */
    private fun real(id: String): ThemePalette {
        ime.prefs().edit {
            clear()
            putString(Settings.PREF_THEME_COLORS, id)
            putString(Settings.PREF_THEME_COLORS_NIGHT, id)
            putBoolean(Settings.PREF_THEME_DAY_NIGHT, false)
            putString(Settings.PREF_THEME_STYLE, Defaults.PREF_THEME_STYLE)
            putBoolean(Settings.PREF_THEME_KEY_BORDERS, Defaults.PREF_THEME_KEY_BORDERS)
        }
        val colors = KeyboardTheme.getColorsForCurrentTheme(ime)
        return ThemePalette(
            accent = colors.get(ColorType.ACTION_KEY_BACKGROUND),
            background = colors.get(ColorType.MAIN_BACKGROUND),
            keys = colors.get(ColorType.KEY_BACKGROUND),
            functionalKeys = colors.get(ColorType.FUNCTIONAL_KEY_BACKGROUND),
            spaceBar = colors.get(ColorType.SPACE_BAR_BACKGROUND),
            text = colors.get(ColorType.KEY_TEXT),
            hintText = colors.get(ColorType.KEY_HINT_TEXT),
            suggestionText = colors.get(ColorType.SUGGESTION_AUTO_CORRECT),
            spaceBarText = colors.get(ColorType.SPACE_BAR_TEXT),
            gesture = colors.get(ColorType.GESTURE_TRAIL),
        )
    }

    private fun darkAccentOfThePhoneBefore12(): Int {
        val colors = File("src/main/res/values/colors.xml").readText()
        val hex = Regex("""<color name="gesture_trail_color_lxx_dark">#([0-9A-Fa-f]{6})</color>""").find(colors)!!.groupValues[1]
        return (0xFF000000 or hex.toLong(16)).toInt()
    }

    @Test fun thePalettesOfHeliBoardThemesAreTheColoursOfTheKeyboard() {
        val systemAccent = setOf(KeyboardTheme.THEME_DARKER, KeyboardTheme.THEME_BLACK)
        MindfulThemes.heliBoard.forEach { choice ->
            val real = real(choice.id)
            val expected = choice.palette
            if (choice.id in systemAccent) {
                // from Android 12 these two follow the system accent colour, like the dark default; the palette is the colour before that
                assertEquals(darkAccentOfThePhoneBefore12(), expected.accent, "${choice.id} accent (palette)")
                assertEquals(expected, real.copy(accent = expected.accent, gesture = expected.gesture), choice.id)
            } else {
                assertEquals(expected, real, choice.id)
            }
        }
    }

    @Test fun ourOwnPalettesAreTheColoursOfTheKeyboardToo() {
        MindfulThemes.own.forEach { assertEquals(it.palette, real(it.id), it.id) }
    }

    @Test fun theColourThemesLeftOutOfTheListReallyHaveHardToReadLetters() {
        MindfulThemes.heliBoardLeftOut.forEach { id ->
            val p = real(id)
            val problems = ThemeTestColors.labelProblems(p) + ThemeTestColors.hintProblems(p)
            assertTrue(problems.isNotEmpty(), "$id is readable; put it back in the list")
        }
    }

    @Test fun everyHeliBoardColourThemeIsEitherInTheListOrLeftOutOnPurpose() {
        val all = KeyboardTheme.getAvailableDefaultColors(ime.prefs(), false).toSet()
        val known = MindfulThemes.heliBoard.map { it.id }.toSet() + MindfulThemes.heliBoardLeftOut + setOf(
            KeyboardTheme.THEME_LIGHT, KeyboardTheme.THEME_DARK, KeyboardTheme.THEME_DYNAMIC,
        ) + MindfulThemes.ownIds
        assertEquals(emptySet(), all - known, "a colour theme neither in the list nor left out on purpose")
    }
}
