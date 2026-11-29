// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import kotlin.math.roundToInt

/** What a line of the word list is (see the header of assets/mindful/mood_lexicon.tsv). */
internal enum class EntryKind { ANGRY, SAD, STRESSED, POSITIVE, BOOST, DIM, NEGATOR, LAUGH, LAUGH_RAW, MASK;

    val mood: Mood? get() = when (this) {
        ANGRY -> Mood.ANGRY
        SAD -> Mood.SAD
        STRESSED -> Mood.STRESSED
        POSITIVE -> Mood.POSITIVE
        else -> null
    }
}

/** One word-list line. [phrase] has no leading '^'. */
internal class LexEntry(
    val phrase: String,
    val kind: EntryKind,
    val value: Float,
    val anchored: Boolean,
    val neverUnaccented: Boolean,
    val needsBoostUnaccented: Boolean,
    val preOnly: Boolean,
    val postOnly: Boolean,
) {
    val syllables: List<String> = phrase.split(' ')

    /** The phrase has no accent at all, so "typed the same" says nothing about whether the user typed accents. */
    val plainPhrase: Boolean = MoodText.strip(phrase) == phrase

    /** Two entries that share a stripped key are only allowed to when they mean the same thing. */
    fun sameMeaning(o: LexEntry) = kind == o.kind && value == o.value && neverUnaccented == o.neverUnaccented &&
        needsBoostUnaccented == o.needsBoostUnaccented && preOnly == o.preOnly && postOnly == o.postOnly
}

/**
 * The parsed word list: immutable after [parse], so it can be shared by any number of threads.
 * [exact] is keyed by the phrase as written ("^" in front for clause-start entries), [stripped] by its accent-free form.
 */
internal class MoodLexicon private constructor(
    val exact: Map<String, LexEntry>,
    val stripped: Map<String, LexEntry>,
    /** First syllable (as written and accent-free) -> longest phrase starting with it. */
    val startLengths: Map<String, Int>,
    val laughRaw: List<String>,
    val maxSyllables: Int,
    val size: Int,
) {
    companion object {
        const val MAX_PHRASE_SYLLABLES = 4
        const val MAX_MOOD_WEIGHT = 4f
        private val FLAGS_ALLOWED = setOf("A", "B", "PRE", "POST")

        /** Parses the TSV text; throws [IllegalArgumentException] naming the line number (never the line) when something is wrong. */
        fun parse(tsv: String): MoodLexicon {
            val exact = HashMap<String, LexEntry>()
            val stripped = HashMap<String, LexEntry>()
            val startLengths = HashMap<String, Int>()
            val laughRaw = ArrayList<String>()
            var maxSyllables = 1
            var size = 0
            var lineNo = 0
            for (rawLine in tsv.split('\n')) {
                lineNo++
                val line = rawLine.trimEnd('\r')
                if (line.isBlank() || line.startsWith("#")) continue
                fun fail(why: String): Nothing = throw IllegalArgumentException("mood lexicon line $lineNo: $why")
                val cols = line.split('\t')
                if (cols.size !in 3..4) fail("expected 3 or 4 tab separated columns, got ${cols.size}")
                var phrase = cols[0]
                val anchored = phrase.startsWith("^")
                if (anchored) phrase = phrase.substring(1)
                if (phrase.isEmpty()) fail("empty phrase")
                val kind = EntryKind.values().firstOrNull { it.name == cols[1] } ?: fail("unknown kind")
                val value = cols[2].toFloatOrNull() ?: fail("value is not a number")
                val flags = if (cols.size == 4) cols[3].split(',') else emptyList()
                if (flags.any { it !in FLAGS_ALLOWED }) fail("unknown flag")
                if ("A" in flags && "B" in flags) fail("flags A and B exclude each other")
                if (("PRE" in flags || "POST" in flags) && kind != EntryKind.BOOST && kind != EntryKind.DIM) fail("PRE/POST only for BOOST and DIM")
                if ("PRE" in flags && "POST" in flags) fail("flags PRE and POST exclude each other")
                if ("B" in flags && kind.mood == null) fail("flag B only for mood words")
                if ("A" in flags && kind == EntryKind.LAUGH_RAW) fail("flag A not for LAUGH_RAW")
                if (phrase != phrase.lowercase() || phrase != MoodText.nfc(phrase) || phrase != phrase.trim()) fail("phrase must be lower case, NFC and trimmed")
                if (kind == EntryKind.LAUGH_RAW) {
                    if (anchored) fail("LAUGH_RAW cannot be anchored")
                    if (phrase in laughRaw) fail("duplicate phrase")
                    laughRaw.add(phrase)
                    size++
                    continue
                }
                if (phrase.contains("  ") || phrase.any { it == '\t' }) fail("phrase has empty syllables")
                val syllableCount = phrase.count { it == ' ' } + 1
                if (syllableCount > MAX_PHRASE_SYLLABLES) fail("more than $MAX_PHRASE_SYLLABLES syllables")
                if (anchored && kind.mood == null) fail("'^' only for mood words")
                when {
                    kind.mood != null -> if (value < 0.25f || value > MAX_MOOD_WEIGHT || !isQuarter(value)) fail("mood weight must be 0.25..4 in steps of 0.25")
                    kind == EntryKind.BOOST || kind == EntryKind.DIM -> if (value <= 0f || value > 2f || !isQuarter(value)) fail("boost must be 0.25..2 in steps of 0.25")
                    kind == EntryKind.NEGATOR -> if (value != 1f && value != 2f && value != 3f) fail("negator reach must be 1, 2 or 3")
                    else -> Unit
                }
                val entry = LexEntry(phrase, kind, value, anchored, "A" in flags, "B" in flags, "PRE" in flags, "POST" in flags)
                val key = (if (anchored) "^" else "") + phrase
                if (exact.put(key, entry) != null) fail("duplicate phrase")
                val strippedKey = (if (anchored) "^" else "") + MoodText.strip(phrase)
                val clash = stripped[strippedKey]
                if (clash == null) stripped[strippedKey] = entry
                else if (!clash.sameMeaning(entry)) fail("accent-free form clashes with a different entry")
                val first = entry.syllables[0]
                for (key in arrayOf(first, MoodText.strip(first))) {
                    if ((startLengths[key] ?: 0) < syllableCount) startLengths[key] = syllableCount
                }
                if (syllableCount > maxSyllables) maxSyllables = syllableCount
                size++
            }
            return MoodLexicon(exact, stripped, startLengths, laughRaw, maxSyllables, size)
        }

        private fun isQuarter(v: Float) = v * 4f == (v * 4f).roundToInt().toFloat()
    }
}
