// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.content.Context
import java.io.Reader

/**
 * Reads the mood of a message with a word list (assets/mindful/mood_lexicon.tsv, format in its header).
 *
 * How a text is read, in plain words:
 *  1. Normalize (NFC), lower case, cut into syllables at spaces and punctuation, collapse stretched letters
 *     (counted as emphasis). Laughter ("haha", "kkk") is spotted before the collapse, or "kkk" would become a negator.
 *  2. Match phrases of up to 4 syllables, longest first. Text typed without accents also matches (the accent-free key).
 *     A phrase marked A never matches that way, one marked B only when an intensifier sits next to it.
 *  3. A mood word counts its weight, plus the intensifiers next to it, minus diminishers, plus a step for ALL CAPS and
 *     for stretched letters. A negator just before it (within its reach) cancels it. Examples are in the word list header.
 *  4. Per mood: the strongest word counts in full, every further word half. "!!!" adds a step, laughter takes one off
 *     the negative moods. The strongest negative mood wins, unless the positive score is at least a full step higher.
 *  5. The score becomes the level: from 0.5 level 1, from 2.0 level 2, from 3.0 level 3.
 *
 * Thread-safe: the parsed list is never changed after construction and every call works on its own local state.
 * The text is never stored or logged.
 */
class LexiconMoodScorer(lexiconTsv: String) : EmotionScorer {
    constructor(reader: Reader) : this(reader.use { it.readText() })

    private val lexicon = MoodLexicon.parse(lexiconTsv)

    private class Tok(
        val norm: String,
        val plain: String,
        /** [norm] with doubled letters merged, null when there are none. */
        val alt: String?,
        val clause: Int,
        val caps: Boolean,
        val elongated: Boolean,
    ) {
        val accented: Boolean get() = plain !== norm
    }

    private class Scan(val tokens: List<Tok>, val laughs: Int, val exclaims: Boolean, val hasAccents: Boolean, val lower: String)

    private class Item(val entry: LexEntry, val start: Int, val end: Int, val unaccented: Boolean) {
        var claimed = false
    }

    override fun score(text: String): MoodReading {
        if (text.isBlank()) return MoodReading.NONE
        val scan = scan(text)
        val tokens = scan.tokens
        val n = tokens.size
        val cover = IntArray(n) { -1 }
        val items = ArrayList<Item>()
        var laughs = scan.laughs
        var i = 0
        while (i < n) {
            val item = lookup(scan, i)
            if (item == null) {
                i++
                continue
            }
            for (k in item.start until item.end) cover[k] = items.size
            items.add(item)
            if (item.entry.kind == EntryKind.LAUGH) laughs++
            i = item.end
        }
        for (marker in lexicon.laughRaw) if (containsMarker(scan.lower, marker)) laughs++

        // strengths of each mood word found, per mood
        val strengths = Array(MOODS.size) { ArrayList<Float>(4) }
        for (item in items) {
            val mood = item.entry.kind.mood ?: continue
            val s = strength(item, tokens, cover, items) ?: continue
            strengths[MOODS.indexOf(mood)].add(s)
        }
        val totals = FloatArray(MOODS.size)
        for (m in MOODS.indices) {
            val list = strengths[m]
            if (list.isEmpty()) continue
            var best = 0f
            var sum = 0f
            for (s in list) { sum += s; if (s > best) best = s }
            var total = best + OTHER_WORDS_SHARE * (sum - best)
            if (scan.exclaims) total += EXCLAIM_BONUS
            totals[m] = total
        }
        var negBest = -1
        for (m in 0 until NEGATIVE_MOODS) {
            if (totals[m] <= 0f) continue
            if (laughs > 0) totals[m] = maxOf(0f, totals[m] - LAUGH_DISCOUNT)
            if (totals[m] >= LEVEL1_MIN && (negBest < 0 || totals[m] > totals[negBest])) negBest = m
        }
        val neg = if (negBest >= 0) totals[negBest] else 0f
        val pos = totals[POSITIVE_INDEX]
        return when {
            negBest >= 0 && pos - neg < POSITIVE_LEAD -> MoodReading(MOODS[negBest], level(neg))
            pos >= LEVEL1_MIN -> MoodReading(Mood.POSITIVE, level(pos))
            else -> MoodReading.NONE
        }
    }

    private fun level(score: Float) = when {
        score >= LEVEL3_MIN -> 3
        score >= LEVEL2_MIN -> 2
        else -> 1
    }

