// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import androidx.annotation.StringRes
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.latin.R

/**
 * The built-in themes that put a picture behind the keys: one per bundled painting ([ThemeCategory.PICTURE], all
 * premium) and one per generated background of [BuiltinBackgrounds] ([ThemeCategory.BACKGROUND], the first
 * [BuiltinBackgrounds.FREE_COUNT] free). Each is defined as a [UserTheme], so applying one writes its background the same
 * way as a theme of the user, but the choice is marked [ThemeChoice.builtIn]: it is not stored, not editable and not "mine".
 *
 * The keys are slightly see-through over a painting, so the picture shows between and a little through them; over a
 * plain generated background they stay solid.
 */
object ImageThemes {
    const val ART_PREFIX = "mk_art_"
    const val BACKGROUND_PREFIX = "mk_bg_"

    /** Opacity of the keys over a painting (about 72 percent); the label colour is chosen against the key blended over the painting. */
    const val PICTURE_KEY_ALPHA = 0xB8
    private const val SOLID = 0xFF
    /** The keys are light when the part of the picture under them is at least this bright (relative luminance). */
    private const val LIGHT_KEYS_FROM = 0.2
    private const val HINT_ALPHA = 0xB3
    /** The accent (action key, gesture trail) must stand out from the picture by at least this ratio, as for every theme. */
    private const val MIN_ACCENT_RATIO = 3.0

    private const val DARK_LABEL = 0xFF1B1B1B.toInt()
    private const val LIGHT_LABEL = 0xFFFFFFFF.toInt()
    private val LIGHT_ACCENTS = intArrayOf(0xFF1A73E8.toInt(), 0xFF0B4DB3.toInt(), 0xFF000000.toInt())
    private val DARK_ACCENTS = intArrayOf(0xFF5E97F6.toInt(), 0xFFA8C7FA.toInt(), 0xFFFFFFFF.toInt())

    private fun opaque(color: Int) = color or 0xFF000000.toInt()
    private fun withAlpha(color: Int, alpha: Int) = (alpha shl 24) or (color and 0xFFFFFF)

