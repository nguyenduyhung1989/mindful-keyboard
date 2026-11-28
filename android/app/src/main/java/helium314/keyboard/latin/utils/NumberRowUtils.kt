// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import helium314.keyboard.event.VietnameseConfig

/** The three choices of the number row setting ("Luôn hiện / Tự động theo kích thước màn hình / Luôn ẩn"). */
enum class NumberRowMode(val pref: String) {
    ALWAYS("always"), AUTO("auto"), NEVER("never");

    companion object {
        fun fromPref(value: String?): NumberRowMode = entries.firstOrNull { it.pref == value } ?: AUTO

        /** Mode to use, given the new mode preference and the boolean preference of older versions (null if never set). */
        fun resolve(modePref: String?, legacyShowNumberRow: Boolean?): NumberRowMode {
            if (modePref != null) return fromPref(modePref)
            return when (legacyShowNumberRow) {
                true -> ALWAYS
                false -> NEVER
                null -> AUTO
            }
        }

        /** Screen height (dp) from which the automatic mode shows the number row. */
        const val AUTO_MIN_HEIGHT_DP = 600

        /** Whether the number row is shown. [screenHeightDp] is the height of the current window in the current orientation. */
        fun showsNumberRow(mode: NumberRowMode, screenHeightDp: Int): Boolean = when (mode) {
            ALWAYS -> true
            NEVER -> false
            AUTO -> screenHeightDp >= AUTO_MIN_HEIGHT_DP
        }
    }
}

/** The "emoji list" (Danh sách biểu cảm): 10 emoji, one for each key 1 to 0 of the number row. */
object NumberRowEmojis {
    const val COUNT = 10
    const val SEPARATOR = " "
    val DEFAULT = listOf("😂", "😊", "😍", "😫", "😢", "😞", "😨", "😁", "👌", "👍")

    /** Reads the stored list; missing or blank entries are filled with the defaults. */
    fun parse(pref: String?): List<String> {
        val stored = pref?.split(SEPARATOR) ?: emptyList()
        return List(COUNT) { stored.getOrNull(it)?.takeIf { e -> e.isNotBlank() } ?: DEFAULT[it] }
    }

    fun serialize(emojis: List<String>): String =
        List(COUNT) { emojis.getOrNull(it)?.trim()?.takeIf { e -> e.isNotEmpty() } ?: DEFAULT[it] }.joinToString(SEPARATOR)

    /** The emoji for a number row key labeled with the digit [digit]; key 1 is the first, key 0 the tenth. */
    fun forDigit(emojis: List<String>, digit: Int): String? =
        if (digit in 0..9) emojis.getOrNull((digit + 9) % 10) else null

    /** First user-perceived character (grapheme cluster) of [input], or null if there is none. */
    fun firstGrapheme(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val iterator = java.text.BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val end = iterator.next()
        return text.substring(0, if (end == java.text.BreakIterator.DONE) text.length else end)
    }
}

/** The small marks shown on the number keys when VNI is used (Vietnamese keyboard, VNI typing method). */
object VniNumberHints {
    /** 1 sắc, 2 huyền, 3 hỏi, 4 ngã, 5 nặng, 6 mũ (â ê ô), 7 móc (ơ ư), 8 trăng (ă), 9 đ; 0 has no mark. */
    private val hints = mapOf(
        1 to "´", 2 to "`", 3 to "?", 4 to "~", 5 to ".",
        6 to "^", 7 to "ʼ", 8 to "˘", 9 to "đ",
    )

    fun forDigit(digit: Int): String? = hints[digit]

    /** VNI hints are only useful if the Vietnamese combiner is active and the typing method is VNI. */
    fun isActive(settingEnabled: Boolean, subtypeIsVietnamese: Boolean, inputType: Int): Boolean =
        settingEnabled && subtypeIsVietnamese && inputType == VietnameseConfig.INPUT_VNI
}

/** Label display for the "always uppercase" setting. */
object KeyLabelCase {
    /** Whether the label of this key may be displayed in uppercase (only plain letter keys of the alphabet keyboard). */
    fun isEligible(label: String?, isAlphabetKeyboard: Boolean, isNormalKeyBackground: Boolean): Boolean {
        if (label.isNullOrEmpty() || !isAlphabetKeyboard || !isNormalKeyBackground) return false
        return label.codePoints().allMatch { Character.isLetter(it) }
    }

    fun display(label: String, locale: java.util.Locale): String = label.uppercase(locale)
}
