// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import androidx.annotation.FontRes
import androidx.annotation.StringRes
import helium314.keyboard.latin.R

/** A background drawn by us: a calm gradient or a simple pattern, made on the device when needed (no image files). */
data class BuiltinBackground(
    val id: String,
    @StringRes val nameRes: Int,
    val kind: Kind,
    /** Gradient: the colours from top to bottom. Pattern: the base colour, then the colour of the pattern. */
    val colors: List<Int>,
) {
    enum class Kind { GRADIENT, DOTS, WAVES, STRIPES }

    /** The mean colour, used for the contrast check and the keyboard colours when no image is shown. */
    val averageColor: Int get() {
        fun mean(shift: Int) = colors.sumOf { (it shr shift) and 0xFF } / colors.size
        return (0xFF shl 24) or (mean(16) shl 16) or (mean(8) shl 8) or mean(0)
    }
}

object BuiltinBackgrounds {
    const val FALLBACK_COLOR = 0xFFE8EAED.toInt()

    private fun c(rgb: Int) = rgb or 0xFF000000.toInt()

    val all: List<BuiltinBackground> = listOf(
        BuiltinBackground("dawn", R.string.bg_name_dawn, BuiltinBackground.Kind.GRADIENT, listOf(c(0xF8DFCB), c(0xE6BFD6))),
        BuiltinBackground("sea", R.string.bg_name_sea, BuiltinBackground.Kind.GRADIENT, listOf(c(0xC9E8EC), c(0x6FA9BE))),
        BuiltinBackground("forest", R.string.bg_name_forest, BuiltinBackground.Kind.GRADIENT, listOf(c(0xD6E8D8), c(0x6C9A7C))),
        BuiltinBackground("dusk", R.string.bg_name_dusk, BuiltinBackground.Kind.GRADIENT, listOf(c(0x3B3560), c(0xB5738A))),
        BuiltinBackground("night", R.string.bg_name_night, BuiltinBackground.Kind.GRADIENT, listOf(c(0x0F1B2D), c(0x2B4A6B))),
        BuiltinBackground("dots", R.string.bg_name_dots, BuiltinBackground.Kind.DOTS, listOf(c(0xFBE9F0), c(0xF1BFD3))),
        BuiltinBackground("waves", R.string.bg_name_waves, BuiltinBackground.Kind.WAVES, listOf(c(0xDCEBF5), c(0xB3D2E8))),
        BuiltinBackground("stripes", R.string.bg_name_stripes, BuiltinBackground.Kind.STRIPES, listOf(c(0xF3E9D6), c(0xE3D0AB))),
        // the new ones (premium themes, see ImageThemes); the first eight above are the free ones
        BuiltinBackground("sunset", R.string.bg_name_sunset, BuiltinBackground.Kind.GRADIENT, listOf(c(0xF9D8A8), c(0xE27D8F))),
        BuiltinBackground("peach", R.string.bg_name_peach, BuiltinBackground.Kind.GRADIENT, listOf(c(0xFDE9DC), c(0xF4B9A2))),
        BuiltinBackground("lavender", R.string.bg_name_lavender, BuiltinBackground.Kind.GRADIENT, listOf(c(0xE8E0F6), c(0xA99BD8))),
        BuiltinBackground("meadow", R.string.bg_name_meadow, BuiltinBackground.Kind.GRADIENT, listOf(c(0xEDF6D8), c(0x86BC82))),
        BuiltinBackground("deep_sea", R.string.bg_name_deep_sea, BuiltinBackground.Kind.GRADIENT, listOf(c(0x16324F), c(0x3B7CA6))),
        BuiltinBackground("aurora", R.string.bg_name_aurora, BuiltinBackground.Kind.GRADIENT, listOf(c(0x0F2A3B), c(0x3FA68E))),
        BuiltinBackground("ember", R.string.bg_name_ember, BuiltinBackground.Kind.GRADIENT, listOf(c(0x2B1A2E), c(0xC4623F))),
        BuiltinBackground("dots_night", R.string.bg_name_dots_night, BuiltinBackground.Kind.DOTS, listOf(c(0x1E2745), c(0x3C4A78))),
        BuiltinBackground("waves_mint", R.string.bg_name_waves_mint, BuiltinBackground.Kind.WAVES, listOf(c(0xE4F5EC), c(0xA8D8C3))),
        BuiltinBackground("stripes_rose", R.string.bg_name_stripes_rose, BuiltinBackground.Kind.STRIPES, listOf(c(0xFCE7E9), c(0xEFB9C3))),
        BuiltinBackground("dots_sun", R.string.bg_name_dots_sun, BuiltinBackground.Kind.DOTS, listOf(c(0xFFF4D3), c(0xF6D27C))),
        BuiltinBackground("waves_deep", R.string.bg_name_waves_deep, BuiltinBackground.Kind.WAVES, listOf(c(0x15354D), c(0x2F719A))),
    )

    /** How many of [all] were there before the picture and background themes; they are the free ones. */
    const val FREE_COUNT = 8

    private val byId = all.associateBy { it.id }

    fun byId(id: String): BuiltinBackground? = byId[id]
}

/** A font for the key labels that comes with the app, or the system font. */
data class ThemeFont(
    val id: String,
    /** The font file in res/font, or 0 for the system font. */
    @FontRes val resId: Int,
    /** The name shown under the sample; null for the system font, which has a translated name. */
    val name: String?,
)

/** The fonts of the "Kiểu chữ" tab: all under the SIL Open Font License, all with Vietnamese letters (see README credits). */
object ThemeFonts {
    const val SYSTEM = "system"

    val all: List<ThemeFont> = listOf(
        ThemeFont(SYSTEM, 0, null),
        ThemeFont("be_vietnam_pro", R.font.mkfont_be_vietnam_pro, "Be Vietnam Pro"),
        ThemeFont("lora", R.font.mkfont_lora, "Lora"),
        ThemeFont("comfortaa", R.font.mkfont_comfortaa, "Comfortaa"),
        ThemeFont("patrick_hand", R.font.mkfont_patrick_hand, "Patrick Hand"),
        ThemeFont("pacifico", R.font.mkfont_pacifico, "Pacifico"),
    )

    private val byId = all.associateBy { it.id }

    /** The font with this id; an unknown id (e.g. from a newer version) means the system font. */
    fun byId(id: String): ThemeFont = byId[id] ?: all.first()

    /** A line with every Vietnamese letter, for the sample and the tests. */
    const val VIETNAMESE_SAMPLE = "Aa Ăă Ââ Êê Ôô Ơơ Ưư Đđ ạảãáà ẹẻẽéè ịỉĩíì ọỏõóò ụủũúù ỵỷỹýỳ"
}
