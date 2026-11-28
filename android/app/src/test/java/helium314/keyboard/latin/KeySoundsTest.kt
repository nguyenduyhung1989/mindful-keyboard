// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import helium314.keyboard.keyboard.internal.TouchEffects
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.KeySounds
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The key sounds and touch effect settings: defaults, the catalogue and the files behind it. */
class KeySoundsTest {
    @Test fun systemSoundAndNoEffectAreTheDefaults() {
        assertEquals("system", Defaults.PREF_KEYPRESS_SOUND)
        assertEquals("off", Defaults.PREF_TOUCH_EFFECT)
        assertEquals(KeySounds.SYSTEM, KeySounds.all.first().id)
        assertEquals(TouchEffects.OFF, TouchEffects.all.first().id)
    }

    @Test fun unknownOrMissingSoundFallsBackToSystem() {
        assertEquals(KeySounds.SYSTEM, KeySounds.resolve(null))
        assertEquals(KeySounds.SYSTEM, KeySounds.resolve(""))
        assertEquals(KeySounds.SYSTEM, KeySounds.resolve("from_a_later_version"))
        assertEquals("wood", KeySounds.resolve("wood"))
        assertTrue(KeySounds.isSystem("nothing"))
        assertFalse(KeySounds.isSystem("bell"))
    }

    @Test fun everyOwnSoundHasItsOwnIdFileAndName() {
        val own = KeySounds.all.filter { it.id != KeySounds.SYSTEM }
        assertTrue(own.size >= 9)
        assertEquals(KeySounds.all.size, KeySounds.all.map { it.id }.toSet().size)
        assertEquals(own.size, own.map { it.resId }.toSet().size)
        assertTrue(own.all { it.resId != 0 && it.nameRes != 0 })
        assertEquals(0, KeySounds.byId(KeySounds.SYSTEM)?.resId)
    }

    @Test fun theSoundFilesStayUnder300KbInTotal() {
        val files = File("src/main/res/raw").listFiles { f -> f.name.startsWith("key_") }.orEmpty()
        assertEquals(KeySounds.all.size - 1, files.size)
        assertTrue(files.sumOf { it.length() } < 300_000)
    }

    @Test fun systemVolumeSettingGivesASoftFixedLevelAndTheSettingIsKept() {
        assertEquals(KeySounds.DEFAULT_VOLUME, KeySounds.volumeFor(Defaults.PREF_KEYPRESS_SOUND_VOLUME))
        assertEquals(0.3f, KeySounds.volumeFor(0.3f))
        assertEquals(1f, KeySounds.volumeFor(7f))
    }

    @Test fun deleteEnterAndSpaceSoundDifferentFromALetter() {
        val letter = KeySounds.rateFor(isSpace = false, isDelete = false, isEnter = false)
        assertEquals(1f, letter)
        val others = listOf(
            KeySounds.rateFor(isSpace = true, isDelete = false, isEnter = false),
            KeySounds.rateFor(isSpace = false, isDelete = true, isEnter = false),
            KeySounds.rateFor(isSpace = false, isDelete = false, isEnter = true),
        )
        others.forEach { assertNotEquals(letter, it); assertTrue(it in 0.5f..2f) } // SoundPool plays 0.5 to 2
    }
}
