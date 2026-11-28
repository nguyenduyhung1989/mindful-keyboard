// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

/** The three choices of "Hiển thị gợi ý từ": always, only in portrait orientation, never. */
enum class SuggestionDisplayMode(val pref: String) {
    ALWAYS("always"), PORTRAIT_ONLY("portrait"), NEVER("never");

    companion object {
        fun fromPref(value: String?): SuggestionDisplayMode = entries.firstOrNull { it.pref == value } ?: ALWAYS

        /** Mode to use, given the new mode preference and the on/off preference of older versions (null if never set). */
        fun resolve(modePref: String?, legacyShowSuggestions: Boolean?): SuggestionDisplayMode {
            if (modePref != null) return fromPref(modePref)
            return if (legacyShowSuggestions == false) NEVER else ALWAYS
        }

        /** Whether the suggestions are shown, [isPortrait] is the orientation of the current window. */
        fun showsSuggestions(mode: SuggestionDisplayMode, isPortrait: Boolean): Boolean = when (mode) {
            ALWAYS -> true
            PORTRAIT_ONLY -> isPortrait
            NEVER -> false
        }
    }
}

/** "Số từ gợi ý": how many suggestions the strip shows. */
enum class SuggestionCount(val pref: String) {
    AUTO("auto"), THREE("3"), FIVE("5");

    companion object {
        fun fromPref(value: String?): SuggestionCount = entries.firstOrNull { it.pref == value } ?: AUTO

        /** Screen width (dp) from which the automatic mode shows five suggestions (tablets, phones in landscape). */
        const val AUTO_MIN_WIDTH_DP = 600

        /** Number of suggestion slots in the strip. */
        fun slots(count: SuggestionCount, screenWidthDp: Int): Int = when (count) {
            THREE -> 3
            FIVE -> 5
            AUTO -> if (screenWidthDp >= AUTO_MIN_WIDTH_DP) 5 else 3
        }
    }
}

/** "Đánh dấu chữ đang viết": how the word that is being composed looks in the text field. */
enum class ComposingMark(val pref: String) {
    NONE("none"), COLOR("color"), UNDERLINE("underline");

    companion object {
        fun fromPref(value: String?): ComposingMark = entries.firstOrNull { it.pref == value } ?: NONE
    }
}

/** Color of the composing word with the mark "Đổi màu chữ" (readable on light and dark text fields). */
const val COMPOSING_MARK_COLOR = 0xFF1E88E5.toInt()

/**
 * Applies the composing word mark to the text that is set as composing text.
 * Text that already carries spans (e.g. the auto-correction underline) is left alone.
 * A span with the composing flag stops the framework from adding its own underline, so [ComposingMark.NONE]
 * uses a transparent background and [ComposingMark.COLOR] a text color; [ComposingMark.UNDERLINE] is the
 * framework's underline. Not all apps (web views, custom text fields) draw these spans.
 */
fun markComposingText(text: CharSequence, mark: ComposingMark): CharSequence {
    if (mark == ComposingMark.UNDERLINE || text.isEmpty()) return text
    if (text is android.text.Spanned && text.getSpans(0, text.length, Any::class.java).isNotEmpty()) return text
    val span: Any = if (mark == ComposingMark.COLOR) android.text.style.ForegroundColorSpan(COMPOSING_MARK_COLOR)
        else android.text.style.BackgroundColorSpan(android.graphics.Color.TRANSPARENT)
    val marked = android.text.SpannableString(text)
    marked.setSpan(span, 0, marked.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE or android.text.Spanned.SPAN_COMPOSING)
    return marked
}
