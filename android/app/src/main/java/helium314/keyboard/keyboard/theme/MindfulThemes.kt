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
    /** Free or premium; required, so every theme has to say. See [ThemeAccess]. */
    val tier: ThemeTier,
    /** The section of the theme list; required. A theme of the user gets [ThemeCategory.DEFAULT] (see [ThemeSections]). */
    val category: ThemeCategory,
    val style: String? = null,
    val borders: Boolean? = null,
    val nightPalette: ThemePalette? = null,
    /** The name the user gave a theme of their own; null for the built-in themes, which are named by [nameRes]. */
    val name: String? = null,
    /**
     * Set for a theme made on the "Tạo chủ đề" screen, and for the built-in picture and background themes, which are
     * defined as a [UserTheme] too so that applying them writes their background image (see [ImageThemes]).
     */
    val userTheme: UserTheme? = null,
    /** True for a built-in theme defined by a [userTheme] (a picture or a background theme); it is not the user's own. */
    val builtIn: Boolean = false,
) {
    /** A theme the user made: stored on the phone, listed under "Của tôi", editable and deletable. Never a built-in one. */
    val isUserMade: Boolean get() = userTheme != null && !builtIn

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

    // more calm themes (LIGHT, then DARK) and the Vietnam-inspired ones; every palette passes the contrast tests
    // LIGHT
    private val lavender = palette(0x6B4FA8, 0xE6E0F2, 0xF8F6FC, 0xCFC5E6, 0x2A2142, 0xB3)
    private val mint = palette(0x2A8C72, 0xD9EFE6, 0xF3FBF8, 0xB5DCCD, 0x14392E, 0xB3)
    private val peach = palette(0xC2603C, 0xF8E3D6, 0xFFF8F3, 0xEEC4AC, 0x4A2416, 0xB3)
    private val cream = palette(0x8A6D1F, 0xF3EBD0, 0xFFFCF0, 0xE0D3A8, 0x3B3216, 0xB3)
    private val mist = palette(0x4A7FA0, 0xDCE6EC, 0xF5F9FB, 0xBCCFDA, 0x1F3342, 0xB3)
    private val pearl = palette(0x7A6A5E, 0xE4E0DB, 0xF8F6F3, 0xCBC4BC, 0x2E2823, 0xB3)
    // DARK
    private val pine = palette(0x6FBF8E, 0x12231A, 0x203528, 0x182B20, 0xE3F1E8, 0xA6)
    private val plum = palette(0xC79BE0, 0x1E1626, 0x2F2339, 0x261C2E, 0xF0E6F6, 0xA6)
    private val deepSea = palette(0x5FB8D4, 0x0E2230, 0x1A3446, 0x132A39, 0xE3F1F8, 0xA6)
    private val cocoa = palette(0xD9A074, 0x261B16, 0x3B2B23, 0x30231C, 0xF5E9DF, 0xA6)
    private val slate = palette(0x8FB0C9, 0x1C2228, 0x2D353D, 0x242B32, 0xE9EEF2, 0xA6)
    private val midnightGreen = palette(0x4FC9A8, 0x0B1F1F, 0x173232, 0x102828, 0xDFF3EE, 0xA6)
    // VIETNAM
    private val peachBlossom = palette(0xC2185B, 0xFBDDE5, 0xFFF5F8, 0xF3B9C9, 0x5A1A2E, 0xB3)
    private val apricotBlossom = palette(0x9A6A00, 0xFFF0B3, 0xFFFBE6, 0xF2D870, 0x4A3600, 0xB3)
    private val aoDai = palette(0xF2C14E, 0x5E0B18, 0x8A1C2B, 0x6E1220, 0xFFF1E6, 0xA6)
    private val youngRice = palette(0x4C8A1F, 0xDDEFC4, 0xF6FBEA, 0xBEDD93, 0x233A10, 0xB3)
    private val hoiAn = palette(0xFFA726, 0x2A1608, 0x44270F, 0x371F0B, 0xFFF0D9, 0xA6)
    private val daLat = palette(0xB23E6E, 0xE4E9E6, 0xF9FBFA, 0xC9D3CE, 0x25312C, 0xB3)
    private val haLong = palette(0xB8F0E0, 0x0C4A55, 0x17667A, 0x0F5968, 0xFFFFFF, 0xB3)
    private val riceTerraces = palette(0x5F7A14, 0xE9E2B4, 0xFBF8E0, 0xCFC57F, 0x2F3A0C, 0xB3)
    private val lotusPond = palette(0xF7A8C4, 0x17333A, 0x25505A, 0x1D424B, 0xF3FBF5, 0xA6)
    private val milkCoffee = palette(0x6B4423, 0xD9C0A3, 0xF2E4D2, 0xBFA17E, 0x2E1D0F, 0xB3)
    private val milkTea = palette(0x7B4B3A, 0xEBDDD0, 0xFFF8F2, 0xD6BFAE, 0x3E2219, 0xB3)
    private val saigonNight = palette(0xFF4FA3, 0x14122B, 0x25214A, 0x1C1A3A, 0xF4F1FF, 0xA6)
    private val bananaLeaf = palette(0xC5E86C, 0x1F4D2B, 0x2F6B3E, 0x265A34, 0xF2FBEA, 0xA6)
    private val batTrang = palette(0x1B4A9E, 0xF1EDE0, 0xFFFFFD, 0xC9D3E6, 0x12254D, 0xB3)

    private fun entry(
        id: String, @StringRes nameRes: Int, palette: ThemePalette, style: String, borders: Boolean,
        category: ThemeCategory, tier: ThemeTier,
    ) = ThemeChoice(id, nameRes, palette, tier, category, style, borders)

    /** Our own themes, applied through [helium314.keyboard.keyboard.KeyboardTheme.getColorsForCurrentTheme]. The first eight are the original ones. */
    val own: List<ThemeChoice> = listOf(
        entry("mk_green", R.string.theme_name_mk_green, green, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_sand", R.string.theme_name_mk_sand, sand, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_sky", R.string.theme_name_mk_sky, sky, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_night", R.string.theme_name_mk_night, night, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_lotus", R.string.theme_name_mk_lotus, lotus, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_tea", R.string.theme_name_mk_tea, tea, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_stone", R.string.theme_name_mk_stone, stone, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_ink", R.string.theme_name_mk_ink, ink, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_lavender", R.string.theme_name_mk_lavender, lavender, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_mint", R.string.theme_name_mk_mint, mint, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_peach", R.string.theme_name_mk_peach, peach, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_cream", R.string.theme_name_mk_cream, cream, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_mist", R.string.theme_name_mk_mist, mist, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_pearl", R.string.theme_name_mk_pearl, pearl, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.LIGHT, ThemeTier.FREE),
        entry("mk_pine", R.string.theme_name_mk_pine, pine, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_plum", R.string.theme_name_mk_plum, plum, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_deep_sea", R.string.theme_name_mk_deep_sea, deepSea, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_cocoa", R.string.theme_name_mk_cocoa, cocoa, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_slate", R.string.theme_name_mk_slate, slate, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_midnight_green", R.string.theme_name_mk_midnight_green, midnightGreen, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.DARK, ThemeTier.FREE),
        entry("mk_peach_blossom", R.string.theme_name_mk_peach_blossom, peachBlossom, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_apricot_blossom", R.string.theme_name_mk_apricot_blossom, apricotBlossom, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_ao_dai", R.string.theme_name_mk_ao_dai, aoDai, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_young_rice", R.string.theme_name_mk_young_rice, youngRice, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_hoi_an", R.string.theme_name_mk_hoi_an, hoiAn, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_da_lat", R.string.theme_name_mk_da_lat, daLat, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_ha_long", R.string.theme_name_mk_ha_long, haLong, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_rice_terraces", R.string.theme_name_mk_rice_terraces, riceTerraces, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_lotus_pond", R.string.theme_name_mk_lotus_pond, lotusPond, KeyboardTheme.STYLE_ROUNDED, false, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_milk_coffee", R.string.theme_name_mk_milk_coffee, milkCoffee, KeyboardTheme.STYLE_MATERIAL, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_milk_tea", R.string.theme_name_mk_milk_tea, milkTea, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_saigon_night", R.string.theme_name_mk_saigon_night, saigonNight, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_banana_leaf", R.string.theme_name_mk_banana_leaf, bananaLeaf, KeyboardTheme.STYLE_MATERIAL, false, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
        entry("mk_bat_trang", R.string.theme_name_mk_bat_trang, batTrang, KeyboardTheme.STYLE_ROUNDED, true, ThemeCategory.VIETNAM, ThemeTier.PREMIUM),
    )

    private fun heliBoard(id: String, @StringRes nameRes: Int, palette: ThemePalette) =
        ThemeChoice(id, nameRes, palette, ThemeTier.FREE, ThemeCategory.COLORFUL, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS)

    private fun opaque(rgb: Int) = rgb or 0xFF000000.toInt()

    /** A light HeliBoard theme: black letters on white keys. */
    private fun heliLight(accent: Int, background: Int, functionalKeys: Int) = ThemePalette(
        accent = opaque(accent), background = opaque(background), keys = 0xFFFFFFFF.toInt(), functionalKeys = opaque(functionalKeys),
        spaceBar = 0xFFFFFFFF.toInt(), text = 0xFF000000.toInt(), hintText = 0xFF000000.toInt(),
    )

    private val heliDarker = ThemePalette(
        accent = 0xFF5E97F6.toInt(), background = 0xFF0D0D0D.toInt(), keys = 0xFF4D4D4D.toInt(), functionalKeys = 0xFF1F1F1F.toInt(),
        spaceBar = 0xFF4D4D4D.toInt(), text = 0xFFFFFFFF.toInt(), hintText = 0x80FFFFFF.toInt(),
    )
    private val heliBlack = ThemePalette(
        accent = 0xFF5E97F6.toInt(), background = 0xFF000000.toInt(), keys = 0xFF1A1A1A.toInt(), functionalKeys = 0xFF1A1A1A.toInt(),
        spaceBar = 0xFF1A1A1A.toInt(), text = 0xFFFFFFFF.toInt(), hintText = 0x80FFFFFF.toInt(),
    )

    /**
     * HeliBoard's own colour themes that are in the list (category COLORFUL). Their id is HeliBoard's theme name, so
     * [KeyboardTheme] draws them natively; the palettes only feed the preview tiles and are tested to equal what the
     * keyboard draws (on Android 12 and newer the accent of darker and black follows the system colour, as for the dark default).
     * They are shown with the key look of a fresh install, like the two defaults.
     *
     * Left out of the list because their letters are hard to read (a test proves it), so nobody is offered them:
     * holo_white (white letters on white keys unless the Holo style is on), chocolate, cloudy, forest, ocean, violette.
     * They stay available under Appearance. dynamic (Material You) is left out as well: it exists only on Android 12 and
     * newer, and its colours come from the wallpaper, so no honest preview can be drawn.
     */
    val heliBoard: List<ThemeChoice> = listOf(
        heliBoard(KeyboardTheme.THEME_DARKER, R.string.theme_name_darker, heliDarker),
        heliBoard(KeyboardTheme.THEME_BLACK, R.string.theme_name_black, heliBlack),
        heliBoard(KeyboardTheme.THEME_BLUE_GRAY, R.string.theme_name_blue_gray, heliLight(0x78909C, 0xECEFF1, 0xCFD8DC)),
        heliBoard(KeyboardTheme.THEME_BROWN, R.string.theme_name_brown, heliLight(0x8D6E63, 0xEFEBE9, 0xD7CCC8)),
        heliBoard(KeyboardTheme.THEME_INDIGO, R.string.theme_name_indigo, heliLight(0x5C6BC0, 0xE8EAF6, 0xC5CAE9)),
        heliBoard(KeyboardTheme.THEME_PINK, R.string.theme_name_pink, heliLight(0xEC407A, 0xFCE4EC, 0xF8BBD0)),
        heliBoard(KeyboardTheme.THEME_SAND, R.string.theme_name_sand, heliLight(0x6E9BFF, 0xF2E8DA, 0xEAD3B9)),
    )

    /** The HeliBoard colour themes that are not in the list (see [heliBoard]). */
    val heliBoardLeftOut: List<String> = listOf(
        KeyboardTheme.THEME_HOLO_WHITE, KeyboardTheme.THEME_CHOCOLATE, KeyboardTheme.THEME_CLOUDY,
        KeyboardTheme.THEME_FOREST, KeyboardTheme.THEME_OCEAN, KeyboardTheme.THEME_VIOLETTE,
    )

    /** Every tile in the list, in the default order: automatic, the two defaults, then ours, then HeliBoard's colour themes, then the background and picture themes. */
    val all: List<ThemeChoice> = listOf(
        // the defaults also bring back the fresh-install key look, so picking them after another theme looks the same
        ThemeChoice(AUTO, R.string.theme_name_auto, LIGHT_PALETTE, ThemeTier.FREE, ThemeCategory.DEFAULT, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS, nightPalette = DARK_PALETTE),
        ThemeChoice(KeyboardTheme.THEME_LIGHT, R.string.theme_name_light, LIGHT_PALETTE, ThemeTier.FREE, ThemeCategory.DEFAULT, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS),
        ThemeChoice(KeyboardTheme.THEME_DARK, R.string.theme_name_dark, DARK_PALETTE, ThemeTier.FREE, ThemeCategory.DEFAULT, Defaults.PREF_THEME_STYLE, Defaults.PREF_THEME_KEY_BORDERS),
    ) + own + heliBoard + ImageThemes.all

    private val ownById = (own + ImageThemes.all).associateBy { it.id }
    private val allById = all.associateBy { it.id }

    /** A theme of our own (a colour, picture or background theme) by its colour theme id (what is stored in the theme colours preference), or null. */
    @JvmStatic fun ownById(id: String): ThemeChoice? = ownById[id]

    fun byId(id: String): ThemeChoice? = allById[id]

    val ownIds: List<String> get() = own.map { it.id }
}