    /** The strength of one mood word after negation, intensifiers, caps and stretching; null when it does not count. */
    private fun strength(item: Item, tokens: List<Tok>, cover: IntArray, items: List<Item>): Float? {
        val e = item.entry
        if (isNegated(item, tokens, cover, items)) return null
        var lexical = 0f
        var hasBoost = false
        // modifiers before the word (closest first), then after it; each modifier serves one word only
        var p = item.start - 1
        var steps = 0
        while (p >= 0 && steps < BOOST_WINDOW_BEFORE && tokens[p].clause == tokens[item.start].clause) {
            val ci = cover[p]
            if (ci >= 0) {
                val other = items[ci]
                if (other.entry.kind.mood != null) break
                if (!other.claimed && other.end <= item.start && !other.entry.postOnly) {
                    if (other.entry.kind == EntryKind.BOOST) { other.claimed = true; lexical += other.entry.value; hasBoost = true }
                    else if (other.entry.kind == EntryKind.DIM) { other.claimed = true; lexical -= other.entry.value }
                }
                p = other.start - 1
                steps += other.end - other.start
            } else {
                p--
                steps++
            }
        }
        p = item.end
        steps = 0
        while (p < tokens.size && steps < BOOST_WINDOW_AFTER && tokens[p].clause == tokens[item.start].clause) {
            val ci = cover[p]
            if (ci >= 0) {
                val other = items[ci]
                if (other.entry.kind.mood != null) break
                if (!other.claimed && other.start >= item.end && !other.entry.preOnly) {
                    if (other.entry.kind == EntryKind.BOOST) { other.claimed = true; lexical += other.entry.value; hasBoost = true }
                    else if (other.entry.kind == EntryKind.DIM) { other.claimed = true; lexical -= other.entry.value }
                }
                p = other.end
                steps += other.end - other.start
            } else {
                p++
                steps++
            }
        }
        if (e.needsBoostUnaccented && item.unaccented && !hasBoost) return null
        lexical = lexical.coerceIn(-MAX_LEXICAL_BOOST, MAX_LEXICAL_BOOST)
        var extra = 0f
        for (k in item.start until item.end) {
            if (tokens[k].caps) { extra += CAPS_BONUS; break }
        }
        for (k in item.start until item.end) {
            if (tokens[k].elongated) { extra += ELONGATION_BONUS; break }
        }
        val s = e.value + (lexical + extra).coerceAtMost(MAX_MODIFIERS)
        return if (s >= LEVEL1_MIN) s else null
    }

    private fun isNegated(item: Item, tokens: List<Tok>, cover: IntArray, items: List<Item>): Boolean {
        var p = item.start - 1
        var steps = 0
        val clause = tokens[item.start].clause
        while (p >= 0 && steps < MAX_NEGATOR_REACH && tokens[p].clause == clause) {
            val ci = cover[p]
            if (ci >= 0) {
                val other = items[ci]
                if (other.entry.kind == EntryKind.NEGATOR) {
                    if (item.start - other.end < other.entry.value.toInt()) return true
                } else if (other.entry.kind.mood != null) return false
            }
            p--
            steps++
        }
        return false
    }

    /** The longest phrase that starts at token [at], or null. */
    private fun lookup(scan: Scan, at: Int): Item? {
        val tokens = scan.tokens
        val first = tokens[at]
        var longest = maxOf(lexicon.startLengths[first.norm] ?: 0, lexicon.startLengths[first.plain] ?: 0)
        val alt = first.alt
        if (alt != null) longest = maxOf(longest, lexicon.startLengths[alt] ?: 0, lexicon.startLengths[MoodText.strip(alt)] ?: 0)
        if (longest == 0) return null
        var maxLen = minOf(longest, tokens.size - at)
        for (k in 1 until maxLen) {
            if (tokens[at + k].clause != first.clause) { maxLen = k; break }
        }
        val clauseStart = at == 0 || tokens[at - 1].clause != first.clause
        for (len in maxLen downTo 1) {
            val hit = find(scan, at, len, clauseStart) ?: continue
            val e = hit.entry
            if (e.neverUnaccented && hit.unaccented) continue
            return hit
        }
        return null
    }

