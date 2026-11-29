// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.R
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * On Android 12 and older the keyboard draws its views with a display context, which takes its texts from the phone's
 * language. On an English phone with the app set to Vietnamese the strip then showed English (owner's phone, 29/11).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class DisplayContextLanguageTest {
    private val app: Context = ApplicationProvider.getApplicationContext()

    @Test fun theDisplayContextKeepsTheAppLanguage() {
        val keyboard = AppLanguage.withLocale(app, Locale("vi")) // what LatinIME.getResources() gives
        val display = app // a fresh display context: the phone's English
        val vietnamese = keyboard.getString(R.string.mindful_checkin_question)
        assertEquals(vietnamese, withLanguageOf(keyboard, display).getString(R.string.mindful_checkin_question))
    }

    @Test fun nothingChangesWhenTheLanguagesAlreadyMatch() {
        assertSame(app, withLanguageOf(app, app))
    }
}
