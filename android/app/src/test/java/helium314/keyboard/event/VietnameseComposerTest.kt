// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tests the "N backspaces + new characters" bookkeeping with a scripted fake of the engine. */
class VietnameseComposerTest {
    private class FakeEngine : VietnameseKeyEngine {
        /** results returned for the next calls to [key], in order; an empty queue means DO_NOTHING */
        val script = ArrayDeque<VietnameseKeyResult>()
        val keys = mutableListOf<Int>()
        var breaks = 0
        var configures = 0

        override fun configure(config: VietnameseConfig) { configures++ }

        override fun key(ch: Int): VietnameseKeyResult {
            keys.add(ch)
            return script.removeFirstOrNull() ?: VietnameseKeyResult(VietnameseKeyResult.DO_NOTHING, 0, IntArray(0))
        }

        override fun breakWord() { breaks++ }
    }

    private fun process(bs: Int, text: String) =
        VietnameseKeyResult(VietnameseKeyResult.WILL_PROCESS, bs, text.codePoints().toArray())

    private fun restore(bs: Int, text: String) =
        VietnameseKeyResult(VietnameseKeyResult.RESTORE, bs, text.codePoints().toArray())

    @Test fun plainKeysAreAppendedAsTyped() {
        val composer = VietnameseComposer(FakeEngine())
        composer.type('H'.code)
        composer.type('i'.code)
        assertEquals("Hi", composer.text)
    }

    @Test fun backspacesAndNewCharactersReplaceTheTail() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('t'.code)
        composer.type('i'.code)
        composer.type('e'.code)
        engine.script.add(process(1, "ê")) // second e: e -> ê
        composer.type('e'.code)
        assertEquals("tiê", composer.text)
        composer.type('n'.code)
        engine.script.add(process(2, "ến")) // s: the mark goes on the ê, "ên" is rewritten as "ến"
        composer.type('s'.code)
        assertEquals("tiến", composer.text)
    }

    @Test fun restoreAddsTheTypedKeyAfterTheRestoredText() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('a'.code)
        composer.type('s'.code)
        engine.script.add(restore(2, "as"))
        composer.type('s'.code)
        // the engine restored "as" and the typed key is added by the shell
        assertEquals("ass", composer.text)
    }

    @Test fun boundaryRestoreDoesNotAppendTheBoundaryCharacter() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        "facebôk".forEach { composer.type(it.code) }
        engine.script.add(restore(7, "facebook"))
        val word = composer.finish(' '.code)
        assertEquals("facebook", word)
        assertTrue(composer.isEmpty)
        assertEquals(listOf(' '.code), engine.keys.takeLast(1))
    }

    @Test fun finishEndsTheEngineSession() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('a'.code)
        val breaksBefore = engine.breaks
        assertEquals("a", composer.finish(','.code))
        assertEquals(breaksBefore + 1, engine.breaks)
    }

    @Test fun finishOnEmptyWordDoesNotTouchTheEngine() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        assertEquals("", composer.finish(' '.code))
        assertTrue(engine.keys.isEmpty())
    }

    @Test fun backspaceWithoutWordIsNotHandled() {
        val composer = VietnameseComposer(FakeEngine())
        assertFalse(composer.backspace())
    }

    @Test fun backspaceRemovesOneCharacterWhenEngineKeepsTheKey() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        "tien".forEach { composer.type(it.code) }
        assertTrue(composer.backspace())
        assertEquals("tie", composer.text)
        assertEquals(VietnameseKeyEngine.DELETE, engine.keys.last())
    }

    @Test fun backspaceWithEngineRearrangementUsesItsCounts() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        "hoan".forEach { composer.type(it.code) }
        // deleting "n" makes the engine rewrite "oan" as "òa"; its backspace count (3) already
        // includes the deleted character, so the composer must not delete it a second time
        engine.script.add(process(3, "òa"))
        composer.backspace()
        assertEquals("hòa", composer.text)
    }

    @Test fun deletingTheLastEngineCharacterOnlyEndsTheSession() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('a'.code)
        val keysBefore = engine.keys.size
        assertTrue(composer.backspace())
        assertEquals("", composer.text)
        // never ask the engine to delete its last character: it would resume a previous word
        assertEquals(keysBefore, engine.keys.size)
    }

    @Test fun literalLettersStartAFreshEngineSession() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('a'.code)
        val breaksBefore = engine.breaks
        composer.appendLiteral('đ'.code)
        assertEquals("ađ", composer.text)
        assertEquals(breaksBefore + 1, engine.breaks)
        // the engine knows no characters now, so backspace is handled without it
        val keysBefore = engine.keys.size
        assertTrue(composer.backspace())
        assertEquals("a", composer.text)
        assertEquals(keysBefore, engine.keys.size)
    }

    @Test fun unknownKeysAreKeptLiterally() {
        val engine = object : VietnameseKeyEngine {
            override fun configure(config: VietnameseConfig) {}
            override fun key(ch: Int) = VietnameseKeyResult.unknown
            override fun breakWord() {}
        }
        val composer = VietnameseComposer(engine)
        composer.type('é'.code)
        assertEquals("é", composer.text)
    }

    @Test fun resetClearsTheWordAndRestartsTheEngine() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('a'.code)
        val configuresBefore = engine.configures
        composer.reset()
        assertEquals("", composer.text)
        assertEquals(configuresBefore + 1, engine.configures)
    }

    @Test fun macroReplacementCanBeLongerThanTheWordAndHaveSpaces() {
        val engine = FakeEngine()
        val composer = VietnameseComposer(engine)
        composer.type('v'.code)
        composer.type('n'.code)
        val phrase = "Việt Nam của tôi"
        engine.script.add(VietnameseKeyResult(VietnameseKeyResult.REPLACE_MACRO, 2, phrase.codePoints().toArray()))
        assertEquals(phrase, composer.finish(' '.code))
        assertEquals("", composer.text)
    }
}
