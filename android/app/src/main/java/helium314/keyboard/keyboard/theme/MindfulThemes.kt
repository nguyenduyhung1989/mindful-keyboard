// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.content.Context
import androidx.annotation.StringRes
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults

/**
 * The colours of a built-in theme as ARGB values. The arguments of DefaultColors, so the keyboard draws
 * exactly what the preview tiles and the contrast tests see.
 */
data class ThemePalette(
    val accent: Int,
    val background: Int,
    val keys: Int,
    val functionalKeys: Int,
    val spaceBar: Int,
    val text: Int,
    val hintText: Int,
    val suggestionText: Int = text,
    val spaceBarText: Int = hintText,
    val gesture: Int = accent,
)

/**
 * A theme the user can pick in "Chủ đề của tôi" or on the keyboard.
 * [style] and [borders] are applied together with the colours; null leaves the user's own choice alone.
 * [nightPalette] is only set for the automatic theme, which shows [palette] by day and [nightPalette] at night.
 */
data class ThemeChoice(
    val id: String,
    @StringRes val nameRes: Int,
    val palette: ThemePalette,
    val style: String? = null,
    val borders: Boolean? = null,
    val nightPalette: ThemePalette? = null,
    /** The name the user gave a theme of their own; null for the built-in themes, which are named by [nameRes]. */
    val name: String? = null,
    /** Set for a theme made on the "Tạo chủ đề" screen. */
    val userTheme: UserTheme? = null,
) {
    fun displayName(context: Context): String = name ?: context.getString(nameRes)
}

/** The themes of our own: calm colours that stay readable. Identifiers are English, names are in the string resources. */
object MindfulThemes {
    const val AUTO = "auto"

    /** The colours of the two themes that HeliBoard already has; must equal the values in colors.xml / KeyboardTheme. */
    val LIGHT_PALETTE = ThemePalette(
        accent = 0xFF1A73E8.toInt(), background = 0xFFE8EAED.toInt(), keys = 0xFFFFFFFF.toInt(),
        functionalKeys = 0xFFCCCED5.toInt(), spaceBar = 0xFFFFFFFF.toInt(), text = 0xFF37474F.toInt(),
        hintText = 0xB337474F.toInt(),
    )
    val DARK_PALETTE = ThemePalette(
        accent = 0xFF5E97F6.toInt(), background = 0xFF263238.toInt(), keys = 0xFF364248.toInt(),
        functionalKeys = 0xFF2D393F.toInt(), spaceBar = 0xFF364248.toInt(), text = 0xFFFFFFFF.toInt(),
        hintText = 0x80FFFFFF.toInt(),
    )

    private fun hint(text: Int, alpha: Int) = (alpha shl 24) or (text and 0xFFFFFF)

    private fun palette(accent: Int, background: Int, keys: Int, functionalKeys: Int, text: Int, hintAlpha: Int) = ThemePalette(
        accent = accent or 0xFF000000.toInt(), background = background or 0xFF000000.toInt(),
        keys = keys or 0xFF000000.toInt(), functionalKeys = functionalKeys or 0xFF000000.toInt(),
        spaceBar = keys or 0xFF000000.toInt(), text = text or 0xFF000000.toInt(), hintText = hint(text, hintAlpha),
    )

    // soft light themes
    private val green = palette(0x2E7D5B, 0xDCE8DA, 0xF4F8F1, 0xB9D2BE, 0x1F3A2B, 0xB3)
    private val sand = palette(0x9A6B2F, 0xEBE0CB, 0xFBF6EA, 0xD8C7A3, 0x3E3322, 0xB3)
    private val sky = palette(0x2F6FA8, 0xD6E6F3, 0xF3F8FC, 0xB2CDE4, 0x1B3550, 0xB3)
    private val lotus = palette(0xB5457A, 0xF6DDE7, 0xFEF5F8, 0xE9B9CD, 0x5A1F3A, 0xB3)
    private val stone = palette(0x5B6B73, 0xD3D8DA, 0xEEF1F2, 0xB4BDC1, 0x242B2F, 0xB3)
    // calm dark themes
    private val night = palette(0x7FA6E0, 0x16202E, 0x243246, 0x1D2A3B, 0xE6EDF7, 0xA6)
    private val tea = palette(0xC9A15B, 0x2B2620, 0x40382E, 0x352F26, 0xF2E8D5, 0xA6)
    private val ink = palette(0x9AA7B0, 0x121415, 0x23272A, 0x1A1D1F, 0xE8ECEE, 0xA6)

    /** Our own themes, applied through [helium314.keyboard.keyboard.KeyboardTheme.getColorsForCurrentTheme]. */
    val own: List<ThemeChoice> = listOf(
        ThemeChoice("mk_green", R.string.theme_name_mk_green, green, KeyboardTheme.STYLE_MATERIAL, false),
        ThemeChoice("mk_sand", R.string.theme_name_mk_sand, sand, KeyboardTheme.STYLE_MATERIAL, true),
        ThemeChoice("mk_sky", R.string.theme_name_mk_sky, sky, KeyboardTheme.STYLE_ROUNDED, false),
        ThemeChoice("mk_night", R.string.theme_name_mk_night, night, KeyboardTheme.STYLE_MATERIAL, false),
        ThemeChoice("mk_lotus", R.string.theme_name_mk_lotus, lotus, KeyboardTheme.STYLE_ROUNDED, true),
        ThemeChoice("mk_tea", R.string.theme_name_mk_tea, tea, KeyboardTheme.STYLE_MATERIAL, true),
        ThemeChoice("mk_stone", R.string.theme_name_mk_stone, stone, KeyboardTheme.STYLE_MATERIAL, false),
        ThemeChoice("mk_ink", R.string.theme_name_mk_ink, ink, KeyboardTheme.STYLE_ROUNDED, false),
    )

    /** Every tile in the list, in the default order: automatic, the two defaults, then ours. */
    val all: List<ThemeChoice> = listOf(
        // the defaults also bring back the fresh-install key look, so picking them after another theme looks the same
        ThemeChoice(AUTO, R.string.theme_name_auto, LIGHT_PALETTE, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS, nightPalette = DARK_PALETTE),
        ThemeChoice(KeyboardTheme.THEME_LIGHT, R.string.theme_name_light, LIGHT_PALETTE, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS),
        ThemeChoice(KeyboardTheme.THEME_DARK, R.string.theme_name_dark, DARK_PALETTE, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS),
    ) + own

    private val ownById = own.associateBy { it.id }
    private val allById = all.associateBy { it.id }

    /** A theme of our own by its colour theme id (what is stored in the theme colours preference), or null. */
    @JvmStatic fun ownById(id: String): ThemeChoice? = ownById[id]

    fun byId(id: String): ThemeChoice? = allById[id]

    val ownIds: List<String> get() = own.map { it.id }
}
