// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import helium314.keyboard.event.VietnameseConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Telex / VNI buttons and the "w = ư" switch of the try-typing screen, in terms of the stored typing choice. */
class TypingStyleTest {
    private val telex = VietnameseConfig.INPUT_TELEX
    private val vni = VietnameseConfig.INPUT_VNI
    private val simple1 = VietnameseConfig.INPUT_SIMPLE_TELEX_1
    private val simple2 = VietnameseConfig.INPUT_SIMPLE_TELEX_2

    @Test fun onlySimpleTelex1KeepsALoneW() {
        assertTrue(TypingStyle.wMakesU(telex))
        assertTrue(TypingStyle.wMakesU(simple2))
        assertFalse(TypingStyle.wMakesU(simple1))
        assertFalse(TypingStyle.wMakesU(vni))
    }

    @Test fun vniIsNotTelex() {
        assertTrue(TypingStyle.isVni(vni))
        assertFalse(TypingStyle.isTelex(vni))
        listOf(telex, simple1, simple2).forEach { assertTrue(TypingStyle.isTelex(it)) }
    }

    @Test fun choosingTelexKeepsTheWChoice() {
        assertEquals(telex, TypingStyle.withTelex(vni))
        assertEquals(simple1, TypingStyle.withTelex(simple1))
        assertEquals(simple2, TypingStyle.withTelex(simple2))
    }

    @Test fun choosingVni() {
        assertEquals(vni, TypingStyle.withVni())
    }

    @Test fun turningWOffAndOn() {
        assertEquals(simple1, TypingStyle.withWMakesU(telex, false))
        assertEquals(simple1, TypingStyle.withWMakesU(simple2, false))
        assertEquals(telex, TypingStyle.withWMakesU(simple1, true))
    }

    @Test fun anUnchangedWChoiceKeepsTheStoredValue() {
        assertEquals(simple2, TypingStyle.withWMakesU(simple2, true))
        assertEquals(telex, TypingStyle.withWMakesU(telex, true))
        assertEquals(simple1, TypingStyle.withWMakesU(simple1, false))
    }

    @Test fun vniHasNoWChoice() {
        assertEquals(vni, TypingStyle.withWMakesU(vni, true))
        assertEquals(vni, TypingStyle.withWMakesU(vni, false))
    }
}
