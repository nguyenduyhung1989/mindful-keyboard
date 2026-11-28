// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.WordComposer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Drives the real OpenKey engine (through JNI) via the Vietnamese combiner with raw key sequences,
 * the way [helium314.keyboard.latin.inputlogic.InputLogic] does: letters are consumed into the
 * composing word, a separator hands the finished word on followed by the separator itself.
 */
class VietnameseCombinerInstrumentedTest {

    /** A tiny stand-in for the editor + InputLogic: committed text plus the composing word. */
    private class SimulatedEditor(config: VietnameseConfig) {
        private val committed = StringBuilder()
        private val composer = WordComposer()

        init {
            VietnameseConfig.override(config)
            composer.restartCombining(CombinerChain.VIETNAMESE_SPEC)
        }

        val text: String get() = committed.toString() + composer.typedWord

        fun type(keys: String): SimulatedEditor {
            keys.forEach { key(it.code) }
            return this
        }

        fun backspace(): SimulatedEditor {
            handle(Event.createSoftwareKeypressEvent(KeyCode.DELETE, 0, 0, 0, false))
            return this
        }

        private fun key(codePoint: Int) = handle(Event.createSoftwareKeypressEvent(codePoint, 0, 0, 0, false))

        private fun handle(event: Event) {
            var current: Event? = composer.processEvent(event)
            while (current != null) {
                when {
                    current.isConsumed -> {}
                    current.isFunctionalKeyEvent -> when (current.keyCode) {
                        KeyCode.DELETE ->
                            if (composer.isComposingWord) composer.applyProcessedEvent(current)
                            else if (committed.isNotEmpty()) committed.setLength(committed.length - 1)
                        KeyCode.MULTIPLE_CODE_POINTS -> composer.applyProcessedEvent(current, true)
                    }
                    Character.isLetterOrDigit(current.codePoint) -> composer.applyProcessedEvent(current)
                    else -> {
                        // separator: commit the composing word and the separator
                        committed.append(composer.typedWord)
                        composer.reset()
                        committed.appendCodePoint(current.codePoint)
                    }
                }
                current = current.nextEvent
            }
        }
    }

    private val telex = VietnameseConfig()

    @After fun restoreDefaults() {
        VietnameseConfig.override(VietnameseConfig())
    }

    private fun typed(keys: String, config: VietnameseConfig = telex) = SimulatedEditor(config).type(keys).text

    @Test fun telexTiengViet() = assertEquals("tiếng việt", typed("tieengs vieetj"))

    @Test fun telexNguoi() = assertEquals("người", typed("nguwowif"))

    @Test fun telexDuong() = assertEquals("đường", typed("dduwowngf"))

    @Test fun telexCapitalised() = assertEquals("Việt Nam", typed("Vieetj Nam"))

    @Test fun telexCapitalisedDaNang() = assertEquals("Đà Nẵng", typed("DDaf Nawngx"))

    @Test fun telexOldToneStyle() = assertEquals("hòa", typed("hoaf"))

    @Test fun telexNewToneStyle() = assertEquals("hoà", typed("hoaf", VietnameseConfig(modernOrthography = true)))

    @Test fun backspaceInsideTheWord() = assertEquals("tiến", SimulatedEditor(telex).type("tieengs").backspace().text)

    @Test fun autoRestoreOfEnglishWord() = assertEquals("facebook ", typed("facebook "))

    @Test fun autoRestoreOfEnglishWordWithToneKey() = assertEquals("text window ", typed("text window "))

    @Test fun autoRestoreCanBeSwitchedOff() = assertEquals("tẽt ", typed("text ", VietnameseConfig(autoRestore = false)))

    @Test fun quickTelex() = assertEquals("không", typed("kkoong", VietnameseConfig(quickTelex = true)))

    @Test fun vniTiengViet() = assertEquals("tiếng việt", typed("tie61ng vie65t", VietnameseConfig(inputType = VietnameseConfig.INPUT_VNI)))

