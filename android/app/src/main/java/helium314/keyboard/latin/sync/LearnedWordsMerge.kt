// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

/**
 * Putting the learned words of two phones together. Every entry keeps the larger count and the later time of the two sides.
 * Taking the larger value (and not adding) is what makes syncing again and again harmless: the result never changes.
 */
object LearnedWordsMerge {
    fun merge(a: LearnedDictionary, b: LearnedDictionary): LearnedDictionary =
        LearnedDictionary(mergeStamps(a.words, b.words), mergeStamps(a.ngrams, b.ngrams))

    fun merge(a: LearnedData, b: LearnedData): LearnedData {
        val tags = a.dictionaries.keys + b.dictionaries.keys
        return LearnedData(
            resetEpochMillis = maxOf(a.resetEpochMillis, b.resetEpochMillis),
            dictionaries = tags.associateWith { merge(a.dictionaries[it] ?: LearnedDictionary(), b.dictionaries[it] ?: LearnedDictionary()) },
        )
    }

    /** Removes the words last used before [epochMillis], and the languages that have no word left. */
    fun dropOlderThan(data: LearnedData, epochMillis: Long): LearnedData {
        val kept = HashMap<String, LearnedDictionary>()
        for ((tag, d) in data.dictionaries) {
            val words = d.words.filterValues { it.lastUsedMillis >= epochMillis }
            val ngrams = d.ngrams.filterValues { it.lastUsedMillis >= epochMillis }
            if (words.isNotEmpty() || ngrams.isNotEmpty()) kept[tag] = LearnedDictionary(words, ngrams)
        }
        return data.copy(dictionaries = kept)
    }

    private fun <K> mergeStamps(a: Map<K, Stamp>, b: Map<K, Stamp>): Map<K, Stamp> {
        val result = HashMap<K, Stamp>(a)
        for ((key, theirs) in b) {
            val mine = result[key]
            result[key] = if (mine == null) theirs else Stamp(maxOf(mine.count, theirs.count), maxOf(mine.lastUsedMillis, theirs.lastUsedMillis))
        }
        return result
    }
}
