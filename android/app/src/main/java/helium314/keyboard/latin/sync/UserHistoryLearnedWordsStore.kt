// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import android.content.Context
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.NgramContext.WordInfo
import helium314.keyboard.latin.dictionary.ExpandableBinaryDictionary
import helium314.keyboard.latin.makedict.WordProperty
import helium314.keyboard.latin.personalization.PersonalizationHelper
import java.util.Locale

/**
 * The words the keyboard learned by typing: the user history dictionary of every language, read and written through the
 * same objects the keyboard itself uses. This is the thin part that needs the native library (not covered by JVM tests);
 * everything it is given or hands out is plain data of [LearnedWordsData].
 */
class UserHistoryLearnedWordsStore(private val context: Context) : LearnedWordsStore {
    override fun readAll(): Map<String, LearnedDictionary>? {
        val result = HashMap<String, LearnedDictionary>()
        for (tag in languageTags()) {
            val properties = dictionary(tag).getAllWordPropertiesForSync(READ_TIMEOUT_MILLIS) ?: return null
            result[tag] = toLearnedDictionary(properties.asList())
        }
        return result
    }

    override fun clearAll() {
        for (tag in languageTags()) clear(tag)
    }

    override fun clear(languageTag: String) {
        if (!dictionary(languageTag).clearAndWaitForSync(WRITE_TIMEOUT_MILLIS))
            throw SyncException(SyncFailure.LOCAL_NOT_READY, "Could not empty the learned words of $languageTag")
    }

    override fun apply(languageTag: String, ops: List<WriteOp>) {
        if (ops.isEmpty()) return
        val dictionary = dictionary(languageTag)
        // in small steps, so that typing is not held up for long: every step takes the dictionary's write lock once
        val chunks = ops.chunked(CHUNK_SIZE)
        chunks.forEachIndexed { index, chunk ->
            val contexts = Array(chunk.size) { toNgramContext(chunk[it].prevWords) }
            val words = Array(chunk.size) { chunk[it].word }
            val counts = IntArray(chunk.size) { chunk[it].count }
            val seconds = IntArray(chunk.size) { toSeconds(chunk[it].timestampMillis) }
            val last = index == chunks.lastIndex
            if (!dictionary.updateEntriesInOrderForSync(contexts, words, counts, seconds, last, WRITE_TIMEOUT_MILLIS))
                throw SyncException(SyncFailure.LOCAL_NOT_READY, "Could not write the learned words of $languageTag")
        }
    }

    private fun dictionary(languageTag: String): ExpandableBinaryDictionary =
        PersonalizationHelper.getUserHistoryDictionary(context, Locale.forLanguageTag(languageTag))

    /** The languages that have a file of learned words ("UserHistoryDictionary.<language tag>.dict") or have them loaded right now. */
    private fun languageTags(): List<String> {
        val fromFiles = context.filesDir?.listFiles().orEmpty()
            .map { it.name }
            .filter { it.startsWith(FILE_PREFIX) && it.endsWith(FILE_SUFFIX) && it.length > FILE_PREFIX.length + FILE_SUFFIX.length }
            .map { it.substring(FILE_PREFIX.length, it.length - FILE_SUFFIX.length) }
        val loaded = PersonalizationHelper.getLoadedUserHistoryLocales().map { it.toLanguageTag() }
        return (fromFiles + loaded).distinct().sorted()
    }

    companion object {
        private const val FILE_PREFIX = "UserHistoryDictionary."
        private const val FILE_SUFFIX = ".dict"
        private const val READ_TIMEOUT_MILLIS = 30_000L
        private const val WRITE_TIMEOUT_MILLIS = 30_000L
        private const val CHUNK_SIZE = 200

        private fun toSeconds(millis: Long): Int = (millis / 1000).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

        private fun toNgramContext(prevWords: List<String>): NgramContext =
            if (prevWords.isEmpty()) NgramContext.EMPTY_PREV_WORDS_INFO
            else NgramContext(*prevWords.map { if (it == BEGINNING_OF_SENTENCE) WordInfo.BEGINNING_OF_SENTENCE_WORD_INFO else WordInfo(it) }.toTypedArray())

        /** Words and word pairs (a word with count 0 is kept: pairs need it) with the number of times typed and the time of the last time (the native dictionary counts seconds). */
        fun toLearnedDictionary(properties: List<WordProperty>): LearnedDictionary {
            val words = HashMap<String, Stamp>()
            val ngrams = HashMap<NgramKey, Stamp>()
            for (p in properties) {
                if (!p.mIsBeginningOfSentence && !p.mIsNotAWord && p.mWord.isNotEmpty()) {
                    stampOf(p.mProbabilityInfo.mCount, p.mProbabilityInfo.mTimestamp)?.let { words[p.mWord] = it }
                }
                for (ngram in p.mNgrams.orEmpty()) {
                    val context = ngram.mNgramContext
                    val prev = (1..context.prevWordCount).map { n ->
                        if (context.isNthPrevWordBeginningOfSentence(n)) BEGINNING_OF_SENTENCE
                        else context.getNthPrevWord(n)?.toString()?.takeIf { it.isNotEmpty() }
                    }
                    val target = ngram.mTargetWord
                    if (prev.isEmpty() || target.mWord.isEmpty() || prev.any { it == null }) continue
                    stampOf(target.mProbabilityInfo.mCount, target.mProbabilityInfo.mTimestamp)?.let { ngrams[NgramKey(prev.filterNotNull(), target.mWord)] = it }
                }
            }
            return LearnedDictionary(words, ngrams)
        }

        private fun stampOf(count: Int, timestampSeconds: Int): Stamp? =
            if (count < 0 || timestampSeconds < 0) null else Stamp(count, timestampSeconds * 1000L)
    }
}
