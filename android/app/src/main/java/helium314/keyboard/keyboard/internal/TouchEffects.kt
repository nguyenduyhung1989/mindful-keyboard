// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import android.content.Context
import android.provider.Settings
import androidx.annotation.StringRes
import helium314.keyboard.latin.R

/** The touch effects drawn over the keyboard when a key is pressed. They are off by default. */
object TouchEffects {
    const val OFF = "off"
    const val RIPPLE = "ripple"
    const val RIPPLE2 = "ripple2"
    const val BUBBLE = "bubble"
    const val STAR = "star"
    const val PETAL = "petal"
    const val SPARKLE = "sparkle"

    class Effect(val id: String, @StringRes val nameRes: Int)

    val all: List<Effect> = listOf(
        Effect(OFF, R.string.touch_effect_off),
        Effect(RIPPLE, R.string.touch_effect_ripple),
        Effect(RIPPLE2, R.string.touch_effect_ripple2),
        Effect(BUBBLE, R.string.touch_effect_bubble),
        Effect(STAR, R.string.touch_effect_star),
        Effect(PETAL, R.string.touch_effect_petal),
        Effect(SPARKLE, R.string.touch_effect_sparkle),
    )

    fun byId(id: String?): Effect? = all.firstOrNull { it.id == id }

    /** [id] if it names an effect, [OFF] for anything unknown. */
    fun resolve(id: String?): String = byId(id)?.id ?: OFF

    /**
     * The effect to draw: the chosen one, but none at all when the system animation scale is 0 (the "remove animations"
     * accessibility setting), because the effects are animations.
     */
    fun effective(pref: String?, animatorScale: Float): String = if (animatorScale <= 0f) OFF else resolve(pref)

    /** The system's animation scale; 1 when it cannot be read. */
    fun animatorScale(context: Context): Float = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    } catch (_: Exception) {
        1f
    }
}
