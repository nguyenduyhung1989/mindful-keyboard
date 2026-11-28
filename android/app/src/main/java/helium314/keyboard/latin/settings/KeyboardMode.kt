// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.core.content.edit
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.prefs

/** The four ways the keyboard can be shown ("Chế độ bàn phím"). Only one is active at a time. */
enum class KeyboardMode { NORMAL, ONE_HANDED, FLOATING, TOP }

/** The stored switches behind the modes: HeliBoard's one-handed and floating prefs, plus the new "top" pref. */
data class ModeFlags(val oneHanded: Boolean = false, val floating: Boolean = false, val top: Boolean = false)

/** Something the user did that changes the mode: picking one in settings, or a toolbar / on-screen button. */
sealed interface ModeAction {
    data class Pick(val mode: KeyboardMode) : ModeAction
    data class SetOneHanded(val on: Boolean) : ModeAction
    data class SetFloating(val on: Boolean) : ModeAction
}

object KeyboardModes {
    const val TOP_HEIGHT_MIN_DP = 40
    const val TOP_HEIGHT_MAX_DP = 160
    /** in landscape the screen is short, so the raised band may take at most this share of it */
    private const val TOP_HEIGHT_MAX_SCREEN_SHARE = 0.25f

    /** Which mode the (possibly contradicting, e.g. from older versions) flags mean. Floating beats top beats one-handed. */
    @JvmStatic
    fun resolve(flags: ModeFlags): KeyboardMode = when {
        flags.floating -> KeyboardMode.FLOATING
        flags.top -> KeyboardMode.TOP
        flags.oneHanded -> KeyboardMode.ONE_HANDED
        else -> KeyboardMode.NORMAL
    }

    /** Flags with exactly this mode switched on (none for [KeyboardMode.NORMAL]). */
    @JvmStatic
    fun flagsFor(mode: KeyboardMode) = ModeFlags(
        oneHanded = mode == KeyboardMode.ONE_HANDED,
        floating = mode == KeyboardMode.FLOATING,
        top = mode == KeyboardMode.TOP,
    )

    /** The one place that decides what the flags become after [action]. The result never has two modes on. */
    @JvmStatic
    fun transition(current: ModeFlags, action: ModeAction): ModeFlags {
        val now = resolve(current)
        return flagsFor(when (action) {
            is ModeAction.Pick -> action.mode
            is ModeAction.SetOneHanded -> if (action.on) KeyboardMode.ONE_HANDED else if (now == KeyboardMode.ONE_HANDED) KeyboardMode.NORMAL else now
            is ModeAction.SetFloating -> if (action.on) KeyboardMode.FLOATING else if (now == KeyboardMode.FLOATING) KeyboardMode.NORMAL else now
        })
    }

    /** Highest allowed band height; [screenHeightDp] <= 0 means unknown (use the fixed maximum). */
    @JvmStatic
    fun maxTopHeightDp(screenHeightDp: Int): Int =
        if (screenHeightDp <= 0) TOP_HEIGHT_MAX_DP
        else (screenHeightDp * TOP_HEIGHT_MAX_SCREEN_SHARE).toInt().coerceIn(TOP_HEIGHT_MIN_DP, TOP_HEIGHT_MAX_DP)

    @JvmStatic
    fun clampTopHeightDp(heightDp: Int, screenHeightDp: Int = 0): Int =
        heightDp.coerceIn(TOP_HEIGHT_MIN_DP, maxTopHeightDp(screenHeightDp))

    // ---- storage (same per-screen-situation keys as HeliBoard uses for one-handed mode and bottom padding) ----

    private fun oneHandedKey(prefs: SharedPreferences, landscape: Boolean, folded: Boolean): String {
        val split = Settings.readSplitKeyboardEnabled(prefs, landscape, folded)
        return createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, findIndexOfDefaultSetting(landscape, split, folded), 3)
    }

    private fun topKey(prefix: String, landscape: Boolean, folded: Boolean) =
        createPrefKeyForBooleanSettings(prefix, findIndexOfDefaultSetting(landscape, folded), 2)

    @JvmStatic
    fun readTopEnabled(prefs: SharedPreferences, landscape: Boolean, folded: Boolean) =
        prefs.getBoolean(topKey(Settings.PREF_TOP_MODE_PREFIX, landscape, folded), Defaults.PREF_TOP_MODE)

    /** The remembered band height, always inside the allowed range. Landscape screens are short, so they start with the smallest band. */
    @JvmStatic
    fun readTopHeightDp(prefs: SharedPreferences, landscape: Boolean, folded: Boolean, screenHeightDp: Int = 0): Int {
        val default = if (landscape) TOP_HEIGHT_MIN_DP else Defaults.PREF_TOP_MODE_HEIGHT_DP
        return clampTopHeightDp(prefs.getInt(topKey(Settings.PREF_TOP_MODE_HEIGHT_PREFIX, landscape, folded), default), screenHeightDp)
    }

    /** Remembers the band height (clamped); returns what was stored. */
    @JvmStatic
    fun writeTopHeightDp(prefs: SharedPreferences, landscape: Boolean, folded: Boolean, heightDp: Int, screenHeightDp: Int = 0): Int {
        val clamped = clampTopHeightDp(heightDp, screenHeightDp)
        prefs.edit { putInt(topKey(Settings.PREF_TOP_MODE_HEIGHT_PREFIX, landscape, folded), clamped) }
        return clamped
    }

    @JvmStatic
    fun readFlags(context: Context, landscape: Boolean, folded: Boolean): ModeFlags {
        val prefs = context.prefs()
        return ModeFlags(
            oneHanded = prefs.getBoolean(oneHandedKey(prefs, landscape, folded), Defaults.PREF_ONE_HANDED_MODE),
            floating = isFloatingKeyboardEnabled(context),
            top = readTopEnabled(prefs, landscape, folded),
        )
    }

    @JvmStatic
    fun readMode(context: Context, landscape: Boolean, folded: Boolean) = resolve(readFlags(context, landscape, folded))

    @JvmStatic
    fun isLandscape(context: Context) = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    @JvmStatic
    fun readMode(context: Context) = readMode(context, isLandscape(context), FoldableUtils.isFolded)

    /** Applies [action] to the stored flags (all three prefs in one edit). Returns the flags now stored. */
    @JvmStatic
    fun apply(context: Context, landscape: Boolean, folded: Boolean, action: ModeAction): ModeFlags {
        val prefs = context.prefs()
        val new = transition(readFlags(context, landscape, folded), action)
        val oneHandedKey = oneHandedKey(prefs, landscape, folded)
        val topKey = topKey(Settings.PREF_TOP_MODE_PREFIX, landscape, folded)
        val floatingKey = Settings.PREF_FLOATING_ENABLED_PREFIX + context.resources.displayMetrics.widthPixels
        prefs.edit {
            putBoolean(oneHandedKey, new.oneHanded)
            putBoolean(floatingKey, new.floating)
            putBoolean(topKey, new.top)
        }
        return new
    }

    @JvmStatic
    fun apply(context: Context, action: ModeAction) = apply(context, isLandscape(context), FoldableUtils.isFolded, action)
}
