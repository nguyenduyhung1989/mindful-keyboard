// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.view.inputmethod.InputMethodSubtype
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

/** Holding the space bar lists this keyboard's languages only, plus one line to the phone's other keyboards. */
@RunWith(RobolectricTestRunner::class)
class InputMethodPickerTest {
    private fun subtype(locale: String, auxiliary: Boolean = false): InputMethodSubtype =
        InputMethodSubtype.InputMethodSubtypeBuilder().setSubtypeLocale(locale).setIsAuxiliary(auxiliary).build()

    private val vi = subtype("vi")
    private val en = subtype("en_US")

    @Test fun ownLanguagesThenOneLineForOtherKeyboards() {
        assertEquals(
            listOf(PickerEntry.Language(vi), PickerEntry.Language(en), PickerEntry.OtherKeyboards),
            pickerEntries(listOf(vi, en), hasOtherKeyboards = true)
        )
    }

    @Test fun noOtherKeyboardLineWhenThisIsTheOnlyKeyboard() {
        assertEquals(listOf(PickerEntry.Language(vi), PickerEntry.Language(en)), pickerEntries(listOf(vi, en), hasOtherKeyboards = false))
    }

    @Test fun auxiliaryLanguagesAreNotListed() {
        assertEquals(listOf(PickerEntry.Language(vi)), pickerEntries(listOf(vi, subtype("en_US", auxiliary = true)), hasOtherKeyboards = false))
    }
}
