// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A finished word with the cursor in or at the end of it: a tone / vowel-mark key re-composes the whole
 * word like typing it fresh; any other key leaves it alone.
 */
class VietnameseRetoneTest {
    private fun composer(inputType: Int = VietnameseConfig.INPUT_TELEX, modern: Boolean = false): VietnameseComposer {
        VietnameseConfig.override(VietnameseConfig(inputType = inputType, modernOrthography = modern))
        val engine = FakeTelexEngine()
        engine.configure(VietnameseConfig.current)
        return VietnameseComposer(engine)
    }

    @AfterTest fun restoreConfig() = VietnameseConfig.override(VietnameseConfig())

    private fun retone(word: String, key: Char, inputType: Int = VietnameseConfig.INPUT_TELEX, modern: Boolean = false): String? {
        val composer = composer(inputType, modern)
        return if (composer.retone(word, key.code)) composer.text else null
    }

    @Test fun telexToneKeyRetonesTheWord() {
        assertEquals("tói", retone("toi", 's'))
        assertEquals("hòc", retone("hoc", 'f'))
        assertEquals("tỏi", retone("toi", 'r'))
        assertEquals("tõi", retone("toi", 'x'))
        assertEquals("tọi", retone("toi", 'j'))
    }

    @Test fun anExistingToneIsReplacedOrRemoved() {
        assertEquals("tòi", retone("tói", 'f'))
        assertEquals("toi", retone("tói", 'z'))
    }

    @Test fun vowelMarksAreAppliedAndKeptWhenAToneIsAdded() {
        assertEquals("tô", retone("to", 'o'))
        assertEquals("tiến", retone("tiên", 's'))
        assertEquals("tư", retone("tu", 'w'))
        assertEquals("đí", retone("đi", 's'))
        assertEquals("đ", retone("d", 'd'))
    }

    @Test fun uppercaseWordsKeepTheirCase() {
        assertEquals("TÓI", retone("TOI", 's'))
        assertEquals("Tiến", retone("Tiên", 's'))
    }

    @Test fun tonePlacementFollowsTheOldOrNewStyleSetting() {
        assertEquals("hòa", retone("hoa", 'f', modern = false))
        assertEquals("hoà", retone("hoa", 'f', modern = true))
        // text written in the other style is read as the same word and written in the current style
        assertEquals("hỏa", retone("hoà", 'r', modern = false))
    }

    @Test fun vniKeysWork() {
        val vni = VietnameseConfig.INPUT_VNI
        assertEquals("tói", retone("toi", '1', vni))
        assertEquals("toi", retone("tói", '0', vni))
        assertEquals("tô", retone("to", '6', vni))
        assertEquals("tư", retone("tu", '7', vni))
        assertEquals("đ", retone("d", '9', vni))
        assertEquals("hóc", retone("hoc", '1', vni))
    }

    @Test fun plainLettersAreNotARetone() {
        assertNull(retone("toi", 'n'))
        assertNull(retone("toi", 'w')) // nothing in "toi" takes a horn
        assertNull(retone("hoc", 'o'))
        assertNull(retone("toi", 'z')) // no tone to remove
    }

    @Test fun digitsAreNotARetoneInTelex() {
        assertNull(retone("toi", '1'))
    }

    @Test fun wordsTheEngineCannotParseStayUnchanged() {
        val composer = composer()
        assertFalse(composer.retone("hello", 's'.code))
        assertTrue(composer.isEmpty)
        assertFalse(composer.retone("hello", 'o'.code))
        assertFalse(composer.retone("facebook", 'f'.code))
        assertFalse(composer.retone("wow", 's'.code))
        assertFalse(composer.retone("co-op", 's'.code))
        assertFalse(composer.retone("a1", 's'.code))
        assertFalse(composer.retone("", 's'.code))
        assertTrue(composer.isEmpty)
    }

    @Test fun theRetonedWordContinuesLikeAFreshlyTypedWord() {
        val composer = composer()
        assertTrue(composer.retone("toi", 's'.code))
        composer.type('z'.code)
        assertEquals("toi", composer.text)
    }

    @Test fun combinerTakesTheWordOnlyWhenItHoldsNoWord() {
        VietnameseConfig.override(VietnameseConfig())
        val combiner = VietnameseCombiner(FakeTelexEngine())
        val s = Event.createSoftwareKeypressEvent('s'.code, 0, 0, 0, false)
        assertTrue(combiner.retone("toi", s))
        assertEquals("tói", combiner.combiningStateFeedback.toString())
        // now a word is pending: further keys are typed, not re-toned
        assertFalse(combiner.retone("toi", s))
        val space = Event.createSoftwareKeypressEvent(' '.code, 0, 0, 0, false)
        assertFalse(VietnameseCombiner(FakeTelexEngine()).retone("toi", space))
    }
}
