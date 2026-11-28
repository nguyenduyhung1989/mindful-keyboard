// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.utils

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import helium314.keyboard.latin.R

/**
 * The key-press sounds to choose from. [SYSTEM] is the sound of the phone itself (the default); the others are our own
 * short sounds made by `tools/sounds/make_sounds.py` and stored in `res/raw`.
 */
object KeySounds {
    const val SYSTEM = "system"

    /** The playback speed of a sample for a kind of key, so one sample gives a slightly different sound for each. */
    const val RATE_NORMAL = 1f
    const val RATE_SPACE = 0.88f
    const val RATE_DELETE = 0.8f
    const val RATE_ENTER = 1.15f

    /** The volume of our own sounds when the volume setting is "system default" (a negative value). */
    const val DEFAULT_VOLUME = 0.5f

    class Sound(val id: String, @StringRes val nameRes: Int, @RawRes val resId: Int)

    val all: List<Sound> = listOf(
        Sound(SYSTEM, R.string.key_sound_system, 0),
        Sound("soft_click", R.string.key_sound_soft_click, R.raw.key_soft_click),
        Sound("wood", R.string.key_sound_wood, R.raw.key_wood),
        Sound("wooden_fish", R.string.key_sound_wooden_fish, R.raw.key_wooden_fish),
        Sound("water_drop", R.string.key_sound_water_drop, R.raw.key_water_drop),
        Sound("bubble", R.string.key_sound_bubble, R.raw.key_bubble),
        Sound("bell", R.string.key_sound_bell, R.raw.key_bell),
        Sound("glass", R.string.key_sound_glass, R.raw.key_glass),
        Sound("paper", R.string.key_sound_paper, R.raw.key_paper),
        Sound("pebble", R.string.key_sound_pebble, R.raw.key_pebble),
        Sound("typewriter", R.string.key_sound_typewriter, R.raw.key_typewriter),
    )

    fun byId(id: String?): Sound? = all.firstOrNull { it.id == id }

    /** [id] if it names a sound, [SYSTEM] for anything unknown (an empty or damaged setting, a sound of a later version). */
    fun resolve(id: String?): String = byId(id)?.id ?: SYSTEM

    fun isSystem(id: String?) = resolve(id) == SYSTEM

    /** The playback speed for a key of the given kind. */
    fun rateFor(isSpace: Boolean, isDelete: Boolean, isEnter: Boolean): Float = when {
        isDelete -> RATE_DELETE
        isEnter -> RATE_ENTER
        isSpace -> RATE_SPACE
        else -> RATE_NORMAL
    }

    /** The volume to play our own sound at: the setting, or [DEFAULT_VOLUME] when the setting is "system default". */
    fun volumeFor(setting: Float): Float = if (setting < 0f) DEFAULT_VOLUME else setting.coerceAtMost(1f)
}
