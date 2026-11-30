// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R

// MindfulKey: the settings app has its own fixed colours (MkColors) and the Be Vietnam Pro typeface instead of the dynamic colours.

/** Be Vietnam Pro, made for Vietnamese: regular, medium and semi-bold. */
val MkFontFamily = FontFamily(
    Font(R.font.mkfont_be_vietnam_pro, FontWeight.Normal),
    Font(R.font.mkfont_be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.mkfont_be_vietnam_pro_semibold, FontWeight.SemiBold),
)

private fun style(weight: FontWeight, size: TextUnit, line: TextUnit, spacing: TextUnit = 0.sp) =
    TextStyle(fontFamily = MkFontFamily, fontWeight = weight, fontSize = size, lineHeight = line, letterSpacing = spacing)

/** Titles are semi-bold, labels medium, body regular. Body text is never smaller than 16sp. */
val MkTypography = Typography(
    displayLarge = style(FontWeight.SemiBold, 52.sp, 60.sp),
    displayMedium = style(FontWeight.SemiBold, 42.sp, 50.sp),
    displaySmall = style(FontWeight.SemiBold, 34.sp, 42.sp),
    headlineLarge = style(FontWeight.SemiBold, 32.sp, 40.sp),
    headlineMedium = style(FontWeight.SemiBold, 28.sp, 36.sp),
    headlineSmall = style(FontWeight.SemiBold, 24.sp, 32.sp),
    titleLarge = style(FontWeight.SemiBold, 22.sp, 30.sp),
    titleMedium = style(FontWeight.SemiBold, 18.sp, 26.sp),
    titleSmall = style(FontWeight.SemiBold, 16.sp, 24.sp),
    bodyLarge = style(FontWeight.Normal, 17.sp, 26.sp),
    bodyMedium = style(FontWeight.Normal, 16.sp, 24.sp),
    bodySmall = style(FontWeight.Normal, 16.sp, 22.sp),
    labelLarge = style(FontWeight.Medium, 16.sp, 22.sp),
    labelMedium = style(FontWeight.Medium, 14.sp, 20.sp),
    labelSmall = style(FontWeight.Medium, 12.sp, 16.sp),
)

/** The colour pair of one group of settings (icon badge and section title). */
class MkAccent(val container: Color, val onContainer: Color, val title: Color)

private fun MkAccentColors.toAccent() = MkAccent(Color(container), Color(onContainer), Color(title))

/** The four group colours of the current mode, in the order green, blue, amber, violet. */
val LocalMkAccents: ProvidableCompositionLocal<List<MkAccent>> = staticCompositionLocalOf {
    MkColors.light.accents.map { it.toAccent() }
}

/** The accent for group number [index]; the colours repeat after the fourth. */
@Composable
fun mkAccent(index: Int): MkAccent {
    val all = LocalMkAccents.current
    return all[index.mod(all.size)]
}

@Composable
fun Theme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme = if (dark) MkColors.dark else MkColors.light
    val colorScheme = remember(dark) { scheme.toColorScheme(dark) }
    val accents = remember(dark) { scheme.accents.map { it.toAccent() } }
    CompositionLocalProvider(LocalMkAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MkTypography,
            content = content
        )
    }
}

const val previewDark = true
