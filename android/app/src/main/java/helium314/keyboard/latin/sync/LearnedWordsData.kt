// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

/** In a list of previous words, this stands for "the start of a sentence" (a real word is never empty). */
const val BEGINNING_OF_SENTENCE = ""

/** How often a word (or word pair) was typed and when it was typed last, in milliseconds since 1970. */
data class Stamp(val count: Int, val lastUsedMillis: Long)

/** [prevWords] are the words typed before [word], the nearest one first. */
data class NgramKey(val prevWords: List<String>, val word: String)

/** What the keyboard learned for one language. */
data class LearnedDictionary(
    val words: Map<String, Stamp> = emptyMap(),
    val ngrams: Map<NgramKey, Stamp> = emptyMap(),
) {
    val isEmpty: Boolean get() = words.isEmpty() && ngrams.isEmpty()
}

/**
 * Everything that is kept in step between the phones: the learned words of every language (by language tag, like "vi")
 * and the time of the last "delete learned words" ([resetEpochMillis], 0 = never).
 */
data class LearnedData(
    val resetEpochMillis: Long,
    val dictionaries: Map<String, LearnedDictionary>,
)

/** One change to the native dictionary, see [LearnedWordsWritePlan]. */
data class WriteOp(val prevWords: List<String>, val word: String, val count: Int, val timestampMillis: Long)

/** Why a sync did not work, in the words the screen needs to pick its message and button. */
enum class SyncFailure {
    /** There is no network, or it dropped: try again. */
    NO_NETWORK,
    /** Google wants the user to sign in or agree again: only the screen may ask. */
    NEEDS_SIGN_IN,
    /** Google does not let this version of the app sign in (the app is not registered yet). */
    NOT_ALLOWED,
    /** Google Drive answered with an error: try again later. */
    SERVER,
    /** The file in Google Drive is not ours or from a newer version: it is left alone. */
    BAD_REMOTE_DATA,
    /** The keyboard has not loaded its words yet: try again later. */
    LOCAL_NOT_READY,
    /** The user deleted the learned words while the sync was running: try again. */
    CHANGED_DURING_SYNC,
    /** The words on this phone were not what the sync expected (read incompletely, or changed meanwhile): nothing is sent, try again. */
    LOCAL_WORDS_CHANGED,
    /** This phone cannot sign in to Google (no Google services, or Android too old). */
    NOT_AVAILABLE,
    OTHER,
}

class SyncException(val failure: SyncFailure, message: String, cause: Throwable? = null) : Exception(message, cause)
