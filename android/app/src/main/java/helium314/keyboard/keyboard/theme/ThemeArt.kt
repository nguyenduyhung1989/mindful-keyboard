// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import androidx.annotation.StringRes
import helium314.keyboard.latin.R
import kotlin.math.roundToInt

/**
 * A painting that ships in the APK (assets/themes/art): a 1440x960 picture and a 360x240 thumbnail. [average] is the
 * mean colour of the whole picture, [keysAverage] the mean of its lower two thirds, where the keys sit. Both are copied
 * from CREDITS.tsv, which also holds the credit of every painting; a test keeps the two in step.
 */
data class Artwork(val id: String, @StringRes val nameRes: Int, val average: Int, val keysAverage: Int)

/** The bundled paintings, the files they live in and how a picture is fitted to the keyboard. */
object ThemeArt {
    const val DIR = "themes/art"
    const val FULL_WIDTH = 1440
    const val THUMB_WIDTH = 360
    const val THUMB_HEIGHT = 240

    fun fullPath(id: String) = "$DIR/$id.webp"

    /** The small picture for tiles; a grid never decodes [fullPath]. */
    fun thumbPath(id: String) = "$DIR/${id}_thumb.webp"

    val all: List<Artwork> = listOf(
        Artwork("great_wave", R.string.theme_name_mk_art_great_wave, 0xFFA8A395.toInt(), 0xFF999990.toInt()),
        Artwork("shower_bridge", R.string.theme_name_mk_art_shower_bridge, 0xFF9B9D8D.toInt(), 0xFFA4A48F.toInt()),
        Artwork("water_lilies", R.string.theme_name_mk_art_water_lilies, 0xFF537583.toInt(), 0xFF517688.toInt()),
        Artwork("wheat_stacks", R.string.theme_name_mk_art_wheat_stacks, 0xFF8D877E.toInt(), 0xFF7D7770.toInt()),
        Artwork("cliff_walk", R.string.theme_name_mk_art_cliff_walk, 0xFF88908E.toInt(), 0xFF868A7B.toInt()),
        Artwork("cypresses", R.string.theme_name_mk_art_cypresses, 0xFF77816E.toInt(), 0xFF6E755A.toInt()),
        Artwork("irises", R.string.theme_name_mk_art_irises, 0xFFA1AAA8.toInt(), 0xFF98A4A1.toInt()),
        Artwork("bedroom", R.string.theme_name_mk_art_bedroom, 0xFF8B8568.toInt(), 0xFF908258.toInt()),
        Artwork("rainy_paris", R.string.theme_name_mk_art_rainy_paris, 0xFF777979.toInt(), 0xFF66696A.toInt()),
        Artwork("two_sisters", R.string.theme_name_mk_art_two_sisters, 0xFF75726D.toInt(), 0xFF696B67.toInt()),
        Artwork("sainte_victoire", R.string.theme_name_mk_art_sainte_victoire, 0xFF627069.toInt(), 0xFF656B58.toInt()),
        Artwork("rocky_mountains", R.string.theme_name_mk_art_rocky_mountains, 0xFF828375.toInt(), 0xFF645E46.toInt()),
        Artwork("heart_of_andes", R.string.theme_name_mk_art_heart_of_andes, 0xFF796B4B.toInt(), 0xFF655124.toInt()),
        Artwork("northeaster", R.string.theme_name_mk_art_northeaster, 0xFF6B787D.toInt(), 0xFF606F73.toInt()),
        Artwork("cherry_blossoms_print", R.string.theme_name_mk_art_cherry_blossoms_print, 0xFFCDC3A7.toInt(), 0xFFCDC3A7.toInt()),
        Artwork("bamboo", R.string.theme_name_mk_art_bamboo, 0xFFBBAC90.toInt(), 0xFFBDAF92.toInt()),
        Artwork("seurat_jatte", R.string.theme_name_mk_art_seurat_jatte, 0xFF707167.toInt(), 0xFF6F6F65.toInt()),
    )

    private val byId = all.associateBy { it.id }

    fun byId(id: String): Artwork? = byId[id]

    /**
     * The part of a [sourceWidth] x [sourceHeight] picture that covers a [targetWidth] x [targetHeight] area without
     * stretching: the biggest frame of the target's shape, in the middle.
     */
    fun coverRect(sourceWidth: Int, sourceHeight: Int, targetWidth: Int, targetHeight: Int): PixelRect {
        val targetAspect = targetWidth.toFloat() / targetHeight
        val width: Int
        val height: Int
        if (sourceWidth.toFloat() / sourceHeight > targetAspect) {
            height = sourceHeight
            width = (sourceHeight * targetAspect).roundToInt().coerceIn(1, sourceWidth)
        } else {
            width = sourceWidth
            height = (sourceWidth / targetAspect).roundToInt().coerceIn(1, sourceHeight)
        }
        val left = (sourceWidth - width) / 2
        val top = (sourceHeight - height) / 2
        return PixelRect(left, top, left + width, top + height)
    }
}
