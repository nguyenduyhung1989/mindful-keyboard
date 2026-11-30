// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The colours of the settings app, as plain ARGB numbers so they can be checked without any UI (see MkColorsTest).
 * They are the same on every phone: no dynamic colours. The themes of the keyboard itself never use them.
 */
class MkScheme(
    val primary: Long, val onPrimary: Long, val primaryContainer: Long, val onPrimaryContainer: Long,
    val secondary: Long, val onSecondary: Long, val secondaryContainer: Long, val onSecondaryContainer: Long,
    val tertiary: Long, val onTertiary: Long, val tertiaryContainer: Long, val onTertiaryContainer: Long,
    val error: Long, val onError: Long, val errorContainer: Long, val onErrorContainer: Long,
    val background: Long, val onBackground: Long, val surface: Long, val onSurface: Long,
    val surfaceVariant: Long, val onSurfaceVariant: Long,
    val surfaceContainerLowest: Long, val surfaceContainerLow: Long, val surfaceContainer: Long,
    val surfaceContainerHigh: Long, val surfaceContainerHighest: Long,
    val outline: Long, val outlineVariant: Long,
    val inverseSurface: Long, val inverseOnSurface: Long, val inversePrimary: Long,
    val amber: MkAccentColors, val violet: MkAccentColors,
) {
    /** The four colours that mark the groups of settings: green, blue, amber and violet. */
    val accents: List<MkAccentColors>
        get() = listOf(
            MkAccentColors(primaryContainer, onPrimaryContainer, primary),
            MkAccentColors(tertiaryContainer, onTertiaryContainer, tertiary),
            amber, violet,
        )

    /** Pairs of (name, text colour to colour behind it) that must have a contrast of at least 4.5:1. */
    val textPairs: List<Pair<String, Pair<Long, Long>>>
        get() = buildList {
            add("onPrimary/primary" to (onPrimary to primary))
            add("onPrimaryContainer/primaryContainer" to (onPrimaryContainer to primaryContainer))
            add("onSecondary/secondary" to (onSecondary to secondary))
            add("onSecondaryContainer/secondaryContainer" to (onSecondaryContainer to secondaryContainer))
            add("onTertiary/tertiary" to (onTertiary to tertiary))
            add("onTertiaryContainer/tertiaryContainer" to (onTertiaryContainer to tertiaryContainer))
            add("onError/error" to (onError to error))
            add("onErrorContainer/errorContainer" to (onErrorContainer to errorContainer))
            add("onBackground/background" to (onBackground to background))
            add("onSurface/surface" to (onSurface to surface))
            add("onSurface/surfaceContainer" to (onSurface to surfaceContainer))
            add("onSurface/surfaceContainerHigh" to (onSurface to surfaceContainerHigh))
            add("onSurfaceVariant/surfaceVariant" to (onSurfaceVariant to surfaceVariant))
            add("onSurfaceVariant/surface" to (onSurfaceVariant to surface))
            add("onSurfaceVariant/surfaceContainer" to (onSurfaceVariant to surfaceContainer))
            add("onSurfaceVariant/surfaceContainerHigh" to (onSurfaceVariant to surfaceContainerHigh))
            add("inverseOnSurface/inverseSurface" to (inverseOnSurface to inverseSurface))
            add("primary/surface (titles, links)" to (primary to surface))
            add("primary/surfaceContainerHigh (dialog buttons)" to (primary to surfaceContainerHigh))
            add("error/surface" to (error to surface))
            accents.forEachIndexed { i, a ->
                add("accent$i onContainer/container" to (a.onContainer to a.container))
                add("accent$i title/surface" to (a.title to surface))
            }
        }

    fun toColorScheme(dark: Boolean): ColorScheme {
        fun c(v: Long) = Color(v)
        return if (dark) darkColorScheme(
            primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
            inversePrimary = c(inversePrimary),
            secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
            tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
            background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
            surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(primary),
            inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
            error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
            outline = c(outline), outlineVariant = c(outlineVariant), scrim = Color.Black,
            surfaceBright = c(surfaceContainerHighest), surfaceDim = c(surfaceContainerLowest),
            surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
            surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
            surfaceContainerHighest = c(surfaceContainerHighest),
        ) else lightColorScheme(
            primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
            inversePrimary = c(inversePrimary),
            secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
            tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
            background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
            surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(primary),
            inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
            error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
            outline = c(outline), outlineVariant = c(outlineVariant), scrim = Color.Black,
            surfaceBright = c(surface), surfaceDim = c(surfaceContainerHighest),
            surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
            surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
            surfaceContainerHighest = c(surfaceContainerHighest),
        )
    }
}

