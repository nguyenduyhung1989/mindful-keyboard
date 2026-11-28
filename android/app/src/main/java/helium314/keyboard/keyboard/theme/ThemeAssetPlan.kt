// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

/**
 * What the last applied user theme wrote into the places HeliBoard has only one of: the background image, the custom
 * font and the font scale. Only what the theme wrote is taken away again, so a background or font the user set up
 * under Appearance is never deleted behind their back.
 */
data class ThemeOwnership(val background: Boolean = false, val font: Boolean = false, val scale: Boolean = false) {
    fun encode(): String = listOfNotNull("bg".takeIf { background }, "font".takeIf { font }, "scale".takeIf { scale }).joinToString(",")

    companion object {
        fun decode(stored: String?): ThemeOwnership {
            val parts = stored.orEmpty().split(",").map { it.trim() }
            return ThemeOwnership("bg" in parts, "font" in parts, "scale" in parts)
        }
    }
}

enum class SlotAction { KEEP, WRITE, CLEAR }

/** What to do with the background image, the custom font and the font scale when a theme is applied. */
data class AssetPlan(
    val background: SlotAction,
    val font: SlotAction,
    /** The font scale to set, or null to leave it alone. */
    val scale: Float?,
    val owned: ThemeOwnership,
) {
    companion object {
        /**
         * The plan for applying [theme] (null: a built-in theme) after a theme whose leftovers are [previous].
         * A user theme always decides the background itself: its image, or no image for a plain colour.
         */
        fun forApplying(previous: ThemeOwnership, theme: UserTheme?): AssetPlan {
            if (theme == null) return AssetPlan(
                background = if (previous.background) SlotAction.CLEAR else SlotAction.KEEP,
                font = if (previous.font) SlotAction.CLEAR else SlotAction.KEEP,
                scale = if (previous.scale) 1f else null,
                owned = ThemeOwnership(),
            )
            val hasImage = theme.background.hasImage
            val ownFont = theme.fontId != ThemeFonts.SYSTEM
            val scale = UserThemes.clampScale(theme.fontScale)
            val ownScale = scale != 1f
            return AssetPlan(
                background = if (hasImage) SlotAction.WRITE else SlotAction.CLEAR,
                font = when {
                    ownFont -> SlotAction.WRITE
                    previous.font -> SlotAction.CLEAR
                    else -> SlotAction.KEEP
                },
                scale = if (ownScale || previous.scale) scale else null,
                owned = ThemeOwnership(background = hasImage, font = ownFont, scale = ownScale),
            )
        }
    }
}
