// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.latin.utils.prefs

data class EverythingBridgeConfig(
    val enabled: Boolean = false,
    val url: String = "",
    val username: String = "",
    val password: String = "",
) {
    companion object {
        const val PREF_ENABLED = "mk_everything_bridge_enabled"
        const val PREF_URL = "mk_everything_bridge_url"
        const val PREF_USER = "mk_everything_bridge_user"
        const val PREF_PASS = "mk_everything_bridge_pass"

        fun load(context: Context): EverythingBridgeConfig {
            val prefs = context.prefs()
            return EverythingBridgeConfig(
                enabled = prefs.getBoolean(PREF_ENABLED, false),
                url = prefs.getString(PREF_URL, "").orEmpty().trim(),
                username = prefs.getString(PREF_USER, "").orEmpty().trim(),
                password = prefs.getString(PREF_PASS, "").orEmpty(),
            )
        }

        fun save(context: Context, config: EverythingBridgeConfig) {
            context.prefs().edit {
                putBoolean(PREF_ENABLED, config.enabled)
                putString(PREF_URL, config.url.trim())
                putString(PREF_USER, config.username.trim())
                putString(PREF_PASS, config.password)
            }
        }
    }
}
