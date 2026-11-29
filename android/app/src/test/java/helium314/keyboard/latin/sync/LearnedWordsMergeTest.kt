// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlin.test.Test
import kotlin.test.assertEquals

class LearnedWordsMergeTest {
    private val a = dict(
        words = mapOf("xin" to word(5, 100), "chào" to word(2, 500), "chỉ-a" to word(1, 10)),
        ngrams = mapOf(ngram("chào", "xin") to word(2, 500), ngram("a", "x", "y") to word(1, 1)),
    )
    private val b = dict(
        words = mapOf("xin" to word(3, 900), "chào" to word(4, 200), "chỉ-b" to word(6, 20)),
        ngrams = mapOf(ngram("chào", "xin") to word(4, 200), ngram("b", "x") to word(2, 2)),
    )

    @Test fun unionKeepsWordsOfBothSides() {
        val m = LearnedWordsMerge.merge(a, b)
        assertEquals(setOf("xin", "chào", "chỉ-a", "chỉ-b"), m.words.keys)
        assertEquals(setOf(ngram("chào", "xin"), ngram("a", "x", "y"), ngram("b", "x")), m.ngrams.keys)
    }

    @Test fun commonEntryKeepsMaxCountAndMaxTimeSeparately() {
        val m = LearnedWordsMerge.merge(a, b)
        assertEquals(word(5, 900), m.words["xin"])
        assertEquals(word(4, 500), m.words["chào"])
        assertEquals(word(4, 500), m.ngrams[ngram("chào", "xin")])
    }

    @Test fun mergeIsIdempotentAndOrderFree() {
        val m = LearnedWordsMerge.merge(a, b)
        assertEquals(m, LearnedWordsMerge.merge(b, a))
        assertEquals(m, LearnedWordsMerge.merge(m, a))
        assertEquals(m, LearnedWordsMerge.merge(m, b))
        assertEquals(m, LearnedWordsMerge.merge(m, m))
        assertEquals(a, LearnedWordsMerge.merge(a, a))
    }

    @Test fun syncingAgainAndAgainNeverRaisesCounts() {
        var state = LearnedWordsMerge.merge(a, b)
        repeat(5) { state = LearnedWordsMerge.merge(state, b) }
        assertEquals(5, state.words["xin"]?.count)
        assertEquals(6, state.words["chỉ-b"]?.count)
    }

    @Test fun mergingWithNothingChangesNothing() {
        assertEquals(a, LearnedWordsMerge.merge(a, LearnedDictionary()))
        assertEquals(a, LearnedWordsMerge.merge(LearnedDictionary(), a))
    }

    @Test fun dataMergeUnitesLanguagesAndTakesNewerResetTime() {
        val x = LearnedData(100, mapOf("vi" to a))
        val y = LearnedData(300, mapOf("vi" to b, "en" to a))
        val m = LearnedWordsMerge.merge(x, y)
        assertEquals(300, m.resetEpochMillis)
        assertEquals(setOf("vi", "en"), m.dictionaries.keys)
        assertEquals(LearnedWordsMerge.merge(a, b), m.dictionaries["vi"])
    }

    @Test fun dropOlderThanKeepsOnlyWordsUsedSince() {
        val d = LearnedWordsMerge.dropOlderThan(LearnedData(0, mapOf("vi" to a)), 100)
        assertEquals(setOf("xin", "chào"), d.dictionaries.getValue("vi").words.keys)
        assertEquals(setOf(ngram("chào", "xin")), d.dictionaries.getValue("vi").ngrams.keys)
    }

    @Test fun dropOlderThanRemovesLanguagesThatBecomeEmpty() {
        val d = LearnedWordsMerge.dropOlderThan(LearnedData(0, mapOf("vi" to a)), 10_000)
        assertEquals(emptyMap(), d.dictionaries)
    }
}