    @Test fun vniNguoi() = assertEquals("người", typed("nguo72i", VietnameseConfig(inputType = VietnameseConfig.INPUT_VNI)))

    @Test fun backspaceDownToNothingClearsTheWord() = assertEquals("", SimulatedEditor(telex).type("a").backspace().text)

    @Test fun punctuationEndsTheWord() = assertEquals("việt, nam.", typed("vieetj, nam."))

    @Test fun twoSentencesKeepEngineStateClean() = assertEquals("xin chào các bạn", typed("xin chaof cacs banj"))

    // ---- text shortcuts (gõ tắt) ----

    private val macroConfig = VietnameseConfig(
        useMacro = true,
        macros = listOf(
            VietnameseMacro("vn", "Viet Nam cua toi"),
            VietnameseMacro("dc", "Việt Nam của tôi, rất đẹp"),
        ),
    )

    @Test fun macroIsOffByDefault() =
        assertEquals("vn ", typed("vn ", macroConfig.copy(useMacro = false)))

    @Test fun macroReplacesTheShortcutAtSpace() = assertEquals("Viet Nam cua toi ", typed("vn ", macroConfig))

    @Test fun macroFollowsCapsLock() = assertEquals("VIET NAM CUA TOI ", typed("VN ", macroConfig))

    @Test fun macroWithDiacriticsAndSpaces() = assertEquals("Việt Nam của tôi, rất đẹp ", typed("dc ", macroConfig))

    @Test fun macroInsideASentence() = assertEquals("xin chào Viet Nam cua toi nhé", typed("xin chaof vn nhes", macroConfig))

    @Test fun macroNeedsTheWholeWord() = assertEquals("vnx ", typed("vnx ", macroConfig))

    @Test fun macroIsReplacedBeforePunctuation() = assertEquals("Viet Nam cua toi.", typed("vn.", macroConfig))

    @Test fun macroCanBeDeletedWithBackspace() =
        assertEquals("Viet Nam cua toi", SimulatedEditor(macroConfig).type("vn ").backspace().text)

    @Test fun macroOutputWithFirstLetterCapital() = assertEquals("Viet Nam cua toi ", typed("Vn ", macroConfig))

    // ---- quick consonants (gõ nhanh phụ âm đầu / cuối) ----

    private val quickStart = VietnameseConfig(quickStartConsonant = true)
    private val quickEnd = VietnameseConfig(quickEndConsonant = true)

    @Test fun quickStartConsonantF() = assertEquals("pha ", typed("fa ", quickStart))

    @Test fun quickStartConsonantJ() = assertEquals("già ", typed("jaf ", quickStart))

    // In full Telex "w" is the key for ư, so it never counts as a start consonant (same as Laban Key).
    @Test fun quickStartConsonantWInTelexStaysU() = assertEquals("ưa ", typed("wa ", quickStart))

    // Where "w" is not a Telex key the engine does turn it into "qu".
    @Test fun quickStartConsonantWInSimpleTelex1() =
        assertEquals("qua ", typed("wa ", quickStart.copy(inputType = VietnameseConfig.INPUT_SIMPLE_TELEX_1)))

    @Test fun quickStartConsonantWInVni() =
        assertEquals("qua ", typed("wa ", quickStart.copy(inputType = VietnameseConfig.INPUT_VNI)))

    @Test fun quickEndConsonantH() = assertEquals("ảnh ", typed("arh ", quickEnd))

    @Test fun quickEndConsonantK() = assertEquals("mach ", typed("mak ", quickEnd))

    @Test fun quickEndConsonantG() = assertEquals("mang ", typed("mag ", quickEnd))

    @Test fun quickConsonantsOffByDefault() {
        assertEquals("fa ", typed("fa "))
        assertEquals("fa ", typed("fa ", quickEnd))
        assertEquals("mak ", typed("mak ", quickStart))
    }

    @Test fun quickConsonantsCombined() =
        assertEquals("pha ", typed("fa ", VietnameseConfig(quickStartConsonant = true, quickEndConsonant = true)))
}
