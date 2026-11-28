// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import helium314.keyboard.compat.locale
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import java.util.Locale

/**
 * Language of the app's own texts (settings, toolbar descriptions, toasts, panels).
 * It is independent of the phone's language, and it never changes the typing language or the layouts.
 * The app shows Vietnamese by default, even on a phone set to English.
 */
object AppLanguage {
    const val VIETNAMESE = "vi"
    const val ENGLISH = "en"

    /** Only the two known codes are accepted, anything else means Vietnamese. */
    fun normalize(code: String?): String = if (code == ENGLISH) ENGLISH else VIETNAMESE

    fun code(prefs: SharedPreferences): String =
        normalize(prefs.getString(Settings.PREF_UI_LANGUAGE, Defaults.PREF_UI_LANGUAGE))

    fun locale(prefs: SharedPreferences): Locale = Locale(code(prefs))

    /**
     * Context whose strings are in the chosen language. Only the locale is overridden, so screen size,
     * orientation and dark mode still follow the system. Call it from attachBaseContext.
     */
    @SuppressLint("AppBundleLocaleChanges")
    @JvmOverloads
    fun wrap(base: Context, prefs: SharedPreferences = DeviceProtectedUtils.getSharedPreferences(base)): Context =
        withLocale(base, locale(prefs))

    /** A configuration that changes nothing but the locale (everything else stays undefined, so the system's values stay in force). */
    fun localeOverride(locale: Locale): Configuration {
        val override = Configuration()
        override.setLocale(locale)
        return override
    }

    @SuppressLint("AppBundleLocaleChanges")
    fun withLocale(base: Context, locale: Locale): Context =
        base.createConfigurationContext(localeOverride(locale))

    /** The phone's own language, not the app language: wrapped contexts report the app language. */
    fun systemLocale(): Locale = Resources.getSystem().configuration.locale()
}