    private fun find(scan: Scan, at: Int, len: Int, clauseStart: Boolean): Item? {
        val tokens = scan.tokens
        val exactKey = join(tokens, at, len, false)
        var e = (if (clauseStart) lexicon.exact["^$exactKey"] else null) ?: lexicon.exact[exactKey]
        if (e != null) return Item(e, at, at + len, !scan.hasAccents && e.plainPhrase)
        var allPlain = true
        for (k in at until at + len) if (tokens[k].accented) { allPlain = false; break }
        val plainKey = if (allPlain) exactKey else join(tokens, at, len, true)
        e = (if (clauseStart) lexicon.stripped["^$plainKey"] else null)?.takeIf { sameSyllables(it, tokens, at, len) }
            ?: lexicon.stripped[plainKey]?.takeIf { sameSyllables(it, tokens, at, len) }
        if (e != null) return Item(e, at, at + len, true)
        val alt = tokens[at].alt
        if (len == 1 && alt != null) {
            e = (if (clauseStart) lexicon.exact["^$alt"] else null) ?: lexicon.exact[alt]
            if (e != null) return Item(e, at, at + 1, !scan.hasAccents && e.plainPhrase)
        }
        return null
    }

    /** Every typed syllable is either the written one or has no accents at all (a half accented phrase is fine). */
    private fun sameSyllables(e: LexEntry, tokens: List<Tok>, at: Int, len: Int): Boolean {
        if (e.syllables.size != len) return false
        for (k in 0 until len) {
            val t = tokens[at + k]
            if (t.norm != e.syllables[k] && t.accented) return false
        }
        return true
    }

    private fun join(tokens: List<Tok>, at: Int, len: Int, plain: Boolean): String {
        if (len == 1) return if (plain) tokens[at].plain else tokens[at].norm
        val sb = StringBuilder()
        for (k in at until at + len) {
            if (k > at) sb.append(' ')
            sb.append(if (plain) tokens[k].plain else tokens[k].norm)
        }
        return sb.toString()
    }

    /** Whether [marker] (a symbol string like "=))" or ":v") stands in [lower], not glued to a letter. */
    private fun containsMarker(lower: String, marker: String): Boolean {
        var from = 0
        while (true) {
            val at = lower.indexOf(marker, from)
            if (at < 0) return false
            val before = if (at > 0) lower[at - 1] else ' '
            val afterIdx = at + marker.length
            val after = if (afterIdx < lower.length) lower[afterIdx] else ' '
            val beforeOk = !marker[0].isLetter() || !before.isLetterOrDigit()
            if (beforeOk && !after.isLetter()) return true
            from = at + 1
        }
    }

    private fun scan(text: String): Scan {
        val capped = if (text.length > MAX_CHARS) text.substring(text.length - MAX_CHARS) else text
        val src = MoodText.nfc(capped)
        val tokens = ArrayList<Tok>(32)
        val word = StringBuilder(24)
        var letters = 0
        var uppers = 0
        var clause = 0
        var laughs = 0
        var bangRun = 0
        var exclaims = false
        var hasAccents = false

        fun flush() {
            if (word.isEmpty()) return
            var start = 0
            var end = word.length
            while (start < end && word[start] == '\'') start++
            while (end > start && word[end - 1] == '\'') end--
            if (end > start) {
                val raw = word.substring(start, end)
                val collapsed = collapseRuns(raw, 3)
                val elongated = collapsed !== raw
                if (isLaughter(raw) || (elongated && collapsed.length >= 4 && isLaughter(collapsed))) {
                    laughs++
                } else {
                    val plain = MoodText.strip(collapsed)
                    if (plain !== collapsed) hasAccents = true
                    val alt = collapseRuns(collapsed, 2).takeIf { it !== collapsed }
                    tokens.add(Tok(collapsed, plain, alt, clause, letters >= 3 && uppers == letters, elongated))
                }
            }
            word.setLength(0)
            letters = 0
            uppers = 0
        }

        var i = 0
        while (i < src.length) {
            val cp = src.codePointAt(i)
            val width = Character.charCount(cp)
            if (cp == '!'.code) {
                bangRun++
                if (bangRun >= EXCLAIM_MIN_RUN) exclaims = true
            } else {
                bangRun = 0
            }
            val c = if (width == 1) src[i] else ' '
            when {
                width == 1 && (Character.isLetterOrDigit(c) || c == '\'' || c == '’') -> {
                    if (Character.isLetter(c)) {
                        letters++
                        if (Character.isUpperCase(c)) uppers++
                    }
                    word.append(if (c == '’') '\'' else Character.toLowerCase(c))
                }
                width == 1 && word.isNotEmpty() && Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> word.append(c)
                else -> {
                    flush()
                    if (width == 1 && isBreak(c)) clause++
                    else if (cp >= 0x10000 || Character.getType(cp) == Character.OTHER_SYMBOL.toInt()) {
                        val s = String(Character.toChars(cp))
                        tokens.add(Tok(s, s, null, clause, false, false))
                    }
                }
            }
            i += width
        }
        flush()
        val needsLower = lexicon.laughRaw.isNotEmpty()
        return Scan(tokens, laughs, exclaims, hasAccents, if (needsLower) src.lowercase() else "")
    }

