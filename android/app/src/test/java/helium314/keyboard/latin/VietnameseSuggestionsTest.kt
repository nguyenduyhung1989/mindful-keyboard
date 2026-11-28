// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.ComposingMark
import helium314.keyboard.latin.utils.SuggestionCount
import helium314.keyboard.latin.utils.SuggestionDisplayMode
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VietnameseSuggestionsTest {
    private val vi = Locale.forLanguageTag("vi")

    /** Fake bigram source: ranked next words, best first. */
    private val bigrams = mapOf(
        "tiếng" to listOf("anh", "Việt", "với", "nói", "nhất"),
        "Tiếng" to listOf("anh", "Việt"),
        "người" to listOf("dân", "ta", "người", "dùng", ",", "😀", "ta"),
        "xin" to listOf("lỗi", "phép"),
    )
    private fun next(base: String) = bigrams[base].orEmpty()

    @Test fun phrasesKeepTheRankingOfTheNextWords() {
        val phrases = VietnameseSuggestions.buildPhrases("tiếng", listOf("tiếng"), ::next, vi)
        assertEquals(listOf("tiếng anh", "tiếng Việt", "tiếng với", "tiếng nói"), phrases)
    }

    @Test fun phrasesAreLimited() {
        assertEquals(2, VietnameseSuggestions.buildPhrases("tiếng", listOf("tiếng"), ::next, vi, max = 2).size)
        assertTrue(VietnameseSuggestions.buildPhrases("tiếng", listOf("tiếng"), ::next, vi).size <= VietnameseSuggestions.MAX_PHRASES)
    }

    @Test fun noDuplicatesNoSelfPairsNoPunctuationNoEmoji() {
        val phrases = VietnameseSuggestions.buildPhrases("người", listOf("người"), ::next, vi)
        assertEquals(listOf("người dân", "người ta", "người dùng"), phrases)
    }

    @Test fun duplicatesAcrossBaseWordsAreRemoved() {
        val phrases = VietnameseSuggestions.buildPhrases("tieng", listOf("tiếng", "Tiếng"), ::next, vi)
        // "Tiếng anh" is the same phrase as "tiếng anh" when compared ignoring case: only the first base counts
        assertEquals(listOf("tiếng anh", "tiếng Việt", "tiếng với", "tiếng nói"), phrases)
    }

    @Test fun firstBaseWordFillsFirstThenTheNext() {
        val phrases = VietnameseSuggestions.buildPhrases("xin", listOf("xin", "tiếng"), ::next, vi, max = 3)
        assertEquals(listOf("xin lỗi", "xin phép", "tiếng anh"), phrases)
    }

    @Test fun capitalizationFollowsTheTypedWord() {
        // the base word arrives cased like the typed word, the next word keeps the dictionary spelling
        assertEquals(listOf("Tiếng anh", "Tiếng Việt"), VietnameseSuggestions.buildPhrases("Tiếng", listOf("Tiếng"), ::next, vi))
        // typed in all caps: everything is upper case
        assertEquals(listOf("TIẾNG ANH", "TIẾNG VIỆT"),
            VietnameseSuggestions.buildPhrases("TIẾNG", listOf("TIẾNG"), { listOf("anh", "Việt") }, vi))
        // a single typed capital letter is not "all caps"
        assertEquals(listOf("Ô anh"), VietnameseSuggestions.buildPhrases("Ô", listOf("Ô"), { listOf("anh") }, vi))
    }

    @Test fun noNextWordsNoPhrases() {
        assertTrue(VietnameseSuggestions.buildPhrases("abc", listOf("abc"), ::next, vi).isEmpty())
        assertTrue(VietnameseSuggestions.buildPhrases("abc", emptyList(), ::next, vi).isEmpty())
    }

    @Test fun foldRemovesToneAndShapeMarks() {
        assertEquals("nguoi", VietnameseSuggestions.fold("người"))
        assertEquals("Duc", VietnameseSuggestions.fold("Đức"))
        assertEquals("tieng", VietnameseSuggestions.fold("tiếng"))
        assertEquals("duong", VietnameseSuggestions.fold("đường"))
    }

    @Test fun laughterIsRecognized() {
        for (word in listOf("haha", "hahaha", "hihi", "hihihihi", "hehe", "hoho", "huhu"))
            assertTrue(VietnameseSuggestions.isLaughter(word), word)
        for (word in listOf("ha", "hà", "hai", "hạ", "hahai", "tiếng", "kaka", "hahe"))
            assertFalse(VietnameseSuggestions.isLaughter(word), word)
    }

    // the emoji dictionary keywords of the fake: whole words only (hihi is not one, like in the real dictionary)
    private val keywords = setOf("hahaha", "hehe", "cười", "buồn", "yêu", "tim")

    @Test fun emojiAreOnlyLookedUpForKeywords() {
        assertEquals(listOf("hahaha"), VietnameseSuggestions.emojiQueryWords("hahaha", null, keywords::contains, vi))
        // laughter that is no keyword uses the laughing keyword
        assertEquals(listOf("hahaha"), VietnameseSuggestions.emojiQueryWords("haha", null, keywords::contains, vi))
        assertEquals(listOf("hahaha"), VietnameseSuggestions.emojiQueryWords("hihihi", null, keywords::contains, vi))
        assertEquals(listOf("hehe", "hahaha"), VietnameseSuggestions.emojiQueryWords("hehe", null, keywords::contains, vi))
        assertEquals(listOf("cười"), VietnameseSuggestions.emojiQueryWords("Cười", "Cười", keywords::contains, vi))
        // no emoji for the beginning of a keyword or for any other word
        assertTrue(VietnameseSuggestions.emojiQueryWords("hah", null, keywords::contains, vi).isEmpty())
        assertTrue(VietnameseSuggestions.emojiQueryWords("tiếng", "tiếng", keywords::contains, vi).isEmpty())
        assertTrue(VietnameseSuggestions.emojiQueryWords("cuo", null, keywords::contains, vi).isEmpty())
    }

    @Test fun emojiAreFoundForTheWordTheStripIsBuiltAround() {
        // typed without marks, the strip is about "cười"
        assertEquals(listOf("cười"), VietnameseSuggestions.emojiQueryWords("cuoi", "cười", keywords::contains, vi))
        assertEquals(listOf("yêu"), VietnameseSuggestions.emojiQueryWords("yeu", "yêu", keywords::contains, vi))
    }

    @Test fun interleavePutsBothKindsInTheFreeSlots() {
        assertEquals(listOf("p1", "e1", "p2", "e2", "p3"), VietnameseSuggestions.interleave(listOf("p1", "p2", "p3"), listOf("e1", "e2")))
        // a single emoji does not take the place of a phrase
        assertEquals(listOf("p1", "p2", "e1"), VietnameseSuggestions.interleave(listOf("p1", "p2"), listOf("e1")))
        assertEquals(listOf("p1", "p2"), VietnameseSuggestions.interleave(listOf("p1", "p2"), emptyList()))
        assertEquals(listOf("e1", "e2"), VietnameseSuggestions.interleave(emptyList(), listOf("e1", "e2")))
    }

    // ---- settings of the suggestion strip -------------------------------------------------------------

    @Test fun suggestionDisplayModeFollowsTheOldSwitchUntilTheNewSettingIsUsed() {
        // nothing stored: shown
        assertEquals(SuggestionDisplayMode.ALWAYS, SuggestionDisplayMode.resolve(null, null))
        // suggestions were switched off with the old switch: stays off after the upgrade
        assertEquals(SuggestionDisplayMode.NEVER, SuggestionDisplayMode.resolve(null, false))
        assertEquals(SuggestionDisplayMode.ALWAYS, SuggestionDisplayMode.resolve(null, true))
        // the new setting wins over the old switch
        assertEquals(SuggestionDisplayMode.PORTRAIT_ONLY, SuggestionDisplayMode.resolve("portrait", false))
        assertEquals(SuggestionDisplayMode.ALWAYS, SuggestionDisplayMode.resolve("always", false))
        assertEquals(SuggestionDisplayMode.ALWAYS, SuggestionDisplayMode.resolve("garbage", null))
    }

    @Test fun suggestionDisplayModeAndOrientation() {
        assertTrue(SuggestionDisplayMode.showsSuggestions(SuggestionDisplayMode.ALWAYS, isPortrait = false))
        assertTrue(SuggestionDisplayMode.showsSuggestions(SuggestionDisplayMode.PORTRAIT_ONLY, isPortrait = true))
        assertFalse(SuggestionDisplayMode.showsSuggestions(SuggestionDisplayMode.PORTRAIT_ONLY, isPortrait = false))
        assertFalse(SuggestionDisplayMode.showsSuggestions(SuggestionDisplayMode.NEVER, isPortrait = true))
    }

    @Test fun suggestionCount() {
        assertEquals(3, SuggestionCount.slots(SuggestionCount.THREE, 1000))
        assertEquals(5, SuggestionCount.slots(SuggestionCount.FIVE, 300))
        assertEquals(3, SuggestionCount.slots(SuggestionCount.AUTO, 411)) // phone, portrait
        assertEquals(5, SuggestionCount.slots(SuggestionCount.AUTO, 891)) // phone, landscape
        assertEquals(SuggestionCount.AUTO, SuggestionCount.fromPref(null))
        assertEquals(SuggestionCount.FIVE, SuggestionCount.fromPref("5"))
    }

    @Test fun composingMarkAndDefaults() {
        assertEquals(ComposingMark.NONE, ComposingMark.fromPref(null))
        assertEquals(ComposingMark.COLOR, ComposingMark.fromPref("color"))
        assertEquals(ComposingMark.UNDERLINE, ComposingMark.fromPref("underline"))
        assertEquals(ComposingMark.NONE, ComposingMark.fromPref(Defaults.PREF_COMPOSING_MARK))
        assertEquals("always", Defaults.PREF_SUGGESTIONS_DISPLAY)
        assertEquals("auto", Defaults.PREF_SUGGESTION_COUNT)
        assertFalse(Defaults.PREF_AUTO_MOVE_CURSOR)
    }
}
