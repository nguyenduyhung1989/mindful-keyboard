// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import kotlin.math.pow

/** Contrast rules shared by the theme tests. Each check has a name, so a theme can be exempt from one check only. */
object ThemeTestColors {
    const val TEXT_ON_KEYS = "text on keys"
    const val TEXT_ON_FUNCTIONAL_KEYS = "text on functional keys"
    const val TEXT_ON_SPACE_BAR = "text on space bar"
    const val TEXT_ON_BACKGROUND = "text on background"
    const val SUGGESTION_ON_BACKGROUND = "suggestion on background"
    const val HINT_ON_KEYS = "hint on keys"
    const val SPACE_BAR_TEXT = "space bar text"
    const val ACCENT_ON_BACKGROUND = "accent on background"
    const val KEYS_VS_BACKGROUND = "keys vs background"
    const val FUNCTIONAL_VS_LETTER_KEYS = "functional keys vs letter keys"

    private fun channel(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(color: Int) =
        0.2126 * channel((color shr 16) and 0xFF) + 0.7152 * channel((color shr 8) and 0xFF) + 0.0722 * channel(color and 0xFF)

    fun contrast(a: Int, b: Int): Double {
        val (x, y) = luminance(a) to luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /** [foreground] drawn on the opaque [background], as the keyboard does with the hint colours that have an alpha. */
    fun blend(foreground: Int, background: Int): Int {
        val a = (foreground ushr 24) / 255.0
        fun mix(shift: Int) = (((foreground shr shift) and 0xFF) * a + ((background shr shift) and 0xFF) * (1 - a)).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** The letter checks (contrast of at least 4.5) that [p] fails. */
    fun labelProblems(p: ThemePalette): List<String> = listOfNotNull(
        TEXT_ON_KEYS.takeIf { contrast(p.text, p.keys) < 4.5 },
        TEXT_ON_FUNCTIONAL_KEYS.takeIf { contrast(p.text, p.functionalKeys) < 4.5 },
        TEXT_ON_SPACE_BAR.takeIf { contrast(p.text, p.spaceBar) < 4.5 },
        TEXT_ON_BACKGROUND.takeIf { contrast(p.text, p.background) < 4.5 },
        SUGGESTION_ON_BACKGROUND.takeIf { contrast(p.suggestionText, p.background) < 4.5 },
    )

    /** The hint checks (contrast of at least 3) that [p] fails. */
    fun hintProblems(p: ThemePalette): List<String> = listOfNotNull(
        HINT_ON_KEYS.takeIf { contrast(blend(p.hintText, p.keys), p.keys) < 3.0 },
        SPACE_BAR_TEXT.takeIf { contrast(blend(p.spaceBarText, p.spaceBar), p.spaceBar) < 3.0 },
    )

    /** Whether the parts of the keyboard can be told apart; the accent is the action key and the gesture trail. */
    fun structureProblems(p: ThemePalette): List<String> = listOfNotNull(
        ACCENT_ON_BACKGROUND.takeIf { contrast(p.accent, p.background) < 3.0 },
        KEYS_VS_BACKGROUND.takeIf { p.background == p.keys },
        FUNCTIONAL_VS_LETTER_KEYS.takeIf { p.keys == p.functionalKeys },
    )
}
