// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

/**
 * How to bring the native dictionary of the keyboard to a wanted state.
 *
 * The native dictionary can only be told "this word was typed [WriteOp.count] more times, last at this time, after these words".
 * That adds the count (it never sets it), sets the time, and does the same for every shorter run of the previous words and for the
 * word alone. Pairs whose earlier word is not in the dictionary yet are skipped. [simulate] copies exactly that behaviour,
 * so that [plan] can be checked without the native library.
 */
object LearnedWordsWritePlan {
    private val keyOrder = compareBy<NgramKey>({ -it.prevWords.size }, { it.prevWords.joinToString("|") }, { it.word })

    /**
     * The changes that bring [local] up to [target]: first the earlier words that are missing, then the pairs and triples
     * (longest first, because they also raise the shorter ones), then the words alone. Nothing is ever lowered.
     */
    fun plan(local: LearnedDictionary, target: LearnedDictionary): List<WriteOp> {
        val words = HashMap(local.words)
        val ngrams = HashMap(local.ngrams)
        val state = State(words, ngrams, startsKnown(local.ngrams.keys))
        val ops = ArrayList<WriteOp>()
        fun emit(op: WriteOp) {
            ops += op
            apply(state, op)
        }
        fun catchUp(prevWords: List<String>, word: String, wanted: Stamp, current: Stamp?) {
            val need = maxOf(0, wanted.count - (current?.count ?: 0))
            if (need > 0 || current == null || current.lastUsedMillis < wanted.lastUsedMillis) {
                emit(WriteOp(prevWords, word, need, wanted.lastUsedMillis))
            }
        }

        // the "start of a sentence" entry is made by the first change that has it as the nearest word; before that, longer
        // runs that have it further back are skipped. So make it first, with a change that adds nothing (count 0).
        if (!state.startKnown) {
            target.ngrams.entries.filter { it.key.prevWords == listOf(BEGINNING_OF_SENTENCE) }.minByOrNull { it.key.word }
                ?.let { emit(WriteOp(it.key.prevWords, it.key.word, 0, it.value.lastUsedMillis)) }
        }
        val earlierWords = target.ngrams.keys.flatMap { it.prevWords }
            .filter { it != BEGINNING_OF_SENTENCE && it !in words }.toSortedSet()
        for (w in earlierWords) emit(WriteOp(emptyList(), w, 0, target.words[w]?.lastUsedMillis ?: 0))
        for ((key, wanted) in target.ngrams.entries.sortedWith { a, b -> keyOrder.compare(a.key, b.key) }) {
            catchUp(key.prevWords, key.word, wanted, ngrams[key])
        }
        for ((word, wanted) in target.words.entries.sortedBy { it.key }) catchUp(emptyList(), word, wanted, words[word])
        return ops
    }

    /** What the native dictionary holds after [ops] were written to one that held [start]. */
    fun simulate(start: LearnedDictionary, ops: List<WriteOp>): LearnedDictionary {
        val state = State(HashMap(start.words), HashMap(start.ngrams), startsKnown(start.ngrams.keys))
        for (op in ops) apply(state, op)
        return LearnedDictionary(state.words, state.ngrams)
    }

    private class State(val words: MutableMap<String, Stamp>, val ngrams: MutableMap<NgramKey, Stamp>, var startKnown: Boolean)

    private fun startsKnown(keys: Collection<NgramKey>) = keys.any { BEGINNING_OF_SENTENCE in it.prevWords }

    private fun apply(state: State, op: WriteOp) {
        val words = state.words
        words[op.word] = Stamp((words[op.word]?.count ?: 0) + op.count, op.timestampMillis)
        for (k in 1..op.prevWords.size) {
            val earlier = op.prevWords[k - 1]
            if (earlier == BEGINNING_OF_SENTENCE) {
                if (k == 1) state.startKnown = true else if (!state.startKnown) break
            } else if (earlier !in words) break
            val key = NgramKey(op.prevWords.take(k), op.word)
            state.ngrams[key] = Stamp((state.ngrams[key]?.count ?: 0) + op.count, op.timestampMillis)
        }
    }

    /**
     * The state the native dictionary reaches when all of [dictionary] is written to an empty one: a word was typed at least
     * as often as the pairs that end in it add up to. This is what the phones are brought to, so that all of them hold
     * the very same thing and a repeated sync finds nothing left to do. Pairs after a word that is not known, or after a sentence start that cannot be recreated, are dropped.
     */
    fun normalize(dictionary: LearnedDictionary): LearnedDictionary {
        val canStart = dictionary.ngrams.keys.any { it.prevWords.firstOrNull() == BEGINNING_OF_SENTENCE }
        val known = dictionary.ngrams.filterKeys { key ->
            key.prevWords.withIndex().all { (i, w) ->
                if (w == BEGINNING_OF_SENTENCE) i == 0 || canStart else w in dictionary.words
            }
        }
        val cleaned = LearnedDictionary(dictionary.words, known)
        return simulate(LearnedDictionary(), plan(LearnedDictionary(), cleaned))
    }
}
