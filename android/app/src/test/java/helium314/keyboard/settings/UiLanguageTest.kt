// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.App
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.AppLanguage
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.runInLocale
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** "Ngôn ngữ giao diện": Vietnamese unless the user picks English, whatever language the phone is set to. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class], qualifiers = "en-rUS") // an English phone, like the owner's
class UiLanguageTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()

    /** The text the app shows for [language], read the way the wrapped context reads it (strings of that locale). */
    private fun title(language: String?): String {
        ctx.prefs().edit { if (language == null) remove(Settings.PREF_UI_LANGUAGE) else putString(Settings.PREF_UI_LANGUAGE, language) }
        return runInLocale(ctx, AppLanguage.locale(ctx.prefs())) { it.getString(R.string.ui_language_title) }
    }

    @Test fun defaultIsVietnameseOnAnEnglishPhone() {
        assertEquals("vi", Defaults.PREF_UI_LANGUAGE)
        assertEquals("en", AppLanguage.systemLocale().language) // the phone really is English
        assertEquals("Ngôn ngữ giao diện", title(null))
    }

    @Test fun englishGivesEnglishStrings() {
        assertEquals("App language", title("en"))
    }

    @Test fun vietnameseGivesVietnameseStrings() {
        assertEquals("Ngôn ngữ giao diện", title("vi"))
    }

    @Test fun anythingUnknownMeansVietnamese() {
        assertEquals("Ngôn ngữ giao diện", title("fr"))
        assertEquals("vi", AppLanguage.normalize(""))
        assertEquals("vi", AppLanguage.normalize(null))
    }

    @Test fun theOverrideChangesOnlyTheLocale() {
        val override = AppLanguage.localeOverride(Locale("vi"))
        assertEquals("vi", override.locales[0].language)
        assertEquals(Configuration.ORIENTATION_UNDEFINED, override.orientation)
        assertEquals(0, override.uiMode)
        assertEquals(0, override.densityDpi)
        assertEquals(0f, override.fontScale)
    }

    @Test fun typingLanguageStaysTheSystemOne() {
        ctx.prefs().edit { putString(Settings.PREF_UI_LANGUAGE, "vi") }
        assertEquals("vi", AppLanguage.locale(ctx.prefs()).language)
        assertNotEquals(AppLanguage.locale(ctx.prefs()).language, AppLanguage.systemLocale().language)
    }
}
