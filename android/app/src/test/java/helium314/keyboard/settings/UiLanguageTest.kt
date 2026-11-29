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

/** "Ngôn ngữ giao diện": follows the phone by default (Vietnamese or English), or the language the user picked. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class], qualifiers = "en-rUS") // an English phone, like the owner's
class UiLanguageTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()

    /** The text the app shows for [language], read the way the wrapped context reads it (strings of that locale). */
    private fun title(language: String?): String {
        ctx.prefs().edit { if (language == null) remove(Settings.PREF_UI_LANGUAGE) else putString(Settings.PREF_UI_LANGUAGE, language) }
        return runInLocale(ctx, AppLanguage.locale(ctx.prefs())) { it.getString(R.string.ui_language_title) }
    }

    @Test fun defaultFollowsAnEnglishPhone() {
        assertEquals(AppLanguage.AUTO, Defaults.PREF_UI_LANGUAGE)
        assertEquals("en", AppLanguage.systemLocale().language) // the phone really is English
        assertEquals("App language", title(null))
        assertEquals(AppLanguage.AUTO, AppLanguage.choice(ctx.prefs()))
    }

    @Test @Config(qualifiers = "vi")
    fun defaultFollowsAVietnamesePhone() {
        assertEquals("vi", AppLanguage.systemLocale().language)
        assertEquals("Ngôn ngữ giao diện", title(null))
    }

    @Test fun vietnameseCanBePickedOnAnEnglishPhone() {
        assertEquals("Ngôn ngữ giao diện", title("vi"))
    }

    @Test @Config(qualifiers = "vi")
    fun englishCanBePickedOnAVietnamesePhone() {
        assertEquals("App language", title("en"))
    }

    @Test fun anythingUnknownMeansFollowThePhone() {
        assertEquals("App language", title("fr"))
        assertEquals(AppLanguage.AUTO, AppLanguage.normalizeChoice(""))
        assertEquals(AppLanguage.AUTO, AppLanguage.normalizeChoice(null))
        assertEquals(AppLanguage.AUTO, AppLanguage.normalizeChoice("fr"))
    }

    @Test fun phoneLanguageIsTheFirstOfVietnameseOrEnglish() {
        val en = Locale("en", "VN")
        val vi = Locale("vi", "VN")
        val fr = Locale("fr", "FR")
        assertEquals("en", AppLanguage.fromPhone(listOf(en, vi))) // the owner's phone: English first, Vietnamese second
        assertEquals("vi", AppLanguage.fromPhone(listOf(vi, en)))
        assertEquals("vi", AppLanguage.fromPhone(listOf(fr, vi))) // the app has no French texts, so the next known language wins
        assertEquals("en", AppLanguage.fromPhone(listOf(fr)))
        assertEquals("en", AppLanguage.fromPhone(emptyList()))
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
