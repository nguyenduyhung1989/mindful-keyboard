// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.test.platform.app.InstrumentationRegistry
import helium314.keyboard.event.CombinerChain
import helium314.keyboard.event.Event
import helium314.keyboard.event.VietnameseConfig
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.latin.common.ComposedData
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.StringUtils
import helium314.keyboard.latin.common.isEmoji
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.define.DecoderSpecificConstants
import helium314.keyboard.latin.dictionary.DictionaryFactory
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValuesForSuggestion
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Loads the Vietnamese dictionaries that are bundled in the app assets (main_vi.dict, emoji_vi.dict)
 * and queries them through the same classes the keyboard uses: native folding of the tone letters
 * (U+1EA0..U+1EF9, Đ), next-word predictions and emoji lookups.
 */
class VietnameseDictionaryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val locale = Locale.forLanguageTag("vi")
    private lateinit var keyboard: Keyboard
    private lateinit var main: SingleDictionaryFacilitator
    private var emoji: SingleDictionaryFacilitator? = null
    private val dictionaries = mutableListOf<Dictionary>()

    @Before
    fun setUp() {
        // make sure the dictionaries really come from the assets, not from an older extraction
        DictionaryInfoUtils.getCacheDirectoryForLocale(locale, context)?.let { File(it).deleteRecursively() }
        Settings.init(context)
        val editorInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        Settings.getInstance().loadSettings(context, locale, InputAttributes(editorInfo, false, context.packageName))
        val layoutName = SubtypeSettings.getMatchingMainLayoutNameForLocale(locale)
        val subtype = SubtypeUtilsAdditional.createDummyAdditionalSubtype(locale, layoutName)
        keyboard = KeyboardLayoutSet.Builder(context, editorInfo, null)
            .setKeyboardGeometry(1080, 700)
            .setSubtype(RichInputMethodSubtype.get(subtype))
            .setIsSpellChecker(true)
            .disableTouchPositionCorrectionData()
            .build()
            .getKeyboard(KeyboardElement.ALPHABET)

        dictionaries += DictionaryFactory.getMainDictsForLocale(context, locale, true)
        val mainDict = dictionaries.firstOrNull { it.mDictType == Dictionary.TYPE_MAIN }
        assertTrue("bundled main_vi.dict was not loaded", mainDict != null)
        main = SingleDictionaryFacilitator(mainDict!!)
        emoji = dictionaries.firstOrNull { it.mDictType == Dictionary.TYPE_EMOJI }?.let { SingleDictionaryFacilitator(it) }
    }

    @After
    fun tearDown() {
        dictionaries.forEach { it.close() }
    }

    private fun composedData(word: String): ComposedData {
        val composer = WordComposer()
        StringUtils.toCodePointArray(word).forEach {
            val event = Event.createEventForCodePointFromAlreadyTypedText(it, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE)
            composer.applyProcessedEvent(composer.processEvent(event))
        }
        return composer.composedDataSnapshot
    }

    private fun suggestions(facilitator: SingleDictionaryFacilitator, typed: String, previous: String? = null): List<String> {
        val ngramContext =
            if (previous == null) NgramContext.getEmptyPrevWordsContext(DecoderSpecificConstants.MAX_PREV_WORD_COUNT_FOR_N_GRAM)
            else NgramContext(NgramContext.WordInfo(previous))
        val results = facilitator.getSuggestionResults(
            composedData(typed), ngramContext, keyboard, Settings.getValues().mSettingsValuesForSuggestion,
            Suggest.SESSION_ID_TYPING, SuggestedWords.INPUT_STYLE_TYPING
        )
        return results.sortedByDescending { it.mScore }.map { it.word }
    }

    private fun assertContains(label: String, actual: List<String>, vararg expected: String) {
        assertTrue("$label: expected one of ${expected.toList()} in $actual", expected.any { it in actual })
    }

    @Test
    fun withoutToneMarksSuggestsTheAccentedWord() {
        assertContains("nguoi", suggestions(main, "nguoi"), "người")
        assertContains("tieng", suggestions(main, "tieng"), "tiếng")
        // upper case Đ used to fold to F in the native table
        assertContains("duc", suggestions(main, "duc"), "Đức", "đức")
        assertContains("Duc", suggestions(main, "Duc"), "Đức")
        assertContains("viet", suggestions(main, "viet"), "việt", "Việt")
    }

    @Test
    fun accentedWordIsSuggestedForItself() {
        assertContains("người", suggestions(main, "người"), "người")
        assertContains("tiếng", suggestions(main, "tiếng"), "tiếng")
        // the missing-accent match must rank first, not a substitution of some other word
        assertTrue("nguoi: ${suggestions(main, "nguoi")}", suggestions(main, "nguoi").take(3).contains("người"))
        assertTrue("tieng: ${suggestions(main, "tieng")}", suggestions(main, "tieng").take(3).contains("tiếng"))
    }

    @Test
    fun nextWordsAfterAWord() {
        assertContains("after xin", suggestions(main, "", "xin"), "lỗi", "chào")
        assertContains("after người", suggestions(main, "", "người"), "ta", "dân")
    }

    @Test
    fun emojiForVietnameseWords() {
        val emojiDict = emoji
        assertTrue("bundled emoji_vi.dict was not loaded", emojiDict != null)
        // emoji search and the emoji key look the extracted dictionary up by type
        assertTrue(
            "extracted emoji dictionary is not found by type",
            DictionaryInfoUtils.getCachedDictForLocaleAndType(locale, Dictionary.TYPE_EMOJI, context) != null
        )
        for (word in listOf("cười", "cuoi", "vui", "tim", "haha")) {
            val found = suggestions(emojiDict!!, word).filter { it.isNotEmpty() && isEmoji(it) }
            assertTrue("no emoji for '$word'", found.isNotEmpty())
        }
    }

    @Test
    fun capitalizationIsReadFromTheComposedWord() {
        VietnameseConfig.override(VietnameseConfig())
        val composer = WordComposer()
        composer.restartCombining(CombinerChain.VIETNAMESE_SPEC)
        fun type(codePoint: Int) {
            val processed = composer.processEvent(Event.createSoftwareKeypressEvent(codePoint, 0, 0, 0, false))
            composer.applyProcessedEvent(processed)
        }
        "Nguowi".forEach { type(it.code) }
        assertTrue("typed word: ${composer.typedWord}", composer.typedWord == "Ngươi")
        assertTrue("first letter upper case must be noticed", composer.isOrWillBeOnlyFirstCharCapitalized())
        assertTrue("not all upper case", !composer.isAllUpperCase())
    }

    // ---- phrases and emoji in the strip, through the same Suggest class the keyboard uses ----

    /** The bundled dictionaries behind the facilitator interface: words from main, emoji from emoji_vi. */
    private inner class ViFacilitator(private val words: SingleDictionaryFacilitator, private val emojiFacilitator: SingleDictionaryFacilitator?) :
        DictionaryFacilitator by words {
        override fun getEmojiSuggestions(
            composedData: ComposedData, ngramContext: NgramContext, keyboard: Keyboard,
            settingsValuesForSuggestion: SettingsValuesForSuggestion, sessionId: Int, inputStyle: Int
        ): List<SuggestedWords.SuggestedWordInfo> =
            emojiFacilitator?.getSuggestionResults(composedData, ngramContext, keyboard, settingsValuesForSuggestion, sessionId, inputStyle)
                ?.filter { it.isEmoji }?.toList() ?: emptyList()

        override fun isEmojiKeyword(word: String): Boolean = emojiFacilitator?.getWordProperty(word)?.mHasShortcuts == true
    }

    /** Types the keys into a composer with the Vietnamese combiner and asks Suggest for the strip. */
    private fun strip(keys: String, previous: String? = null): List<SuggestedWords.SuggestedWordInfo> {
        VietnameseConfig.override(VietnameseConfig())
        val composer = WordComposer()
        composer.restartCombining(CombinerChain.VIETNAMESE_SPEC)
        keys.forEach {
            composer.applyProcessedEvent(composer.processEvent(Event.createSoftwareKeypressEvent(it.code, 0, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)))
        }
        val ngramContext =
            if (previous == null) NgramContext.getEmptyPrevWordsContext(DecoderSpecificConstants.MAX_PREV_WORD_COUNT_FOR_N_GRAM)
            else NgramContext(NgramContext.WordInfo(previous))
        val suggest = Suggest(ViFacilitator(main, emoji))
        suggest.setAutoCorrectionThreshold(Settings.getValues().mAutoCorrectionThreshold)
        val words = suggest.getSuggestedWords(
            composer.copy(), ngramContext, keyboard, Settings.getValues().mSettingsValuesForSuggestion,
            true, SuggestedWords.INPUT_STYLE_TYPING, 1
        )
        return (0 until words.size()).map { words.getInfo(it) }
    }

    private fun assertHasPhrase(label: String, strip: List<SuggestedWords.SuggestedWordInfo>, vararg expected: String) {
        val phrases = strip.filter { it.isKindOf(SuggestedWords.SuggestedWordInfo.KIND_PHRASE) }.map { it.word.lowercase() }
        assertTrue("$label: expected one of ${expected.toList()} in phrases $phrases (strip ${strip.map { it.word }})", expected.any { it in phrases })
    }

    @Test
    fun phraseCompletionsForTheTypedWord() {
        // the dictionary spells the name "Việt" with a capital, the check ignores the case
        val tieng = strip("tieengs")
        assertHasPhrase("tiếng", tieng, "tiếng việt", "tiếng anh")
        assertTrue("typed word is the center: ${tieng.map { it.word }}", tieng[1].word == "tiếng")
        // phrases go on the side slots right after the center word
        assertTrue("phrase beside the center: ${tieng.map { it.word }}", tieng[2].isKindOf(SuggestedWords.SuggestedWordInfo.KIND_PHRASE))
        // the strip is no more than the plain word suggestions plus phrases: it still has plain words behind
        assertTrue("plain suggestions are kept", tieng.drop(2).any { !it.isKindOf(SuggestedWords.SuggestedWordInfo.KIND_PHRASE) })
        // without tone marks, the strip is about the accented word
        val nguoi = strip("nguoi")
        assertHasPhrase("nguoi", nguoi, "người ta", "người dân", "người dùng")
        assertTrue("center is người: ${nguoi.map { it.word }}", nguoi[1].word.equals("người", true))
    }

    @Test
    fun phrasesNeverTakeTheAutoCorrectionSlot() {
        for (keys in listOf("tieengs", "nguoi", "xin", "toi", "khoong")) {
            val words = strip(keys)
            assertFalse("$keys: phrase in the auto-correction slot: ${words.map { it.word }}",
                words.getOrNull(1)?.isKindOf(SuggestedWords.SuggestedWordInfo.KIND_PHRASE) == true)
        }
    }

    @Test
    fun nextWordsContinueFromTheSecondWordOfAPhrase() {
        // after committing "tiếng Việt" the editor text gives the context "Việt"
        assertContains("after Việt", suggestions(main, "", "Việt"), "Nam", "nam")
    }

    @Test
    fun emojiInTheStripForLaughterAndFeelings() {
        for (keys in listOf("haha", "hihi", "hahaha")) {
            val words = strip(keys)
            val emojiCount = words.take(5).count { it.isEmoji }
            assertTrue("$keys: expected emoji in the first slots: ${words.map { it.word }}", emojiCount >= 3)
            assertTrue("$keys: center is an emoji: ${words.map { it.word }}", words[1].isEmoji)
        }
        // a valid word keeps its place and gets an emoji beside it
        for (keys in listOf("cuwowif", "buoonf", "yeeu")) {
            val words = strip(keys)
            assertTrue("$keys: expected an emoji next to the word: ${words.map { it.word }}", words.take(4).any { it.isEmoji })
            assertFalse("$keys: the word must stay at the center: ${words.map { it.word }}", words[1].isEmoji)
        }
    }

    @Test
    fun noEmojiWhenTheSettingIsOff() {
        val prefs = DeviceProtectedUtils.getSharedPreferences(context)
        val before = prefs.getBoolean(Settings.PREF_SUGGEST_EMOJIS, true)
        try {
            prefs.edit().putBoolean(Settings.PREF_SUGGEST_EMOJIS, false).commit()
            val editorInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            Settings.getInstance().loadSettings(context, locale, InputAttributes(editorInfo, false, context.packageName))
            for (keys in listOf("haha", "cuwowif")) {
                val words = strip(keys)
                assertTrue("$keys: no emoji with the setting off: ${words.map { it.word }}", words.none { it.isEmoji })
            }
        } finally {
            prefs.edit().putBoolean(Settings.PREF_SUGGEST_EMOJIS, before).commit()
            val editorInfo = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            Settings.getInstance().loadSettings(context, locale, InputAttributes(editorInfo, false, context.packageName))
        }
    }
}
