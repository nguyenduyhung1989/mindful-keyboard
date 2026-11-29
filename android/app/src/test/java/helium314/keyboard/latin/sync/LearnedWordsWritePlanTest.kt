// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LearnedWordsWritePlanTest {
    private val full = dict(
        words = mapOf("xin" to word(5, 100), "chào" to word(3, 200), "bạn" to word(2, 300)),
        ngrams = mapOf(
            ngram("chào", "xin") to word(3, 200),
            ngram("bạn", "chào") to word(2, 300),
            ngram("bạn", "chào", "xin") to word(2, 300),
        ),
    )

    @Test fun writingEverythingToAnEmptyDictionaryGivesExactlyThat() {
        val ops = LearnedWordsWritePlan.plan(LearnedDictionary(), full)
        assertEquals(full, LearnedWordsWritePlan.simulate(LearnedDictionary(), ops))
    }

    @Test fun nothingToDoWhenAlreadyEqual() {
        assertEquals(emptyList(), LearnedWordsWritePlan.plan(full, full))
    }

    @Test fun planAddsOnlyWhatIsMissing() {
        val local = dict(
            words = mapOf("xin" to word(5, 100), "chào" to word(3, 200), "bạn" to word(2, 300)),
            ngrams = mapOf(ngram("chào", "xin") to word(3, 200)),
        )
        // the triple also raises the pair "chào bạn" and the word, so one change is enough
        val ops = LearnedWordsWritePlan.plan(local, full)
        assertEquals(listOf(WriteOp(listOf("chào", "xin"), "bạn", 2, 300)), ops)
    }

    @Test fun longestContextComesFirstAndNeverRaisesTheOthersTwice() {
        val ops = LearnedWordsWritePlan.plan(LearnedDictionary(), full)
        assertEquals(2, ops.first { it.count > 0 }.prevWords.size)
        // typing "xin chào bạn" once raises the word, the pair and the triple together
        val total = LearnedWordsWritePlan.simulate(LearnedDictionary(), ops)
        assertEquals(2, total.words["bạn"]?.count)
    }

    @Test fun wordsBeforeAPairAreCreatedFirstBecauseTheNativeCodeSkipsUnknownOnes() {
        val ops = LearnedWordsWritePlan.plan(LearnedDictionary(), full)
        val firstWriteWithContext = ops.indexOfFirst { it.prevWords.isNotEmpty() }
        val created = ops.take(firstWriteWithContext).map { it.word }.toSet()
        assertEquals(setOf("xin", "chào"), created)
    }

    @Test fun timeOnlyChangeIsWritten() {
        val local = dict(words = mapOf("xin" to word(5, 50)))
        val target = dict(words = mapOf("xin" to word(5, 100)))
        val ops = LearnedWordsWritePlan.plan(local, target)
        assertEquals(listOf(WriteOp(emptyList(), "xin", 0, 100)), ops)
        assertEquals(target, LearnedWordsWritePlan.simulate(local, ops))
    }

    @Test fun planNeverAsksForALowerCountOrOlderTime() {
        val local = dict(words = mapOf("xin" to word(9, 900)))
        val target = dict(words = mapOf("xin" to word(5, 100)))
        assertEquals(emptyList(), LearnedWordsWritePlan.plan(local, target))
    }

    @Test fun normalizeRaisesAWordToWhatItsPairsAddUpToAndKeepsItself() {
        val inconsistent = dict(
            words = mapOf("w" to word(5, 100), "p" to word(5, 100), "q" to word(3, 90)),
            ngrams = mapOf(ngram("w", "p") to word(5, 100), ngram("w", "q") to word(3, 90)),
        )
        val n = LearnedWordsWritePlan.normalize(inconsistent)
        // the two pairs together were typed 8 times, so the word itself was typed at least 8 times
        assertEquals(8, n.words["w"]?.count)
        assertEquals(5, n.ngrams[ngram("w", "p")]?.count)
        assertEquals(n, LearnedWordsWritePlan.normalize(n))
    }

    @Test fun normalizeDropsPairsWhoseEarlierWordIsUnknown() {
        val d = dict(words = mapOf("w" to word(1, 1)), ngrams = mapOf(ngram("w", "ghost") to word(1, 1)))
        assertEquals(emptyMap(), LearnedWordsWritePlan.normalize(d).ngrams)
    }

    @Test fun normalizeKeepsSentenceStartPairs() {
        val d = dict(words = mapOf("w" to word(1, 1)), ngrams = mapOf(ngram("w", BEGINNING_OF_SENTENCE) to word(1, 1)))
        assertEquals(d, LearnedWordsWritePlan.normalize(d))
    }

    @Test fun planThenSimulateReachesAtLeastTheTargetFromAnyStart() {
        val target = LearnedWordsWritePlan.normalize(full)
        val starts = listOf(
            LearnedDictionary(),
            dict(words = mapOf("xin" to word(2, 10))),
            dict(words = mapOf("xin" to word(5, 100), "chào" to word(1, 5)), ngrams = mapOf(ngram("chào", "xin") to word(1, 5))),
        )
        for (start in starts) {
            val result = LearnedWordsWritePlan.simulate(start, LearnedWordsWritePlan.plan(start, target))
            for ((k, v) in target.words) {
                assertTrue((result.words[k]?.count ?: 0) >= v.count, "word $k")
                assertTrue((result.words[k]?.lastUsedMillis ?: 0) >= v.lastUsedMillis, "time $k")
            }
            for ((k, v) in target.ngrams) assertTrue((result.ngrams[k]?.count ?: 0) >= v.count, "ngram $k")
        }
    }

    @Test fun aWordTypedWithoutContextCanOvershootWhichTheEngineAvoidsByRewriting() {
        // "w" was typed 5 times alone here; the other phone typed it 5 times after "p"
        val local = dict(words = mapOf("w" to word(5, 100), "p" to word(1, 1)))
        val target = LearnedWordsWritePlan.normalize(dict(
            words = mapOf("w" to word(5, 100), "p" to word(1, 1)),
            ngrams = mapOf(ngram("w", "p") to word(5, 100)),
        ))
        val viaDelta = LearnedWordsWritePlan.simulate(local, LearnedWordsWritePlan.plan(local, target))
        assertNotEquals(target, viaDelta)
        val viaRewrite = LearnedWordsWritePlan.simulate(LearnedDictionary(), LearnedWordsWritePlan.plan(LearnedDictionary(), target))
        assertEquals(target, viaRewrite)
    }

    /** What the keyboard really held after typing "xin chao ban xin chao ban toi la minh" (read on the emulator, times in seconds * 1000). */
    private val typed = dict(
        words = mapOf(
            "ban" to word(2, 625_000), "chao" to word(2, 624_000), "minh" to word(1, 629_000), "xin" to word(2, 622_000),
            "toi" to word(0, 627_000), "la" to word(0, 628_000),
        ),
        ngrams = mapOf(
            ngram("xin", BEGINNING_OF_SENTENCE) to word(1, 615_000),
            ngram("xin", "ban", "chao", "xin") to word(1, 622_000),
            ngram("xin", "ban", "chao") to word(1, 622_000),
            ngram("xin", "ban") to word(1, 622_000),
            ngram("ban", "chao", "xin", BEGINNING_OF_SENTENCE) to word(1, 621_000),
            ngram("ban", "chao", "xin", "ban") to word(1, 625_000),
            ngram("ban", "chao", "xin") to word(2, 625_000),
            ngram("ban", "chao") to word(2, 625_000),
            ngram("minh", "la", "toi", "ban") to word(1, 629_000),
            ngram("minh", "la", "toi") to word(1, 629_000),
            ngram("minh", "la") to word(1, 629_000),
            ngram("chao", "xin", BEGINNING_OF_SENTENCE) to word(1, 618_000),
            ngram("chao", "xin", "ban", "chao") to word(1, 624_000),
            ngram("chao", "xin", "ban") to word(1, 624_000),
            ngram("chao", "xin") to word(2, 624_000),
        ),
    )

    @Test fun wordsWithCountZeroAreKeptBecauseTheyAreTheStartOfPairs() {
        val n = LearnedWordsWritePlan.normalize(typed)
        assertEquals(0, n.words["toi"]?.count)
        assertTrue(ngram("minh", "la", "toi") in n.ngrams.keys)
    }

    @Test fun theSentenceStartIsMadeBeforePairsThatHaveItFurtherBack() {
        val ops = LearnedWordsWritePlan.plan(LearnedDictionary(), typed)
        val firstStart = ops.indexOfFirst { it.prevWords.firstOrNull() == BEGINNING_OF_SENTENCE }
        val firstDeepStart = ops.indexOfFirst { BEGINNING_OF_SENTENCE in it.prevWords.drop(1) }
        assertTrue(firstStart in 0 until firstDeepStart, "start $firstStart deep $firstDeepStart")
        assertEquals(0, ops[firstStart].count)
    }

    @Test fun pairsBehindASentenceStartAreDroppedWhenNoSentenceStartPairExists() {
        val d = dict(words = mapOf("a" to word(1, 1), "b" to word(1, 1)), ngrams = mapOf(ngram("b", "a", BEGINNING_OF_SENTENCE) to word(1, 1)))
        assertEquals(emptyMap(), LearnedWordsWritePlan.normalize(d).ngrams.filterKeys { BEGINNING_OF_SENTENCE in it.prevWords })
    }

    @Test fun whatTheKeyboardReallyLearnedIsAlreadyTheSettledState() {
        assertSameState(typed, LearnedWordsWritePlan.normalize(typed))
    }

    @Test fun writingItToAnEmptyDictionaryAndThenWritingAgainChangesNothing() {
        val first = LearnedWordsWritePlan.simulate(LearnedDictionary(), LearnedWordsWritePlan.plan(LearnedDictionary(), typed))
        assertSameState(typed, first)
        assertEquals(emptyList(), LearnedWordsWritePlan.plan(first, typed))
    }

    private fun assertSameState(expected: LearnedDictionary, actual: LearnedDictionary) {
        val lines = mutableListOf<String>()
        for (k in expected.words.keys + actual.words.keys) if (expected.words[k] != actual.words[k]) lines += "word $k: ${expected.words[k]} -> ${actual.words[k]}"
        for (k in expected.ngrams.keys + actual.ngrams.keys) if (expected.ngrams[k] != actual.ngrams[k]) lines += "ngram $k: ${expected.ngrams[k]} -> ${actual.ngrams[k]}"
        assertTrue(lines.isEmpty(), lines.sorted().joinToString("; "))
    }
}
