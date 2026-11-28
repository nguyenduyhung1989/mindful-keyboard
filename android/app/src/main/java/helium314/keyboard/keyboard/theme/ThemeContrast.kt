// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import kotlin.math.pow

/** Readability of the key labels (WCAG contrast ratio). Too little contrast is only warned about, never blocked. */
object ThemeContrast {
    /** The ratio below which normal text is hard to read (WCAG AA). */
    const val MIN_RATIO = 4.5

    private fun channel(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(color: Int): Double =
        0.2126 * channel((color shr 16) and 0xFF) + 0.7152 * channel((color shr 8) and 0xFF) + 0.0722 * channel(color and 0xFF)

    /** The contrast ratio of two opaque colours, from 1 (the same) to 21 (black on white). Alpha is ignored. */
    fun ratio(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    fun isReadable(label: Int, surface: Int) = ratio(label, surface) >= MIN_RATIO

    /** What is hard to read in a theme. */
    enum class Issue { LABEL_ON_KEY, LABEL_ON_BACKGROUND }

    /**
     * The things to warn about. With key borders the label sits on the key colour; without borders the keys are not
     * drawn and the label sits directly on the background (for a photo or a pattern, its average colour [backgroundColor]).
     */
    fun issues(labelColor: Int, keyColor: Int, backgroundColor: Int, borders: Boolean): List<Issue> = buildList {
        if (borders && !isReadable(labelColor, keyColor)) add(Issue.LABEL_ON_KEY)
        if (!borders && !isReadable(labelColor, backgroundColor)) add(Issue.LABEL_ON_BACKGROUND)
    }
}