    /** [front] (with its alpha) drawn over the opaque [back], as an opaque colour. */
    fun blendOver(front: Int, back: Int): Int {
        val a = (front ushr 24) / 255.0
        fun mix(shift: Int) = (((front shr shift) and 0xFF) * a + ((back shr shift) and 0xFF) * (1 - a)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun best(candidates: IntArray, score: (Int) -> Double) = candidates.maxBy(score)

    /**
     * The colours for a theme over a picture whose mean colour is [background] and whose part under the keys has the
     * mean [keysAverage]. Light or dark keys with the opacity [keyAlpha]; the label is whichever of near-black and white
     * reads better on the keys blended over [keysAverage], the suggestion strip text whichever of black and white reads
     * better on [background], and the accent is the first one that stands out from [background].
     */
    fun palette(background: Int, keysAverage: Int, keyAlpha: Int): ThemePalette {
        val backdrop = opaque(background)
        val under = opaque(keysAverage)
        val light = ThemeContrast.luminance(under) >= LIGHT_KEYS_FROM
        val keys = withAlpha(if (light) 0xFFFFFF else 0x2A2A2A, keyAlpha)
        val functionalKeys = withAlpha(if (light) 0xD5D9DE else 0x000000, keyAlpha)
        val onKeys = blendOver(keys, under)
        val onFunctional = blendOver(functionalKeys, under)
        val label = best(intArrayOf(DARK_LABEL, LIGHT_LABEL)) { minOf(ThemeContrast.ratio(it, onKeys), ThemeContrast.ratio(it, onFunctional)) }
        val strip = best(intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())) { ThemeContrast.ratio(it, backdrop) }
        val accents = if (light) LIGHT_ACCENTS else DARK_ACCENTS
        val accent = accents.firstOrNull { ThemeContrast.ratio(it, backdrop) >= MIN_ACCENT_RATIO }
            ?: best(accents) { ThemeContrast.ratio(it, backdrop) }
        val hint = withAlpha(label, HINT_ALPHA)
        return ThemePalette(
            accent = accent, background = backdrop, keys = keys, functionalKeys = functionalKeys, spaceBar = keys,
            text = label, hintText = hint, suggestionText = strip, spaceBarText = hint,
        )
    }

    private fun choice(
        id: String, @StringRes nameRes: Int, englishName: String, background: ThemeBackground, palette: ThemePalette,
        tier: ThemeTier, category: ThemeCategory,
    ): ThemeChoice {
        val theme = UserTheme(
            id = id, name = englishName, background = background, style = KeyboardTheme.STYLE_ROUNDED, borders = true,
            keyColor = opaque(palette.keys), labelColor = palette.text,
        )
        return ThemeChoice(
            id = id, nameRes = nameRes, palette = palette, tier = tier, category = category, style = theme.style,
            borders = theme.borders, userTheme = theme, builtIn = true,
        )
    }

    /** The English names, used only as the stored name of the [UserTheme]; what the user sees comes from [ThemeChoice.nameRes]. */
    private val artNames = mapOf(
        "great_wave" to "The Great Wave", "shower_bridge" to "Sudden Shower over Ōhashi", "water_lilies" to "Water Lilies",
        "wheat_stacks" to "Wheat Stacks", "cliff_walk" to "Cliff Walk at Pourville", "cypresses" to "Wheat Field with Cypresses",
        "irises" to "Irises", "bedroom" to "The Bedroom", "rainy_paris" to "Paris Street, Rainy Day", "two_sisters" to "Two Sisters",
        "sainte_victoire" to "Mont Sainte-Victoire", "rocky_mountains" to "The Rocky Mountains", "heart_of_andes" to "Heart of the Andes",
        "northeaster" to "Northeaster", "cherry_blossoms_print" to "Swallows and Cherry Blossoms",
        "bamboo" to "Bamboo Stream in Spring Rain", "seurat_jatte" to "A Sunday on La Grande Jatte",
    )

    /** One theme per painting, in the order of [ThemeArt.all]. */
    val pictures: List<ThemeChoice> = ThemeArt.all.map { art ->
        choice(
            ART_PREFIX + art.id, art.nameRes, artNames[art.id] ?: art.id, ThemeBackground.Asset(art.id),
            palette(art.average, art.keysAverage, PICTURE_KEY_ALPHA), ThemeTier.PREMIUM, ThemeCategory.PICTURE,
        )
    }

    private val backgroundThemeNames = mapOf(
        "dawn" to (R.string.theme_name_mk_bg_dawn to "Pink dawn"),
        "sea" to (R.string.theme_name_mk_bg_sea to "Sea breeze"),
        "forest" to (R.string.theme_name_mk_bg_forest to "Morning forest"),
        "dusk" to (R.string.theme_name_mk_bg_dusk to "Purple dusk"),
        "night" to (R.string.theme_name_mk_bg_night to "Starry night"),
        "dots" to (R.string.theme_name_mk_bg_dots to "Pink dots"),
        "waves" to (R.string.theme_name_mk_bg_waves to "Blue waves"),
        "stripes" to (R.string.theme_name_mk_bg_stripes to "Sand stripes"),
        "sunset" to (R.string.theme_name_mk_bg_sunset to "Sunset"),
        "peach" to (R.string.theme_name_mk_bg_peach to "Peach cream"),
        "lavender" to (R.string.theme_name_mk_bg_lavender to "Lilac sky"),
        "meadow" to (R.string.theme_name_mk_bg_meadow to "Spring meadow"),
        "deep_sea" to (R.string.theme_name_mk_bg_deep_sea to "Deep sea"),
        "aurora" to (R.string.theme_name_mk_bg_aurora to "Aurora"),
        "ember" to (R.string.theme_name_mk_bg_ember to "Warm ember"),
        "dots_night" to (R.string.theme_name_mk_bg_dots_night to "Night dots"),
        "waves_mint" to (R.string.theme_name_mk_bg_waves_mint to "Mint waves"),
        "stripes_rose" to (R.string.theme_name_mk_bg_stripes_rose to "Rose stripes"),
        "dots_sun" to (R.string.theme_name_mk_bg_dots_sun to "Sun dots"),
        "waves_deep" to (R.string.theme_name_mk_bg_waves_deep to "Deep waves"),
    )

    /** One theme per generated background, in the order of [BuiltinBackgrounds.all]: the first eight free, the new ones premium. */
    val backgrounds: List<ThemeChoice> = BuiltinBackgrounds.all.mapIndexed { index, spec ->
        val (nameRes, name) = backgroundThemeNames.getValue(spec.id)
        choice(
            BACKGROUND_PREFIX + spec.id, nameRes, name, ThemeBackground.Builtin(spec.id),
            palette(spec.averageColor, spec.averageColor, SOLID),
            if (index < BuiltinBackgrounds.FREE_COUNT) ThemeTier.FREE else ThemeTier.PREMIUM, ThemeCategory.BACKGROUND,
        )
    }

    /** Both groups, backgrounds first as the sections are shown. */
    val all: List<ThemeChoice> = backgrounds + pictures

    /** The painting behind a picture theme, or null for any other theme. */
    fun artworkOf(choice: ThemeChoice): Artwork? = (choice.userTheme?.background as? ThemeBackground.Asset)?.let { ThemeArt.byId(it.id) }
}
