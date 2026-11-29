// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

fun word(count: Int, time: Long) = Stamp(count, time)

fun dict(words: Map<String, Stamp> = emptyMap(), ngrams: Map<NgramKey, Stamp> = emptyMap()) = LearnedDictionary(words, ngrams)

fun ngram(word: String, vararg prev: String) = NgramKey(prev.toList(), word)

/** A phone's learned words that behave like the native dictionary: an update adds the count and sets the time. */
class FakeLocalStore(initial: Map<String, LearnedDictionary> = emptyMap(), var ready: Boolean = true) : LearnedWordsStore {
    var dictionaries: MutableMap<String, LearnedDictionary> = initial.toMutableMap()
    var clearedAll = 0
    val cleared = mutableListOf<String>()
    val writes = mutableListOf<Pair<String, List<WriteOp>>>()
    /** Runs when the first write arrives, to play "the user deleted the words in the middle of a sync". */
    var onFirstWrite: (() -> Unit)? = null

    override fun readAll(): Map<String, LearnedDictionary>? = if (ready) dictionaries.toMap() else null

    override fun clearAll() {
        clearedAll++
        dictionaries.clear()
    }

    override fun clear(languageTag: String) {
        cleared += languageTag
        dictionaries.remove(languageTag)
    }

    override fun apply(languageTag: String, ops: List<WriteOp>) {
        writes += languageTag to ops
        onFirstWrite?.let { onFirstWrite = null; it() }
        dictionaries[languageTag] = LearnedWordsWritePlan.simulate(dictionaries[languageTag] ?: LearnedDictionary(), ops)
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
