// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FancyTextStylesTest {
    private val upper = ('A'..'Z').toList()
    private val lower = ('a'..'z').toList()
    private val digits = ('0'..'9').toList()
    private val digitNames = listOf("ZERO", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE")

    private fun style(id: String) = FancyTextStyles.byId(id) ?: error("no style $id")

    /** which source characters each style must provide */
    private val expectedSources = mapOf(
        "bold" to upper + lower + digits,
        "italic" to upper + lower,
        "bold_italic" to upper + lower,
        "script" to upper + lower,
        "bold_script" to upper + lower,
        "fraktur" to upper + lower,
        "bold_fraktur" to upper + lower,
        "double_struck" to upper + lower + digits,
        "sans" to upper + lower + digits,
        "sans_bold" to upper + lower + digits,
        "sans_italic" to upper + lower,
        "sans_bold_italic" to upper + lower,
        "monospace" to upper + lower + digits,
        "circled" to upper + lower + digits,
        "negative_circled" to upper + digits,
        "squared" to upper,
        "negative_squared" to upper,
        "fullwidth" to upper + lower + digits,
        "small_caps" to lower,
        "upside_down" to lower,
    )

    /** Unicode name prefix of the Mathematical Alphanumeric Symbols of each math style */
    private val mathPrefix = mapOf(
        "bold" to "MATHEMATICAL BOLD ",
        "italic" to "MATHEMATICAL ITALIC ",
        "bold_italic" to "MATHEMATICAL BOLD ITALIC ",
        "script" to "MATHEMATICAL SCRIPT ",
        "bold_script" to "MATHEMATICAL BOLD SCRIPT ",
        "fraktur" to "MATHEMATICAL FRAKTUR ",
        "bold_fraktur" to "MATHEMATICAL BOLD FRAKTUR ",
        "double_struck" to "MATHEMATICAL DOUBLE-STRUCK ",
        "sans" to "MATHEMATICAL SANS-SERIF ",
        "sans_bold" to "MATHEMATICAL SANS-SERIF BOLD ",
        "sans_italic" to "MATHEMATICAL SANS-SERIF ITALIC ",
        "sans_bold_italic" to "MATHEMATICAL SANS-SERIF BOLD ITALIC ",
        "monospace" to "MATHEMATICAL MONOSPACE ",
    )

    /** the characters that are missing in the Mathematical Alphanumeric Symbols block, and live in Letterlike Symbols */
    private val letterlikeHoles = mapOf(
        "italic" to "h",
        "script" to "BEFHILMRego",
        "fraktur" to "CHIRZ",
        "double_struck" to "CHNPQRZ",
    )

    @Test fun everyStyleHasExpectedCharacters() {
        assertEquals(expectedSources.keys, FancyTextStyles.all.map { it.id }.toSet())
        assertEquals(FancyTextStyles.all.size, FancyTextStyles.all.map { it.id }.toSet().size)
        for (style in FancyTextStyles.all)
            assertEquals(expectedSources.getValue(style.id), style.sourceChars, style.id)
    }

    @Test fun everyMappingIsOneAssignedCodePoint() {
        for (style in FancyTextStyles.all) {
            for (c in style.sourceChars) {
                val s = style.map(c)
                assertNotNull(s, "${style.id} $c")
                assertEquals(1, s.codePointCount(0, s.length), "${style.id} $c is not a single code point")
                val cp = s.codePointAt(0)
                assertTrue(Character.isValidCodePoint(cp), "${style.id} $c")
                assertEquals(cp, style.codePoint(c), "${style.id} $c")
                assertNotEquals(Character.UNASSIGNED, Character.getType(cp).toByte(), "${style.id} $c maps to unassigned U+${cp.toString(16)}")
                assertTrue(Character.isDefined(cp), "${style.id} $c")
                // small capitals and upside down text have no distinct x (and o, s, z), those stay as they are
                if (style.id != "small_caps" && style.id != "upside_down") assertNotEquals(c.code, cp, "${style.id} $c maps to itself")
                // outside the BMP it must be a complete surrogate pair
                assertEquals(if (cp > 0xFFFF) 2 else 1, s.length, "${style.id} $c")
                if (cp > 0xFFFF) assertTrue(Character.isHighSurrogate(s[0]) && Character.isLowSurrogate(s[1]), "${style.id} $c")
            }
        }
    }

    @Test fun charactersAreDistinct() {
        for (style in FancyTextStyles.all) {
            assertEquals(style.characters.size, style.characters.toSet().size, style.id)
            assertEquals(style.sourceChars.size, style.characters.size, style.id)
        }
    }

    @Test fun unmappedCharactersAreNull() {
        assertNull(style("script").map('0'))
        assertNull(style("squared").map('a'))
        assertNull(style("negative_squared").map('7'))
        assertNull(style("small_caps").map('A'))
        assertNull(style("bold").map('ê'))
        assertNull(style("bold").map(' '))
    }

    @Test fun unicodeNamesMatchTheSourceCharacter() {
        for (style in FancyTextStyles.all) {
            if (style.id == "small_caps" || style.id == "upside_down") continue // no systematic names
            for (c in style.sourceChars) {
                val cp = style.codePoint(c)!!
                val name = Character.getName(cp) ?: error("no name for ${style.id} $c")
                if (c.isDigit()) {
                    assertTrue(name.endsWith("DIGIT ${digitNames[c - '0']}"), "${style.id} $c: $name")
                } else if (style.id == "italic" && c == 'h') {
                    assertEquals(0x210E, cp) // PLANCK CONSTANT is the italic small h
                } else {
                    val kind = if (c.isUpperCase()) "CAPITAL" else "SMALL"
                    val regex = Regex("$kind( LATIN)?( LETTER)? ${c.uppercaseChar()}$")
                    assertTrue(regex.containsMatchIn(name), "${style.id} $c: $name")
                }
            }
        }
    }

    @Test fun mathStylesUseLetterlikeSymbolsOnlyForTheHoles() {
        for ((id, prefix) in mathPrefix) {
            val style = style(id)
            val holes = letterlikeHoles[id] ?: ""
            for (c in style.sourceChars) {
                val cp = style.codePoint(c)!!
                if (c in holes) {
                    assertTrue(cp in 0x2100..0x214F, "$id $c should be in Letterlike Symbols, is U+${cp.toString(16)}")
                } else {
                    assertTrue(cp in 0x1D400..0x1D7FF, "$id $c should be a Mathematical Alphanumeric Symbol, is U+${cp.toString(16)}")
                    assertTrue(Character.getName(cp)?.startsWith(prefix) == true, "$id $c: ${Character.getName(cp)}")
                }
            }
        }
    }

    @Test fun compatibilityDecompositionGivesTheSourceCharacter() {
        for (id in mathPrefix.keys + listOf("circled", "fullwidth", "squared")) {
            val style = style(id)
            for (c in style.sourceChars)
                assertEquals(c.toString(), Normalizer.normalize(style.map(c)!!, Normalizer.Form.NFKC), "$id $c")
        }
    }

    @Test fun knownValues() {
        assertEquals("𝐀", style("bold").map('A')) // U+1D400
        assertEquals("𝟎", style("bold").map('0'))
        assertEquals("ℎ", style("italic").map('h'))
        assertEquals("𝑎", style("italic").map('a'))
        assertEquals("ℬ", style("script").map('B'))
        assertEquals("ℯ", style("script").map('e'))
        assertEquals("𝒜", style("script").map('A'))
        assertEquals("ℭ", style("fraktur").map('C'))
        assertEquals("ℨ", style("fraktur").map('Z'))
        assertEquals("ℕ", style("double_struck").map('N'))
        assertEquals("ℝ", style("double_struck").map('R'))
        assertEquals("𝟘", style("double_struck").map('0'))
        assertEquals("𝙰", style("monospace").map('A')) // U+1D670
        assertEquals("Ⓐ", style("circled").map('A'))
        assertEquals("⓪", style("circled").map('0'))
        assertEquals("⑨", style("circled").map('9'))
        assertEquals("🅐", style("negative_circled").map('A')) // U+1F150
        assertEquals("❶", style("negative_circled").map('1'))
        assertEquals("🄰", style("squared").map('A')) // U+1F130
        assertEquals("🅰", style("negative_squared").map('A')) // U+1F170
        assertEquals("Ａ", style("fullwidth").map('A'))
        assertEquals("９", style("fullwidth").map('9'))
        assertEquals("ᴀ", style("small_caps").map('a'))
        assertEquals("ɐ", style("upside_down").map('a'))
    }

    @Test fun selectorCodes() {
        assertTrue(FancyTextStyles.isSelectorCode(FancyTextStyles.KEY_CODE_BACK))
        assertNull(FancyTextStyles.styleOfCode(FancyTextStyles.KEY_CODE_BACK))
        for (style in FancyTextStyles.all) {
            val code = FancyTextStyles.codeOfStyle(style)
            assertTrue(FancyTextStyles.isSelectorCode(code))
            assertEquals(style, FancyTextStyles.styleOfCode(code))
            assertTrue(style.sample.isNotEmpty())
        }
        assertTrue(!FancyTextStyles.isSelectorCode('a'.code))
        assertTrue(!FancyTextStyles.isSelectorCode(0x1F600))
        assertTrue(!FancyTextStyles.isSelectorCode(-1))
        assertNull(FancyTextStyles.byId(""))
        assertNull(FancyTextStyles.byId("nonsense"))
    }
}
