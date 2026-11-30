// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The colours of the settings app: every text colour must be readable (WCAG contrast of at least 4.5:1) on what it sits on. */
class MkColorsTest {
    private fun channel(value: Long): Double {
        val c = value / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun check(name: String, scheme: MkScheme) {
        val failures = scheme.textPairs
            .filter { (_, pair) -> contrast(pair.first, pair.second) < 4.5 }
            .map { (label, pair) -> "$name $label ${"%.2f".format(contrast(pair.first, pair.second))}" }
        assertTrue(failures.isEmpty(), "contrast below 4.5:1: $failures")
    }

    @Test fun lightSchemeIsReadable() = check("light", MkColors.light)

    @Test fun darkSchemeIsReadable() = check("dark", MkColors.dark)

    @Test fun contrastMathMatchesTheKnownExtremes() {
        assertEquals(21.0, contrast(0xFF000000, 0xFFFFFFFF), 0.001)
        assertEquals(1.0, contrast(0xFF123456, 0xFF123456), 0.001)
    }

    @Test fun primaryIsTheCalmSageTeal() {
        // around #2F7A64: green first, then blue, then red
        val p = MkColors.light.primary
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        assertTrue(g > b && b > r, "sage-teal has green > blue > red")
    }

    @Test fun containersAreSeenAgainstThePage() {
        // otherwise the 2dp gaps between rows would not be seen
        assertTrue(luminance(MkColors.dark.surfaceContainer) > luminance(MkColors.dark.background))
        assertTrue(luminance(MkColors.light.surfaceContainer) < luminance(MkColors.light.background))
    }

    @Test fun fourDifferentGroupAccents() {
        assertEquals(4, MkColors.light.accents.map { it.container }.toSet().size)
        assertEquals(4, MkColors.dark.accents.map { it.container }.toSet().size)
    }
}
