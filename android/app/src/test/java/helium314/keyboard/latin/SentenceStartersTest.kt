// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SentenceStartersTest {
    private val vi = Locale.forLanguageTag("vi")
    private val nl = Char(10) // newline, written like this so that no escape sequence is in the file
    private val quote = Char(34)

    @Test fun emptyFieldIsASentenceStart() {
        assertTrue(SentenceStarters.isSentenceStart(""))
        assertTrue(SentenceStarters.isSentenceStart("   "))
    }

    @Test fun noConnectionIsNoSentenceStart() {
        assertFalse(SentenceStarters.isSentenceStart(null))
    }

    @Test fun afterTerminatorAndSpace() {
        assertTrue(SentenceStarters.isSentenceStart("Chào bạn. "))
        assertTrue(SentenceStarters.isSentenceStart("Bạn khỏe không? "))
        assertTrue(SentenceStarters.isSentenceStart("Tuyệt vời! "))
        assertTrue(SentenceStarters.isSentenceStart("Thôi được… "))
        assertTrue(SentenceStarters.isSentenceStart("Chào bạn.  ")) // two spaces
        assertTrue(SentenceStarters.isSentenceStart("Anh nói ${quote}đi.$quote ")) // a closing quote after the dot
    }

    @Test fun afterNewline() {
        assertTrue(SentenceStarters.isSentenceStart("Chào bạn$nl"))
        assertTrue(SentenceStarters.isSentenceStart("Chào bạn, mình đi$nl"))
        assertTrue(SentenceStarters.isSentenceStart("Chào bạn$nl  "))
    }

    @Test fun notInTheMiddleOfASentence() {
        assertFalse(SentenceStarters.isSentenceStart("Chào bạn "))
        assertFalse(SentenceStarters.isSentenceStart("Chào bạn, "))
        assertFalse(SentenceStarters.isSentenceStart("Chào"))
        assertFalse(SentenceStarters.isSentenceStart("Chào bạn."), "no space after the dot yet")
        assertFalse(SentenceStarters.isSentenceStart("giá 3.5 "), "a decimal point is not a sentence end")
    }

    @Test fun onlyBlanksFillingTheWholeWindowAreNotKnownToBeTheStart() {
        assertFalse(SentenceStarters.isSentenceStart(" ".repeat(SentenceStarters.LOOKBACK)))
    }

    @Test fun fieldGate() {
        assertTrue(SentenceStarters.fieldAllows(true, true, true))
        assertFalse(SentenceStarters.fieldAllows(false, true, true), "next word predictions are off")
        assertFalse(SentenceStarters.fieldAllows(true, false, true), "password, URL, email, number field")
        assertFalse(SentenceStarters.fieldAllows(true, true, false), "field asks for no suggestions")
    }

    @Test fun vietnameseOnly() {
        assertTrue(SentenceStarters.isVietnamese(vi))
        assertFalse(SentenceStarters.isVietnamese(Locale.ENGLISH))
        assertFalse(SentenceStarters.isVietnamese(null))
    }

    @Test fun learnedStartersComeBeforeBuiltInOnes() {
        val ranked = SentenceStarters.rank(listOf("hihi", "alo"), vi)
        assertEquals(listOf("hihi", "alo"), ranked.take(2))
        assertEquals(SentenceStarters.BUILT_IN.take(SentenceStarters.MAX_STARTERS - 2), ranked.drop(2))
    }

    @Test fun noWordTwiceAndLimited() {
        val ranked = SentenceStarters.rank(listOf("vâng", "Dạ", "vâng"), vi)
        assertEquals(listOf("vâng", "dạ"), ranked.take(2))
        assertEquals(ranked.size, ranked.toSet().size)
        assertEquals(SentenceStarters.MAX_STARTERS, ranked.size)
        assertEquals(SentenceStarters.MAX_STARTERS, SentenceStarters.rank(emptyList(), vi).size)
        assertEquals(3, SentenceStarters.rank(emptyList(), vi, max = 3).size)
    }

    @Test fun withoutLearnedWordsTheBuiltInListIsUsed() {
        assertEquals(SentenceStarters.BUILT_IN.take(SentenceStarters.MAX_STARTERS), SentenceStarters.rank(emptyList(), vi))
    }

    @Test fun firstWordOfATappedPhraseStandsForThePhrase() {
        val ranked = SentenceStarters.rank(listOf("cảm"), vi)
        assertEquals("cảm ơn", ranked.first())
        assertEquals(1, ranked.count { it == "cảm ơn" })
    }

    @Test fun learnedWordsThatAreNoWordsAreIgnored() {
        assertEquals(SentenceStarters.BUILT_IN.first(), SentenceStarters.rank(listOf("😀", ",", "a1", ""), vi).first())
    }

    @Test fun builtInListIsSane() {
        assertTrue(SentenceStarters.BUILT_IN.size in 25..40)
        assertEquals(SentenceStarters.BUILT_IN.size, SentenceStarters.BUILT_IN.toSet().size)
        assertTrue(SentenceStarters.BUILT_IN.all { it == it.lowercase(vi) && it == it.trim() })
        assertTrue(listOf("dạ", "vâng", "cảm ơn", "hôm nay").all { it in SentenceStarters.BUILT_IN })
    }
}
