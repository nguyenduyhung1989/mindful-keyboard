// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.event.VietnameseConfig
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.KeyLabelCase
import helium314.keyboard.latin.utils.NumberRowEmojis
import helium314.keyboard.latin.utils.NumberRowMode
import helium314.keyboard.latin.utils.VniNumberHints
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NumberRowUtilsTest {
    @Test fun defaultsAreLabanLike() {
        assertEquals(400, Defaults.PREF_KEY_LONGPRESS_TIMEOUT)
        assertTrue(Defaults.PREF_VIBRATE_ON)
        assertEquals(24 * 60, Defaults.PREF_CLIPBOARD_HISTORY_RETENTION_TIME)
        assertTrue(Defaults.PREF_CLIPBOARD_HISTORY_RETENTION_TIME <= Defaults.CLIPBOARD_RETENTION_NO_LIMIT_MINUTES)
        assertEquals("auto", Defaults.PREF_NUMBER_ROW_MODE)
        assertTrue(Defaults.PREF_NUMBER_ROW_VNI_HINTS)
        assertFalse(Defaults.PREF_ALWAYS_UPPERCASE_LABELS)
        assertFalse(Defaults.PREF_NUMPAD_3X3)
    }

    @Test fun defaultEnabledSubtypesAreVietnameseThenEnglish() {
        val entries = Defaults.PREF_ENABLED_SUBTYPES.split(";")
        assertEquals(2, entries.size)
        assertTrue(entries[0].startsWith("vi§"))
        assertTrue("CombiningRules=vietnamese" in entries[0])
        assertTrue(entries[1].startsWith("en-US§"))
    }

    @Test fun numberRowModeFromPref() {
        assertEquals(NumberRowMode.ALWAYS, NumberRowMode.fromPref("always"))
        assertEquals(NumberRowMode.AUTO, NumberRowMode.fromPref("auto"))
        assertEquals(NumberRowMode.NEVER, NumberRowMode.fromPref("never"))
        assertEquals(NumberRowMode.AUTO, NumberRowMode.fromPref("nonsense"))
        assertEquals(NumberRowMode.AUTO, NumberRowMode.fromPref(null))
    }

    @Test fun legacyBooleanSettingIsMigrated() {
        assertEquals(NumberRowMode.AUTO, NumberRowMode.resolve(null, null)) // fresh install
        assertEquals(NumberRowMode.ALWAYS, NumberRowMode.resolve(null, true))
        assertEquals(NumberRowMode.NEVER, NumberRowMode.resolve(null, false))
        assertEquals(NumberRowMode.NEVER, NumberRowMode.resolve("never", true)) // new setting wins
    }

    @Test fun autoModeDependsOnScreenHeight() {
        assertTrue(NumberRowMode.showsNumberRow(NumberRowMode.ALWAYS, 300))
        assertFalse(NumberRowMode.showsNumberRow(NumberRowMode.NEVER, 1000))
        assertTrue(NumberRowMode.showsNumberRow(NumberRowMode.AUTO, 914)) // typical phone, portrait
        assertTrue(NumberRowMode.showsNumberRow(NumberRowMode.AUTO, NumberRowMode.AUTO_MIN_HEIGHT_DP))
        assertFalse(NumberRowMode.showsNumberRow(NumberRowMode.AUTO, NumberRowMode.AUTO_MIN_HEIGHT_DP - 1))
        assertFalse(NumberRowMode.showsNumberRow(NumberRowMode.AUTO, 392)) // typical phone, landscape
    }

    @Test fun emojiListDefaultsAndPadding() {
        assertEquals(listOf("😂", "😊", "😍", "😫", "😢", "😞", "😨", "😁", "👌", "👍"), NumberRowEmojis.parse(null))
        assertEquals(NumberRowEmojis.DEFAULT, NumberRowEmojis.parse(Defaults.PREF_NUMBER_ROW_EMOJIS))
        val partial = NumberRowEmojis.parse("🔥 ❤️")
        assertEquals("🔥", partial[0])
        assertEquals("❤️", partial[1])
        assertEquals(NumberRowEmojis.DEFAULT[2], partial[2])
        assertEquals(10, partial.size)
    }

    @Test fun emojiListRoundTrip() {
        val list = listOf("🔥", "❤️", "👍🏽", "😂", "😊", "😍", "😫", "😢", "😞", "😨")
        assertEquals(list, NumberRowEmojis.parse(NumberRowEmojis.serialize(list)))
        assertEquals(NumberRowEmojis.DEFAULT, NumberRowEmojis.parse(NumberRowEmojis.serialize(emptyList())))
    }

    @Test fun emojiForDigitKeys() {
        val list = NumberRowEmojis.DEFAULT
        assertEquals("😂", NumberRowEmojis.forDigit(list, 1))
        assertEquals("👌", NumberRowEmojis.forDigit(list, 9))
        assertEquals("👍", NumberRowEmojis.forDigit(list, 0)) // key 0 is the last one
        assertNull(NumberRowEmojis.forDigit(list, 10))
    }

    @Test fun firstGraphemeKeepsWholeEmoji() {
        assertEquals("😂", NumberRowEmojis.firstGrapheme("😂😊"))
        assertEquals("👍🏽", NumberRowEmojis.firstGrapheme("👍🏽x"))
        assertEquals("❤️", NumberRowEmojis.firstGrapheme(" ❤️"))
        assertNull(NumberRowEmojis.firstGrapheme("  "))
    }

    @Test fun vniHints() {
        for (digit in 1..9) assertTrue(!VniNumberHints.forDigit(digit).isNullOrEmpty(), "hint for $digit")
        assertNull(VniNumberHints.forDigit(0))
        assertEquals("´", VniNumberHints.forDigit(1)) // sắc
        assertEquals("đ", VniNumberHints.forDigit(9))
    }

    @Test fun vniHintsOnlyWhenVniIsActive() {
        assertTrue(VniNumberHints.isActive(true, true, VietnameseConfig.INPUT_VNI))
        assertFalse(VniNumberHints.isActive(false, true, VietnameseConfig.INPUT_VNI)) // setting off
        assertFalse(VniNumberHints.isActive(true, false, VietnameseConfig.INPUT_VNI)) // not the Vietnamese keyboard
        assertFalse(VniNumberHints.isActive(true, true, VietnameseConfig.INPUT_TELEX))
        assertFalse(VniNumberHints.isActive(true, true, VietnameseConfig.INPUT_SIMPLE_TELEX_1))
    }

    @Test fun uppercaseOnlyForLetterKeysOfTheAlphabet() {
        assertTrue(KeyLabelCase.isEligible("a", true, true))
        assertTrue(KeyLabelCase.isEligible("đ", true, true))
        assertFalse(KeyLabelCase.isEligible("a", false, true)) // symbols, number layouts, ...
        assertFalse(KeyLabelCase.isEligible("?123", true, false)) // functional key
        assertFalse(KeyLabelCase.isEligible("1", true, true))
        assertFalse(KeyLabelCase.isEligible(".", true, true))
        assertFalse(KeyLabelCase.isEligible(null, true, true))
        assertFalse(KeyLabelCase.isEligible("", true, true))
    }

    @Test fun uppercaseDisplay() {
        val vi = Locale.forLanguageTag("vi")
        assertEquals("A", KeyLabelCase.display("a", vi))
        assertEquals("Đ", KeyLabelCase.display("đ", vi))
        assertEquals("I", KeyLabelCase.display("i", Locale.US))
    }
}
