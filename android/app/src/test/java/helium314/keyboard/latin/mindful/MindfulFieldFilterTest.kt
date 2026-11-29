// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.text.InputType
import android.view.inputmethod.EditorInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class MindfulFieldFilterTest {
    private val text = InputType.TYPE_CLASS_TEXT
    private val number = InputType.TYPE_CLASS_NUMBER

    private class Case(val name: String, val inputType: Int, val off: Boolean, val imeOptions: Int = 0, val incognito: Boolean = false, val enabled: Boolean = true)

    private val table = listOf(
        // fields where the layer works
        Case("plain text", text, off = false),
        Case("short message (chat)", text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, off = false),
        Case("long message 0x50 shares bits with URI", text or InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, off = false),
        Case("web edit text 0xa0 shares bits with EMAIL", text or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT, off = false),
        Case("multi line text", text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, off = false),
        Case("auto correct text", text or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, off = false),
        Case("send action is fine", text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, off = false, imeOptions = EditorInfo.IME_ACTION_SEND),
        // passwords
        Case("password", text or InputType.TYPE_TEXT_VARIATION_PASSWORD, off = true),
        Case("visible password", text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, off = true),
        Case("web password", text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, off = true),
        Case("number password", number or InputType.TYPE_NUMBER_VARIATION_PASSWORD, off = true),
        // other classes
        Case("number", number, off = true),
        Case("decimal number", number or InputType.TYPE_NUMBER_FLAG_DECIMAL, off = true),
        Case("phone", InputType.TYPE_CLASS_PHONE, off = true),
        Case("date and time", InputType.TYPE_CLASS_DATETIME, off = true),
        Case("date", InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE, off = true),
        Case("no class", InputType.TYPE_NULL, off = true),
        // email and uri
        Case("email address", text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, off = true),
        Case("web email address", text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, off = true),
        Case("uri", text or InputType.TYPE_TEXT_VARIATION_URI, off = true),
        // flags and switches
        Case("app asks for no personalized learning", text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, off = true,
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_SEND),
        Case("no enter action flag alone does not switch it off", text, off = false, imeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION),
        Case("keyboard incognito mode", text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, off = true, incognito = true),
        Case("layer switched off in the settings", text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE, off = true, enabled = false),
    )

    @Test fun tableOfFields() {
        for (c in table) {
            assertEquals(c.off, MindfulFieldFilter.isLayerOff(c.inputType, c.imeOptions, c.incognito, c.enabled), c.name)
        }
    }
}
