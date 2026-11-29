// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.utils

import android.app.AlertDialog
import android.os.IBinder
import android.text.Spannable
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.WindowManager
import android.view.inputmethod.InputMethodSubtype
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.RichInputMethodManager
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName

/** One line of the language picker: a language of this keyboard, or the way out to the phone's other keyboards. */
sealed interface PickerEntry {
    data class Language(val subtype: InputMethodSubtype) : PickerEntry
    data object OtherKeyboards : PickerEntry
}

/**
 * The picker lists only this keyboard's own languages. Mixing in the languages of other keyboards made it easy to
 * pick e.g. "Tiếng Việt" of another keyboard and end up stuck there, so other keyboards are one separate last line
 * that opens the phone's own keyboard chooser, the same one used to come back.
 */
fun pickerEntries(ownSubtypes: List<InputMethodSubtype>, hasOtherKeyboards: Boolean): List<PickerEntry> =
    ownSubtypes.filterNot { it.isAuxiliary }.map { PickerEntry.Language(it) } +
        if (hasOtherKeyboards) listOf(PickerEntry.OtherKeyboards) else emptyList()

// similar to what showSubtypePicker does in https://github.com/rkkr/simple-keyboard/blob/master/app/src/main/java/rkr/simplekeyboard/inputmethod/latin/RichInputMethodManager.java
fun createInputMethodPickerDialog(latinIme: LatinIME, richImm: RichInputMethodManager, windowToken: IBinder): AlertDialog {
    val thisImi = richImm.inputMethodInfoOfThisIme
    val currentSubtype = richImm.currentSubtype.rawSubtype
    val hasOtherKeyboards = richImm.inputMethodManager.enabledInputMethodList.any { it.id != thisImi.id }
    val entries = pickerEntries(richImm.getEnabledInputMethodSubtypes(thisImi, true).sortedBy { it.displayName() }, hasOtherKeyboards)
    val currentIndex = entries.indexOfFirst { it is PickerEntry.Language && it.subtype == currentSubtype }.coerceAtLeast(0)

    val items = entries.map { entry ->
        val text = when (entry) {
            is PickerEntry.Language -> entry.subtype.displayName()
            PickerEntry.OtherKeyboards -> latinIme.getString(R.string.picker_other_keyboards)
        }
        SpannableString(text).apply { setSpan(RelativeSizeSpan(0.9f), 0, length, Spannable.SPAN_INCLUSIVE_INCLUSIVE) }
    }

    val dialog = AlertDialog.Builder(getPlatformDialogThemeContext(latinIme))
        .setTitle(R.string.picker_typing_language_title)
        .setSingleChoiceItems(items.toTypedArray(), currentIndex) { di, i ->
            di.dismiss()
            when (val entry = entries[i]) {
                is PickerEntry.Language -> latinIme.switchToSubtype(entry.subtype)
                PickerEntry.OtherKeyboards -> richImm.inputMethodManager.showInputMethodPicker()
            }
        }
        .create()

    val window = dialog.window
    val layoutParams = window?.attributes
    layoutParams?.token = windowToken
    layoutParams?.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
    window?.attributes = layoutParams
    window?.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    return dialog
}