/** A soft [container] with the [onContainer] colour for what is drawn on it (icon badges), and a [title] colour for text on the page. */
class MkAccentColors(val container: Long, val onContainer: Long, val title: Long)

object MkColors {
    val light = MkScheme(
        primary = 0xFF2A7260, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFFCDEBDD, onPrimaryContainer = 0xFF0A3A2D,
        secondary = 0xFF4A6358, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFD0E6DA, onSecondaryContainer = 0xFF14281F,
        tertiary = 0xFF3A6478, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFCDE7F5, onTertiaryContainer = 0xFF0B2A3A,
        error = 0xFFB3261E, onError = 0xFFFFFFFF, errorContainer = 0xFFF9DEDC, onErrorContainer = 0xFF410E0B,
        background = 0xFFF5FAF6, onBackground = 0xFF171D1A, surface = 0xFFF5FAF6, onSurface = 0xFF171D1A,
        surfaceVariant = 0xFFDCE5DF, onSurfaceVariant = 0xFF3F4944,
        surfaceContainerLowest = 0xFFFFFFFF, surfaceContainerLow = 0xFFEFF5F1, surfaceContainer = 0xFFE8EFEA,
        surfaceContainerHigh = 0xFFE2E9E4, surfaceContainerHighest = 0xFFDCE3DE,
        outline = 0xFF707974, outlineVariant = 0xFFBFC9C3,
        inverseSurface = 0xFF2B312E, inverseOnSurface = 0xFFECF2EE, inversePrimary = 0xFF8FD5BA,
        amber = MkAccentColors(0xFFF6E4C0, 0xFF3F2A00, 0xFF8A5A00),
        violet = MkAccentColors(0xFFE6DFF5, 0xFF2B1F4D, 0xFF62499A),
    )

    val dark = MkScheme(
        primary = 0xFF8FD5BA, onPrimary = 0xFF00382A, primaryContainer = 0xFF1C5242, onPrimaryContainer = 0xFFB0F2D8,
        secondary = 0xFFB2CCBF, onSecondary = 0xFF1E352B, secondaryContainer = 0xFF33493F, onSecondaryContainer = 0xFFCEE8DB,
        tertiary = 0xFFA6CBE0, onTertiary = 0xFF0B3446, tertiaryContainer = 0xFF244B5E, onTertiaryContainer = 0xFFCDE7F5,
        error = 0xFFF2B8B5, onError = 0xFF601410, errorContainer = 0xFF8C1D18, onErrorContainer = 0xFFF9DEDC,
        background = 0xFF0F1512, onBackground = 0xFFDFE4E0, surface = 0xFF0F1512, onSurface = 0xFFDFE4E0,
        surfaceVariant = 0xFF3F4944, onSurfaceVariant = 0xFFBEC9C2,
        surfaceContainerLowest = 0xFF0A0F0D, surfaceContainerLow = 0xFF171D1A, surfaceContainer = 0xFF1C2320,
        surfaceContainerHigh = 0xFF262D2A, surfaceContainerHighest = 0xFF313835,
        outline = 0xFF89938D, outlineVariant = 0xFF404944,
        inverseSurface = 0xFFDFE4E0, inverseOnSurface = 0xFF2B312E, inversePrimary = 0xFF2A7260,
        amber = MkAccentColors(0xFF4F3B10, 0xFFF9DFA8, 0xFFE8BE6A),
        violet = MkAccentColors(0xFF41366A, 0xFFE6DFF5, 0xFFC4B3F0),
    )
}
