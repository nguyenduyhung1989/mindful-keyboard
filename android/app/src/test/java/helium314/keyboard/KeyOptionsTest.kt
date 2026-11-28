// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodSubtype
import helium314.keyboard.keyboard.Key.KeyParams
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.internal.KeyboardBuilder
import helium314.keyboard.keyboard.internal.KeyboardParams
import helium314.keyboard.keyboard.internal.UniqueKeysCache
import helium314.keyboard.keyboard.internal.keyboard_parser.KeyboardParser
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputMethodSubtype
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.utils.ExtraKeysConfig
import helium314.keyboard.latin.utils.NavigationRowMode
import helium314.keyboard.latin.utils.SpaceLongPressAction
import helium314.keyboard.latin.utils.SubtypeUtilsAdditional
import helium314.keyboard.latin.utils.languageCodeLabel
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Package D: space long press, language code label, extra keys next to the space bar, navigation row. */
class KeyOptionsUtilsTest {
    @Test fun defaults() {
        assertEquals(SpaceLongPressAction.MOVE_CURSOR, SpaceLongPressAction.fromPref(Defaults.PREF_SPACE_LONG_PRESS))
        assertFalse(Defaults.PREF_SHOW_HIDE_KEYBOARD_KEY)
        assertFalse(Defaults.PREF_SHOW_LANGUAGE_CODE_KEY)
        assertEquals(NavigationRowMode.HIDDEN, NavigationRowMode.fromPref(Defaults.PREF_NAVIGATION_ROW))
        assertFalse(Defaults.PREF_DISABLE_FULLSCREEN_MODE)
    }

    @Test fun spaceLongPressMigration() {
        // nothing stored: move cursor
        assertEquals(SpaceLongPressAction.MOVE_CURSOR, SpaceLongPressAction.resolve(null, null))
        // old boolean setting only
        assertEquals(SpaceLongPressAction.KEYBOARD_PICKER, SpaceLongPressAction.resolve(null, true))
        assertEquals(SpaceLongPressAction.MOVE_CURSOR, SpaceLongPressAction.resolve(null, false))
        // new setting wins over the old one
        assertEquals(SpaceLongPressAction.MOVE_CURSOR, SpaceLongPressAction.resolve("cursor", true))
        assertEquals(SpaceLongPressAction.KEYBOARD_PICKER, SpaceLongPressAction.resolve("picker", false))
        // unknown value
        assertEquals(SpaceLongPressAction.MOVE_CURSOR, SpaceLongPressAction.resolve("nonsense", true))
    }

    @Test fun navigationRowPrefs() {
        assertEquals(NavigationRowMode.TOP, NavigationRowMode.fromPref("top"))
        assertEquals(NavigationRowMode.BOTTOM, NavigationRowMode.fromPref("bottom"))
        assertEquals(NavigationRowMode.HIDDEN, NavigationRowMode.fromPref("hidden"))
        assertEquals(NavigationRowMode.HIDDEN, NavigationRowMode.fromPref(null))
        assertEquals(NavigationRowMode.HIDDEN, NavigationRowMode.fromPref("bogus"))
    }

    @Test fun languageCodeLabels() {
        assertEquals("VI", languageCodeLabel(Locale("vi", "VN")))
        assertEquals("VI", languageCodeLabel(Locale("vi")))
        assertEquals("EN", languageCodeLabel(Locale.US))
        assertEquals("EN", languageCodeLabel(Locale.ENGLISH))
        assertEquals("DE", languageCodeLabel(Locale.GERMANY))
    }

