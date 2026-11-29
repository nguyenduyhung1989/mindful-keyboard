// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

fun word(count: Int, time: Long) = Stamp(count, time)

fun dict(words: Map<String, Stamp> = emptyMap(), ngrams: Map<NgramKey, Stamp> = emptyMap()) = LearnedDictionary(words, ngrams)

fun ngram(word: String, vararg prev: String) = NgramKey(prev.toList(), word)

/** A phone's learned words that behave like the native dictionary: an update adds the count and sets the time. */
class FakeLocalStore(initial: Map<String, LearnedDictionary> = emptyMap(), var ready: Boolean = true) : LearnedWordsStore {
    var dictionaries: MutableMap<String, LearnedDictionary> = initial.toMutableMap()
    var clearedAll = 0
    val writes = mutableListOf<Pair<String, List<WriteOp>>>()
    /** Runs when the first write arrives, to play "the user deleted the words in the middle of a sync". */
    var onFirstWrite: (() -> Unit)? = null

    /** Plays "the first read returned fewer entries than the dictionary really holds". Used once. */
    var partialFirstRead: ((Map<String, LearnedDictionary>) -> Map<String, LearnedDictionary>)? = null
    /** Plays "the native dictionary lost an entry while writing": removes these words after every write. */
    var loseWordsOnWrite: Set<String> = emptySet()

    override fun readAll(): Map<String, LearnedDictionary>? {
        if (!ready) return null
        val all = dictionaries.toMap()
        partialFirstRead?.let { partialFirstRead = null; return it(all) }
        return all
    }

    override fun clearAll() {
        clearedAll++
        dictionaries.clear()
    }

    override fun apply(languageTag: String, ops: List<WriteOp>) {
        writes += languageTag to ops
        onFirstWrite?.let { onFirstWrite = null; it() }
        val written = LearnedWordsWritePlan.simulate(dictionaries[languageTag] ?: LearnedDictionary(), ops)
        dictionaries[languageTag] = written.copy(words = written.words.filterKeys { it !in loseWordsOnWrite })
    }
}

class FakeRemoteStore(var bytes: ByteArray? = null) : RemoteStore {
    var writes = 0
    var deleted = 0
    var readFailure: SyncException? = null
    var writeFailure: SyncException? = null

    override fun read(): ByteArray? {
        readFailure?.let { throw it }
        return bytes
    }

    override fun write(bytes: ByteArray) {
        writeFailure?.let { throw it }
        writes++
        this.bytes = bytes
    }

    override fun delete() {
        deleted++
        bytes = null
    }

    fun data(): LearnedData? = bytes?.let { LearnedWordsCodec.decode(it) }
}
