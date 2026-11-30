// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What is behind the keys. Colours are ARGB. */
@Serializable
sealed interface ThemeBackground {
    /** The colour that stands for the whole background (the label contrast and the plain keyboard colours use it). */
    val averageColor: Int

    /** A plain colour. */
    @Serializable @SerialName("solid")
    data class Solid(val color: Int) : ThemeBackground {
        override val averageColor get() = color
    }

    /** One of our own generated backgrounds, see [BuiltinBackgrounds]. */
    @Serializable @SerialName("builtin")
    data class Builtin(val id: String) : ThemeBackground {
        override val averageColor get() = BuiltinBackgrounds.byId(id)?.averageColor ?: BuiltinBackgrounds.FALLBACK_COLOR
    }

    /**
     * A photo of the user. [source] is the name of the copy of the photo in the app's own storage, [turns] the number of
     * clockwise quarter turns, [crop] the frame in the turned photo, [blur] the blur radius and [average] the average
     * colour of the result (measured when the theme is saved).
     */
    @Serializable @SerialName("photo")
    data class Photo(
        val source: String,
        val turns: Int = 0,
        val crop: CropRect,
        val blur: Int = 0,
        val average: Int,
    ) : ThemeBackground {
        override val averageColor get() = average
    }

    /**
     * A painting that comes with the app (see [ThemeArt]); only its id is stored, never a copy of the picture. Themes
     * saved before this existed hold a solid, builtin or photo background and decode as before.
     */
    @Serializable @SerialName("asset")
    data class Asset(val id: String) : ThemeBackground {
        override val averageColor get() = ThemeArt.byId(id)?.average ?: BuiltinBackgrounds.FALLBACK_COLOR
    }

    val hasImage get() = this !is Solid
}

/** A theme made on the "Tạo chủ đề" screen and stored on the device. */
@Serializable
data class UserTheme(
    val id: String,
    val name: String,
    val background: ThemeBackground,
    val style: String = KeyboardTheme.STYLE_MATERIAL,
    val borders: Boolean = true,
    val keyColor: Int,
    val labelColor: Int,
    val fontId: String = ThemeFonts.SYSTEM,
    val fontScale: Float = 1f,
    /** The key-press sound this theme brings (an id of [helium314.keyboard.latin.utils.KeySounds]); null keeps the user's own choice. */
    val sound: String? = null,
    /** The touch effect this theme brings (an id of [helium314.keyboard.keyboard.internal.TouchEffects]); null keeps the user's own choice. */
    val effect: String? = null,
)

/** The pure rules for user themes: the colours they stand for, the stored list and the ids. */
object UserThemes {
    const val ID_PREFIX = "user_"
    const val MIN_FONT_SCALE = 0.7f
    const val MAX_FONT_SCALE = 1.3f

    val DEFAULT_BACKGROUND: ThemeBackground = ThemeBackground.Solid(MindfulThemes.LIGHT_PALETTE.background)
    const val DEFAULT_KEY_COLOR = 0xFFFFFFFF.toInt()
    const val DEFAULT_LABEL_COLOR = 0xFF37474F.toInt()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun isUserId(id: String) = id.startsWith(ID_PREFIX)

    /** A new theme with the default colours (the light theme), to start the creator with. */
    fun blank(id: String, name: String) = UserTheme(
        id = id, name = name, background = DEFAULT_BACKGROUND,
        keyColor = DEFAULT_KEY_COLOR, labelColor = DEFAULT_LABEL_COLOR,
    )

    private fun blend(from: Int, to: Int, part: Float): Int {
        fun mix(shift: Int) = (((from shr shift) and 0xFF) * (1 - part) + ((to shr shift) and 0xFF) * part).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun opaque(color: Int) = color or 0xFF000000.toInt()

    /**
     * The colours the keyboard is drawn with. The functional keys lean a little towards the label colour; the hint
     * letters are the label colour a little see-through; the accent is a calm blue that fits light or dark keys.
     */
    fun palette(theme: UserTheme): ThemePalette {
        val key = opaque(theme.keyColor)
        val label = opaque(theme.labelColor)
        val accent = if (ThemeContrast.luminance(key) > 0.4) 0xFF1A73E8.toInt() else 0xFF5E97F6.toInt()
        val hint = (0xB3 shl 24) or (label and 0xFFFFFF)
        return ThemePalette(
            accent = accent,
            background = opaque(theme.background.averageColor),
            keys = key,
            functionalKeys = blend(key, label, 0.12f),
            spaceBar = key,
            text = label,
            hintText = hint,
        )
    }

    /** What is hard to read in [theme], for the warning on the creator screen. */
    fun contrastIssues(theme: UserTheme) = ThemeContrast.issues(
        opaque(theme.labelColor), opaque(theme.keyColor), opaque(theme.background.averageColor), theme.borders,
    )

    /** The entry for the lists: the palette, the style and the borders of [theme] under its own name. */
    fun choice(theme: UserTheme) = ThemeChoice(
        id = theme.id, nameRes = 0, palette = palette(theme), tier = ThemeTier.FREE, category = ThemeCategory.DEFAULT,
        style = theme.style, borders = theme.borders, name = theme.name, userTheme = theme,
    )

    fun encode(themes: List<UserTheme>): String = json.encodeToString(themes)

    /** The stored list; anything unreadable gives an empty list, so a damaged value never breaks the settings. */
    fun decode(stored: String?): List<UserTheme> {
        if (stored.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<UserTheme>>(stored)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Replaces the theme with the same id, or adds [theme] as the newest (first) one. */
    fun upsert(themes: List<UserTheme>, theme: UserTheme): List<UserTheme> =
        if (themes.any { it.id == theme.id }) themes.map { if (it.id == theme.id) theme else it } else listOf(theme) + themes

    fun remove(themes: List<UserTheme>, id: String): List<UserTheme> = themes.filter { it.id != id }

    /** A fresh id ("user_" and eight hex digits) that is not used yet. [random] gives the digits. */
    fun newId(existing: Collection<String>, random: () -> Int): String {
        while (true) {
            val id = ID_PREFIX + "%08x".format(random())
            if (id !in existing) return id
        }
    }

    /** The first "<base> N" that is not used as a name yet. */
    fun defaultName(base: String, existing: Collection<String>): String {
        var n = existing.size + 1
        while ("$base $n" in existing) n++
        return "$base $n"
    }

    fun clampScale(scale: Float) = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
}
