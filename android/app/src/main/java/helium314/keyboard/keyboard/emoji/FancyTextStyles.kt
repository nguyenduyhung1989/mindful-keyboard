// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

/**
 * Unicode "fancy text" styles for the "Aa" tab of the emoji palette.
 * Pure Kotlin on purpose (no Android classes), so the mappings can be unit tested on the JVM.
 *
 * Every style maps ASCII letters and digits to a single code point, and many of those are outside the BMP
 * (Mathematical Alphanumeric Symbols, enclosed alphanumerics). The few characters that are missing from the
 * Mathematical Alphanumeric block (script B, fraktur C, double-struck N, italic h, ...) live in the
 * Letterlike Symbols block, and are listed explicitly in the exception tables below.
 */
class FancyTextStyle internal constructor(
    val id: String,
    private val glyphs: Map<Char, Int>,
    /** characters which have exactly the style's letters, in tap order (A-Z, a-z, 0-9; only where the style has them) */
    val sourceChars: List<Char> = (('A'..'Z') + ('a'..'z') + ('0'..'9')).filter { it in glyphs },
) {
    /** the styled character for [c], or null if this style has none (e.g. no digits, no lower case) */
    fun map(c: Char): String? = glyphs[c]?.let { String(Character.toChars(it)) }

    fun codePoint(c: Char): Int? = glyphs[c]

    /** styled characters in tap order */
    val characters: List<String> get() = sourceChars.map { map(it)!! }

    /** short text shown on the style chooser, e.g. "Aa" in this style */
    val sample: String get() = if (map('A') != null) (map('A') ?: "") + (map('a') ?: "") else characters.take(2).joinToString("")
}

object FancyTextStyles {
    /** preference with the id of the style currently shown on the Aa tab; empty = show the style chooser */
    const val PREF_STYLE = "pref_mindful_fancy_text_style"

    /** key codes (plane 15 private use, never typed) of the selector keys on the Aa tab */
    const val KEY_CODE_BACK = 0xF0000
    private const val KEY_CODE_STYLE_BASE = 0xF0100

    @JvmStatic
    fun isSelectorCode(code: Int) = code == KEY_CODE_BACK || styleOfCode(code) != null

    @JvmStatic
    fun styleOfCode(code: Int): FancyTextStyle? = all.getOrNull(code - KEY_CODE_STYLE_BASE)

    fun codeOfStyle(style: FancyTextStyle) = KEY_CODE_STYLE_BASE + all.indexOf(style)

    fun byId(id: String?): FancyTextStyle? = if (id.isNullOrEmpty()) null else all.firstOrNull { it.id == id }

    private fun range(first: Char, last: Char, base: Int, exceptions: Map<Char, Int> = emptyMap()): Map<Char, Int> =
        (first..last).associateWith { base + (it - first) } + exceptions

    private fun letters(upper: Int?, lower: Int?, digit: Int? = null, exceptions: Map<Char, Int> = emptyMap()): Map<Char, Int> {
        val map = mutableMapOf<Char, Int>()
        if (upper != null) map += range('A', 'Z', upper)
        if (lower != null) map += range('a', 'z', lower)
        if (digit != null) map += range('0', '9', digit)
        map += exceptions
        return map
    }

    private fun fromString(first: Char, chars: String): Map<Char, Int> {
        val map = mutableMapOf<Char, Int>()
        var i = 0
        var c = first
        while (i < chars.length) {
            val cp = chars.codePointAt(i)
            map[c++] = cp
            i += Character.charCount(cp)
        }
        return map
    }

    // Letterlike Symbols holes of the Mathematical Alphanumeric Symbols block
    private val scriptExceptions = mapOf(
        'B' to 0x212C, 'E' to 0x2130, 'F' to 0x2131, 'H' to 0x210B, 'I' to 0x2110, 'L' to 0x2112, 'M' to 0x2133, 'R' to 0x211B,
        'e' to 0x212F, 'g' to 0x210A, 'o' to 0x2134,
    )
    private val frakturExceptions = mapOf('C' to 0x212D, 'H' to 0x210C, 'I' to 0x2111, 'R' to 0x211C, 'Z' to 0x2128)
    private val doubleStruckExceptions = mapOf(
        'C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124,
    )
    private val italicExceptions = mapOf('h' to 0x210E)

    private val circledDigits = mapOf('0' to 0x24EA) + range('1', '9', 0x2460)
    private val negativeCircledDigits = mapOf('0' to 0x24FF) + range('1', '9', 0x2776)

    val all: List<FancyTextStyle> = listOf(
        FancyTextStyle("bold", letters(0x1D400, 0x1D41A, 0x1D7CE)),
        FancyTextStyle("italic", letters(0x1D434, 0x1D44E, null, italicExceptions)),
        FancyTextStyle("bold_italic", letters(0x1D468, 0x1D482)),
        FancyTextStyle("script", letters(0x1D49C, 0x1D4B6, null, scriptExceptions)),
        FancyTextStyle("bold_script", letters(0x1D4D0, 0x1D4EA)),
        FancyTextStyle("fraktur", letters(0x1D504, 0x1D51E, null, frakturExceptions)),
        FancyTextStyle("bold_fraktur", letters(0x1D56C, 0x1D586)),
        FancyTextStyle("double_struck", letters(0x1D538, 0x1D552, 0x1D7D8, doubleStruckExceptions)),
        FancyTextStyle("sans", letters(0x1D5A0, 0x1D5BA, 0x1D7E2)),
        FancyTextStyle("sans_bold", letters(0x1D5D4, 0x1D5EE, 0x1D7EC)),
        FancyTextStyle("sans_italic", letters(0x1D608, 0x1D622)),
        FancyTextStyle("sans_bold_italic", letters(0x1D63C, 0x1D656)),
        FancyTextStyle("monospace", letters(0x1D670, 0x1D68A, 0x1D7F6)),
        FancyTextStyle("circled", letters(0x24B6, 0x24D0) + circledDigits),
        FancyTextStyle("negative_circled", letters(0x1F150, null) + negativeCircledDigits),
        FancyTextStyle("squared", letters(0x1F130, null)),
        FancyTextStyle("negative_squared", letters(0x1F170, null)),
        FancyTextStyle("fullwidth", letters(0xFF21, 0xFF41, 0xFF10)),
        // small capitals: only lower case source letters, there is no small capital Q in widely supported fonts (U+01EB is the closest)
        FancyTextStyle("small_caps", fromString('a', "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ")),
        // upside down: only lower case source letters
        FancyTextStyle("upside_down", fromString('a', "ɐqɔpǝɟƃɥᴉɾʞꞁɯuodbɹsʇnʌʍxʎz")),
    )
}
