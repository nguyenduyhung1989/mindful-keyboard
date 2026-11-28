// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Tests how the combiner turns key events into consumed / text / pass-through events. */
class VietnameseCombinerTest {
    private class RecordingEngine : VietnameseKeyEngine {
        override fun configure(config: VietnameseConfig) {}
        override fun key(ch: Int) = VietnameseKeyResult(VietnameseKeyResult.DO_NOTHING, 0, IntArray(0))
        override fun breakWord() {}
    }

    private val combiner = VietnameseCombiner(RecordingEngine())

    private fun key(codePoint: Int) = Event.createSoftwareKeypressEvent(codePoint, 0, 0, 0, false)

    private fun process(event: Event) = combiner.processEvent(ArrayList(), event)

    @Test fun lettersAreConsumedAndShownAsComposingText() {
        assertTrue(process(key('a'.code)).isConsumed)
        assertTrue(process(key('b'.code)).isConsumed)
        assertEquals("ab", combiner.combiningStateFeedback.toString())
    }

    @Test fun spaceEndsTheWordWithATextEventFollowedByTheSpace() {
        process(key('a'.code))
        process(key('b'.code))
        val space = key(' '.code)
        val result = process(space)
        assertEquals(KeyCode.MULTIPLE_CODE_POINTS, result.keyCode)
        assertEquals("ab", result.textToCommit.toString())
        assertSame(space, result.nextEvent)
        assertEquals("", combiner.combiningStateFeedback.toString())
    }

    @Test fun boundaryWithoutWordIsPassedThrough() {
        val space = key(' '.code)
        assertSame(space, process(space))
    }

    @Test fun digitsOnlyJoinAnExistingWord() {
        val first = key('5'.code)
        assertSame(first, process(first))
        process(key('a'.code))
        assertTrue(process(key('5'.code)).isConsumed)
        assertEquals("a5", combiner.combiningStateFeedback.toString())
    }

    @Test fun backspaceIsConsumedOnlyWhileThereIsAWord() {
        val delete = Event.createSoftwareKeypressEvent(KeyCode.DELETE, 0, 0, 0, false)
        assertSame(delete, process(delete))
        process(key('a'.code))
        process(key('b'.code))
        assertTrue(process(delete).isConsumed)
        assertEquals("a", combiner.combiningStateFeedback.toString())
    }

    @Test fun shiftDoesNotEndTheWord() {
        process(key('a'.code))
        val shift = Event.createSoftwareKeypressEvent(KeyCode.SHIFT, 0, 0, 0, false)
        assertSame(shift, process(shift))
        assertEquals("a", combiner.combiningStateFeedback.toString())
    }

    @Test fun otherFunctionalKeysEndTheWord() {
        process(key('a'.code))
        val clipboard = Event.createSoftwareKeypressEvent(KeyCode.CLIPBOARD_PASTE, 0, 0, 0, false)
        val result = process(clipboard)
        assertEquals(KeyCode.MULTIPLE_CODE_POINTS, result.keyCode)
        assertSame(clipboard, result.nextEvent)
        assertEquals("", combiner.combiningStateFeedback.toString())
    }

    @Test fun rawInputIsNotCombined() {
        combiner.rawInput = true
        val event = key('a'.code)
        assertSame(event, process(event))
        assertEquals("", combiner.combiningStateFeedback.toString())
    }

    @Test fun lettersOutsideTheKeyMapAreKeptAsTyped() {
        process(key('a'.code))
        assertTrue(process(key('đ'.code)).isConsumed)
        assertEquals("ađ", combiner.combiningStateFeedback.toString())
        assertFalse(combiner.pendingText.isEmpty())
        assertNull(process(key('b'.code)).nextEvent)
    }
}
