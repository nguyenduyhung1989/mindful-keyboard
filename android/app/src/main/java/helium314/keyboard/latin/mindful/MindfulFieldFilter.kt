// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Decides in which text fields the mindfulness layer stays completely silent (no reading, no nudge, no send pause, no check-in).
 * Pure: plain numbers in, one answer out. The variations of a text field are values of a small enumeration, not flags,
 * so they are compared with `==` (LONG_MESSAGE 0x50 and WEB_EDIT_TEXT 0xa0 share bits with URI and EMAIL).
 */
object MindfulFieldFilter {
    /**
     * True when the layer must do nothing in this field: the layer is switched off, the keyboard is in incognito mode, the app asked
     * for no personalized learning, or the field is a password, a number, phone, date or time, an email address or a web address.
     */
    @JvmStatic
    fun isLayerOff(inputType: Int, imeOptions: Int, incognito: Boolean, layerEnabled: Boolean): Boolean {
        if (!layerEnabled || incognito) return true
        if (imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return true
        // number, phone, date and time fields (and no field at all) are never read
        if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return true
        return (inputType and InputType.TYPE_MASK_VARIATION) in OFF_TEXT_VARIATIONS
    }

    private val OFF_TEXT_VARIATIONS = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        InputType.TYPE_TEXT_VARIATION_URI,
    )
}
