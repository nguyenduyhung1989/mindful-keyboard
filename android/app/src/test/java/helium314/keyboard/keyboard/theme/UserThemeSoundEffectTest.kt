// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A user theme can carry a key sound and a touch effect; built-in themes carry none, so the user's own choice stays. */
class UserThemeSoundEffectTest {
    private fun theme(sound: String? = null, effect: String? = null) =
        UserTheme("user_00000001", "Của tôi", ThemeBackground.Solid(0xFFE8EAED.toInt()), KeyboardTheme.STYLE_ROUNDED, true,
            0xFFFFFFFF.toInt(), 0xFF37474F.toInt(), sound = sound, effect = effect)

    @Test fun soundAndEffectSurviveSavingAndReading() {
        val themes = listOf(theme("water_drop", "petal"), theme("system", "off").copy(id = "user_00000002"), theme())
        assertEquals(themes, UserThemes.decode(UserThemes.encode(themes)))
    }

    @Test fun aThemeSavedBeforeTheseFieldsExistedStillReadsAndKeepsTheUsersChoice() {
        val old = """[{"id":"user_0000000a","name":"Cũ","background":{"type":"solid","color":-1},"style":"rounded","borders":true,"keyColor":-1,"labelColor":-13487566}]"""
        val read = UserThemes.decode(old).single()
        assertEquals("Cũ", read.name)
        assertNull(read.sound)
        assertNull(read.effect)
    }

    @Test fun applyingAUserThemeWritesItsSoundAndEffect() {
        val changes = ThemeSelection.changesFor(UserThemes.choice(theme("bell", "star")))
        assertEquals("bell", changes.sound)
        assertEquals("star", changes.effect)
    }

    @Test fun aUserThemeWithoutThemLeavesTheUsersChoice() {
        val changes = ThemeSelection.changesFor(UserThemes.choice(theme()))
        assertNull(changes.sound)
        assertNull(changes.effect)
    }

    @Test fun builtInThemesNeverTouchSoundOrEffect() {
        for (choice in MindfulThemes.all) {
            val changes = ThemeSelection.changesFor(choice)
            assertNull(changes.sound, choice.id)
            assertNull(changes.effect, choice.id)
        }
    }

    @Test fun anUnknownSoundOrEffectInAThemeIsWrittenAsTheSafeDefault() {
        val changes = ThemeSelection.changesFor(UserThemes.choice(theme("from_the_future", "fireworks")))
        assertEquals("system", changes.sound)
        assertEquals("off", changes.effect)
    }
}