    private fun isBreak(c: Char) = when (c) {
        '.', ',', ';', ':', '!', '?', '…', '(', ')', '"', '“', '”', '\n', '\r' -> true
        else -> false
    }

    /** [s] with every run of [min] or more equal letters cut to one letter; returns [s] itself when there is none. */
    private fun collapseRuns(s: String, min: Int): String {
        var out: StringBuilder? = null
        var i = 0
        while (i < s.length) {
            val c = s[i]
            var j = i + 1
            while (j < s.length && s[j] == c) j++
            if (c.isLetter() && j - i >= min) {
                if (out == null) out = StringBuilder(s.length).append(s, 0, i)
                out.append(c)
            } else out?.append(s, i, j)
            i = j
        }
        return out?.toString() ?: s
    }

    /** "haha", "hihihi", "ahihi", "kaka", "kk", "kkk": a short unit repeated, with at most a leading "a". */
    private fun isLaughter(w: String): Boolean {
        if (w.length < 2) return false
        for (unit in LAUGH_UNITS) {
            if (repeats(w, 0, unit)) return true
            if (unit.length == 2 && w[0] == 'a' && repeats(w, 1, unit)) return true
        }
        return false
    }

    private fun repeats(w: String, from: Int, unit: String): Boolean {
        val total = w.length - from
        if (total < unit.length * 2 || total % unit.length != 0) return false
        for (k in 0 until total) if (w[from + k] != unit[k % unit.length]) return false
        return true
    }

    companion object {
        const val ASSET_PATH = "mindful/mood_lexicon.tsv"

        /** Only the last this many characters of a text are read (the caller passes about 500). */
        const val MAX_CHARS = 1000

        /** A mood needs at least this score to count (level 1). */
        const val LEVEL1_MIN = 0.5f
        /** Score from which a reading is "clear" (level 2, the nudge level). */
        const val LEVEL2_MIN = 2.0f
        /** Score from which a reading is "strong" (level 3). */
        const val LEVEL3_MIN = 3.0f
        /** Every mood word after the strongest one counts this share of its strength. */
        const val OTHER_WORDS_SHARE = 0.5f
        /** Added to a mood when the text has a run of [EXCLAIM_MIN_RUN] or more "!". */
        const val EXCLAIM_BONUS = 0.5f
        const val EXCLAIM_MIN_RUN = 3
        /** Taken off every negative mood when the text laughs (word, symbol or emoji markers): one level. */
        const val LAUGH_DISCOUNT = 1.0f
        /** Added to a mood word written in ALL CAPS (3+ letters) and to one written with stretched letters. */
        const val CAPS_BONUS = 0.5f
        const val ELONGATION_BONUS = 0.5f
        /** The intensifiers and diminishers of one word together can move it by at most this much. */
        const val MAX_LEXICAL_BOOST = 1.0f
        /** Intensifiers, caps and stretching of one word together can add at most this much. */
        const val MAX_MODIFIERS = 1.5f
        /** Positive wins over the strongest negative mood only when it is at least this much higher. */
        const val POSITIVE_LEAD = 1.0f

        private const val BOOST_WINDOW_BEFORE = 2
        private const val BOOST_WINDOW_AFTER = 3
        private const val MAX_NEGATOR_REACH = 3

        private val MOODS = arrayOf(Mood.ANGRY, Mood.SAD, Mood.STRESSED, Mood.POSITIVE)
        private const val NEGATIVE_MOODS = 3
        private const val POSITIVE_INDEX = 3
        private val LAUGH_UNITS = arrayOf("ha", "hi", "he", "ho", "hu", "ka", "ke", "ki", "hj", "hx", "k")

        @Volatile private var shared: LexiconMoodScorer? = null

        /**
         * The scorer built from the bundled word list, loaded once. Reads the asset, so call it off the main thread.
         * Throws if the asset is missing or malformed (the unit tests guard the file).
         */
        @JvmStatic
        fun fromAssets(context: Context): LexiconMoodScorer = shared ?: synchronized(this) {
            shared ?: context.applicationContext.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8)
                .use { LexiconMoodScorer(it) }.also { shared = it }
        }
    }
}
