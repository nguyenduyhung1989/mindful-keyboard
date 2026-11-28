// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import java.text.Normalizer
import java.util.Locale

/**
 * Pure helpers for the Vietnamese suggestion strip (phrase completions and emoji), kept free of
 * dictionary and Android classes so they can be unit tested.
 */
object VietnameseSuggestions {
    /** Maximum number of phrase completions that are built for one typed word. */
    const val MAX_PHRASES = 4

    /** Maximum number of emojis put into the strip for one typed word. */
    const val MAX_EMOJIS = 5

    /** Fewest emoji a word needs to get a side slot of the strip next to its phrases. */
    const val MIN_EMOJIS_FOR_SIDE = 2

    /** Keyword of the emoji dictionary that has the laughing emoji (hihi is not a keyword itself). */
    const val LAUGHTER_KEYWORD = "hahaha"

    /**
     * Builds "word + most likely next word" phrases.
     *
     * @param typedWord the word the user is typing, only used to decide how the next word is cased
     * @param bases the words the phrases start with, best first, already cased like the typed word
     * @param nextWords returns the ranked next words (best first) for a base word
     *
     * The next word keeps the dictionary spelling ("Việt" stays capitalized, it is a name), except that
     * an all upper case typed word gives an all upper case phrase. Next words that are not made of letters
     * (punctuation, emoji), equal to the base word, or already offered are dropped. The ranking of
     * [nextWords] is kept, and the first base word fills the phrases first.
     */
    fun buildPhrases(
        typedWord: String,
        bases: List<String>,
        nextWords: (String) -> List<String>,
        locale: Locale,
        max: Int = MAX_PHRASES
    ): List<String> {
        val allUpper = isAllUpper(typedWord)
        val phrases = ArrayList<String>()
        val seen = HashSet<String>()
        for (base in bases.distinct()) {
            if (base.isEmpty()) continue
            for (next in nextWords(base)) {
                if (phrases.size >= max) return phrases
                if (next.isEmpty() || !next.all { it.isLetter() }) continue
                if (next.equals(base, ignoreCase = true)) continue
                val second = if (allUpper) next.uppercase(locale) else next
                val phrase = "$base $second"
                if (seen.add(phrase.lowercase(locale))) phrases.add(phrase)
            }
        }
        return phrases
    }

    /**
     * Words to look up in the emoji dictionary: the typed word, the laughing keyword for typed laughter
     * (hihi, hehe, hohoho -> [LAUGHTER_KEYWORD]) and the word the strip is built around (nguoi -> người).
     * Only keywords of the emoji dictionary are returned, so typing the beginning of a keyword
     * does not fill the strip with emoji.
     */
    fun emojiQueryWords(typedWord: String, centerWord: String?, isKeyword: (String) -> Boolean, locale: Locale): List<String> {
        val typed = typedWord.lowercase(locale)
        val candidates = listOfNotNull(typed, if (isLaughter(typed)) LAUGHTER_KEYWORD else null, centerWord?.lowercase(locale))
        return candidates.distinct().filter { it.isNotEmpty() && isKeyword(it) }
    }

    /** Typed laughter: ha, he, hi, ho or hu repeated at least twice (haha, hihihi, hohoho). */
    fun isLaughter(word: String): Boolean = LAUGHTER.matches(word)

    /**
     * Orders the side items of the strip. Phrases and emoji take turns (phrase, emoji, phrase, emoji...), so
     * that both kinds are visible when there are only two free slots, but only for a word with several emoji
     * ([MIN_EMOJIS_FOR_SIDE], like cười or yêu). A single emoji is a weak match (tiếng has one) and must not
     * push a phrase out of the strip, so it comes after the phrases.
     */
    fun <T> interleave(phrases: List<T>, emoji: List<T>): List<T> {
        if (emoji.isEmpty()) return phrases
        if (phrases.isEmpty()) return emoji
        if (emoji.size < MIN_EMOJIS_FOR_SIDE) return phrases + emoji
        val result = ArrayList<T>(phrases.size + emoji.size)
        for (i in 0 until maxOf(phrases.size, emoji.size)) {
            if (i < phrases.size) result.add(phrases[i])
            if (i < emoji.size) result.add(emoji[i])
        }
        return result
    }

    /** Removes the tone marks and shape marks: "người" -> "nguoi", "Đức" -> "Duc". */
    fun fold(word: String): String {
        val decomposed = Normalizer.normalize(word.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
        return decomposed.filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
    }

    private fun isAllUpper(word: String): Boolean {
        val letters = word.filter { it.isLetter() }
        return letters.length > 1 && letters.all { it.isUpperCase() }
    }

    private val LAUGHTER = Regex("^(h[aeiou])\\1+$")
}
