// SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
package helium314.keyboard.latin

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import helium314.keyboard.latin.utils.AppLanguage
import android.os.Build
import helium314.keyboard.keyboard.emoji.SupportedEmojis
import helium314.keyboard.latin.define.DebugFlags
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.LayoutUtilsCustom
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.upgradeToolbarPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class App : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    // the base context gets the app language once, at start; a later change by the user is applied here
    private var uiLanguage: String? = null
    private var localizedResources: Resources? = null
    private val uiLanguageListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key != Settings.PREF_UI_LANGUAGE) return@OnSharedPreferenceChangeListener
        uiLanguage = AppLanguage.code(prefs)
        localizedResources = null
    }

    override fun getResources(): Resources {
        val language = uiLanguage ?: return super.getResources()
        return localizedResources ?: AppLanguage.withLocale(baseContext, Locale(language)).resources.also { localizedResources = it }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // when the app follows the phone, a new phone language arrives here while the app keeps running
        val prefs = prefs()
        if (AppLanguage.choice(prefs) == AppLanguage.AUTO && AppLanguage.code(prefs) != AppLanguage.shownLanguage(this)) {
            uiLanguage = AppLanguage.code(prefs)
            localizedResources = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs().registerOnSharedPreferenceChangeListener(uiLanguageListener)
        DebugFlags.init(this)
        FoldableUtils.init(this)
        Settings.init(this)
        SubtypeSettings.init(this)

        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { // do some uncritical work in background for faster startup
            SupportedEmojis.load(this@App)
            LayoutUtilsCustom.removeMissingLayouts(this@App)
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            @Suppress("DEPRECATION")
            Log.i(
                "startup", "Starting ${applicationInfo.processName} version ${packageInfo.versionName} (${
                    packageInfo.versionCode
                }) on Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
            )
        }

        RichInputMethodManager.init(this)
        checkVersionUpgrade(this)
        if (BuildConfig.DEBUG) // do this on every debug apk start because we may work on adding a new toolbar key
            upgradeToolbarPrefs(prefs())
        transferOldPinnedClips(this) // todo: remove in a few months, maybe end 2026
        app = this
        Defaults.initDynamicDefaults(this)
    }

    companion object {
        // used so JniUtils can access application once
        private var app: App? = null
        fun getApp(): App? {
            val application = app
            app = null
            return application
        }
    }
}