    @Test fun extraKeysAreDistinctCacheKeys() {
        // the keyboard cache uses KeyboardId, so every option has to make the id different
        assertNotEquals(ExtraKeysConfig(), ExtraKeysConfig(hideKeyboardKey = true))
        assertNotEquals(ExtraKeysConfig(), ExtraKeysConfig(languageCodeKey = true))
        assertNotEquals(ExtraKeysConfig(), ExtraKeysConfig(navigationRow = NavigationRowMode.TOP))
        assertNotEquals(ExtraKeysConfig(navigationRow = NavigationRowMode.TOP), ExtraKeysConfig(navigationRow = NavigationRowMode.BOTTOM))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowInputMethodManager2::class,
    ShadowProximityInfo::class,
])
class KeyOptionsKeyboardTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)

    init {
        ShadowLog.setupLogging()
        ShadowLog.stream = System.out
    }

    private fun rows(subtype: InputMethodSubtype, extraKeys: ExtraKeysConfig, element: KeyboardElement = KeyboardElement.ALPHABET): List<List<KeyParams>> {
        val layoutParams = KeyboardLayoutSet.Params()
        fun set(name: String, value: Any) =
            KeyboardLayoutSet.Params::class.java.getDeclaredField(name).apply { isAccessible = true }.set(layoutParams, value)
        set("editorInfo", EditorInfo())
        set("subtype", RichInputMethodSubtype.get(subtype))
        set("keyboardWidth", 500)
        set("keyboardHeight", 300)
        val id = KeyboardId(element, layoutParams).copy(extraKeys = extraKeys)
        val builder = KeyboardBuilder(latinIME, KeyboardParams(UniqueKeysCache.NO_CACHE))
        builder.load(id)
        builder.build()
        val keysInRowsField = KeyboardBuilder::class.java.getDeclaredField("keysInRows").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return keysInRowsField.get(builder) as List<List<KeyParams>>
    }

    private val english = SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(Locale.ENGLISH, "qwerty", true)
    private val vietnamese = SubtypeUtilsAdditional.createEmojiCapableAdditionalSubtype(Locale("vi"), "qwerty", true)
    private val space = ' '.code

    @Test fun noExtraKeysByDefault() {
        val plain = rows(english, ExtraKeysConfig())
        assertEquals(4, plain.size)
        assertTrue(plain.flatten().none { it.mCode == KeyCode.IME_HIDE_UI })
    }

    @Test fun hideKeyboardKeyIsNextToSpace() {
        val bottom = rows(english, ExtraKeysConfig(hideKeyboardKey = true)).last()
        val spaceIndex = bottom.indexOfFirst { it.mCode == space }
        assertTrue(spaceIndex >= 0)
        assertEquals(KeyCode.IME_HIDE_UI, bottom[spaceIndex + 1].mCode)
    }

    @Test fun languageCodeKeyShowsCurrentLanguageAndSwitches() {
        val en = rows(english, ExtraKeysConfig(languageCodeKey = true)).last()
        val vi = rows(vietnamese, ExtraKeysConfig(languageCodeKey = true)).last()
        for ((bottom, label) in listOf(en to "EN", vi to "VI")) {
            val spaceIndex = bottom.indexOfFirst { it.mCode == space }
            val key = bottom[spaceIndex - 1]
            assertEquals(label, key.mLabel)
            assertEquals(KeyCode.LANGUAGE_SWITCH, key.mCode)
        }
    }

    @Test fun navigationRowOnTopAndBottom() {
        val expected = listOf(KeyCode.MOVE_START_OF_LINE, KeyCode.ARROW_LEFT, KeyCode.ARROW_UP, KeyCode.ARROW_DOWN,
            KeyCode.ARROW_RIGHT, KeyCode.MOVE_END_OF_LINE)
        assertEquals(6, KeyboardParser.NAVIGATION_ROW_LABELS.size)
        val top = rows(vietnamese, ExtraKeysConfig(navigationRow = NavigationRowMode.TOP))
        assertEquals(5, top.size)
        assertEquals(expected, top.first().map { it.mCode })
        val bottom = rows(vietnamese, ExtraKeysConfig(navigationRow = NavigationRowMode.BOTTOM))
        assertEquals(5, bottom.size)
        assertEquals(expected, bottom.last().map { it.mCode })
        // the space bar is still in the row above the navigation row
        assertTrue(bottom[bottom.lastIndex - 1].any { it.mCode == space })
        // the row fills the width
        assertEquals(1f, top.first().sumOf { it.mWidth.toDouble() }.toFloat(), 0.001f)
    }
}
