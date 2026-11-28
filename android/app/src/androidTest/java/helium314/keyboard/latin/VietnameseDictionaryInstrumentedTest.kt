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
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import org.junit.After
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
}
