// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import androidx.core.os.ConfigurationCompat
import helium314.keyboard.compat.locale
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import java.util.Locale

/**
 * Language of the app's own texts (settings, toolbar descriptions, toasts, panels).
 * It never changes the typing language or the layouts.
 * By default it follows the phone ([AUTO]): Vietnamese when the phone's language list puts Vietnamese before
 * English, otherwise English. The user can also pick Vietnamese or English for the app only.
 */
object AppLanguage {
    const val AUTO = "auto"
    const val VIETNAMESE = "vi"
    const val ENGLISH = "en"

    /** The user's choice: [AUTO], [VIETNAMESE] or [ENGLISH]; anything unknown means [AUTO]. */
    fun normalizeChoice(choice: String?): String = if (choice == VIETNAMESE || choice == ENGLISH) choice else AUTO

    fun choice(prefs: SharedPreferences): String =
        normalizeChoice(prefs.getString(Settings.PREF_UI_LANGUAGE, Defaults.PREF_UI_LANGUAGE))

    /**
     * The language [AUTO] stands for: the first of Vietnamese or English in the phone's language list, English if neither.
     * Other languages are skipped because the app's own texts exist only in these two.
     */
    @JvmOverloads
    fun fromPhone(phoneLanguages: List<Locale> = systemLocales()): String =
        phoneLanguages.firstOrNull { it.language == VIETNAMESE || it.language == ENGLISH }?.language ?: ENGLISH

    /** The language the texts are shown in now: the user's pick, or the phone's language for [AUTO]. */
    fun code(prefs: SharedPreferences): String {
        val choice = choice(prefs)
        return if (choice == AUTO) fromPhone() else choice
    }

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

    /** The language [context]'s texts are in right now. */
    fun shownLanguage(context: Context): String =
        ConfigurationCompat.getLocales(context.resources.configuration)[0]?.language ?: ENGLISH

    /** All languages of the phone, in the user's order. */
    fun systemLocales(): List<Locale> {
        val list = ConfigurationCompat.getLocales(Resources.getSystem().configuration)
        return (0 until list.size()).mapNotNull { list[it] }
    }
}
