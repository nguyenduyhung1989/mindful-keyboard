// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.util.Locale

/**
 * First words of a sentence for the Vietnamese suggestion strip: shown when nothing is being typed and the cursor
 * is at the start of a sentence (empty field, after ". ", "! ", "? ", "… " or at the start of a line).
 *
 * Two sources, in this order:
 *  1. words the user typed at sentence starts before (the user history dictionary stores them with the
 *     beginning-of-sentence context, and tapping a starter teaches it too),
 *  2. [BUILT_IN], a short list of conversational starters.
 *
 * Words are kept lower case here, the keyboard's own capitalization (auto caps, shift) is applied afterwards,
 * so the strip shows "Dạ" exactly when the typed word would be capitalized.
 */
object SentenceStarters {
    /**
     * Everyday Vietnamese chat starters, best first. Chosen by hand for the register of Zalo / Messenger / SMS
     * conversations (answers, pronouns people use for themselves and others, greetings, common questions, time words).
     * It is NOT mined from the news corpus behind the main dictionary: that register has different sentence starts.
     * Entries with a space are two-word starters, they are offered as phrases and committed as two words.
     */
    val BUILT_IN: List<String> = listOf(
        "dạ", "vâng", "em", "anh", "chị", "ừ", "cảm ơn", "mình", "tôi", "con",
        "bạn", "có", "không", "vậy", "hôm nay", "chào", "thế", "mai", "ok", "sao",
        "ai", "khi nào", "à", "ơi", "xin chào", "chúc", "nhớ", "đang", "tối nay", "ngày mai",
    )

    /** Most starters put into the strip (the strip shows the first three or five, the rest is behind "more"). */
    const val MAX_STARTERS = 15

    /** How many characters before the cursor [isSentenceStart] needs to see. */
    const val LOOKBACK = 24

    private val TERMINATORS = setOf('.', '!', '?', '…')
    private val CLOSERS = setOf('"', '\'', ')', ']', '”', '’', '»', '*', '_')

    private fun isBlank(c: Char) = c == ' ' || c == '\t' || c == ' '

    /**
     * Whether the cursor is at the start of a sentence, given the text before it ([LOOKBACK] characters are enough).
     * True for an empty field, at the start of a line, and after `.` `!` `?` `…` followed by a space.
     * False in the middle of a sentence, and right after a terminator that has no space yet.
     * A null text means there is no connection to the field.
     */
    @JvmStatic
    fun isSentenceStart(textBeforeCursor: CharSequence?): Boolean {
        val text = textBeforeCursor ?: return false
        if (text.isEmpty()) return true
        val last = text[text.length - 1]
        if (last == '\n' || last == '\r') return true
        if (!isBlank(last)) return false
        var i = text.length - 1
        while (i >= 0 && isBlank(text[i])) i--
        if (i < 0) return text.length < LOOKBACK // only blanks: start of the field, unless the window is too short to tell
        if (text[i] == '\n' || text[i] == '\r') return true
        while (i >= 0 && text[i] in CLOSERS) i--
        return i >= 0 && text[i] in TERMINATORS
    }

    /**
     * Whether the fields that suggest words at all may get starters: normal text (no password, URL, email, number
     * field, nothing marked "no suggestions"), with next word predictions on.
     */
    @JvmStatic
    fun fieldAllows(nextWordPredictionsOn: Boolean, isGeneralTextInput: Boolean, shouldShowSuggestions: Boolean) =
        nextWordPredictionsOn && isGeneralTextInput && shouldShowSuggestions

    /** Starters are only for the Vietnamese subtype. */
    @JvmStatic
    fun isVietnamese(locale: Locale?) = locale?.language == "vi"

    /**
     * The final order: [learned] words first (best first), then the [BUILT_IN] ones, no word twice, at most [max].
     * A learned word that begins a built-in two-word starter ("cảm" of "cảm ơn", the first word of a tapped phrase)
     * stands for that phrase.
     */
    fun rank(learned: List<String>, locale: Locale, max: Int = MAX_STARTERS): List<String> {
        val result = LinkedHashSet<String>()
        for (word in learned) {
            val w = word.trim().lowercase(locale)
            if (w.isEmpty() || !w.all { it.isLetter() || it == ' ' }) continue
            val phrase = BUILT_IN.firstOrNull { it.startsWith("$w ") }
            result.add(phrase ?: w)
        }
        result.addAll(BUILT_IN)
        return result.take(max)
    }
}
