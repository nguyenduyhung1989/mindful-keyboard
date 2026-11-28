// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

/**
 * The particles of the touch effects, in fixed arrays that are filled again and again: pressing a key never allocates,
 * and there are never more than [CAPACITY] particles (the oldest one is replaced). No Android classes, so it can be tested.
 * Distances are in pixels, times in milliseconds. A particle is alive from [born] until [born] + [life].
 */
class TouchEffectPool(private val random: Random = Random()) {
    val kind = IntArray(CAPACITY)
    val x = FloatArray(CAPACITY)
    val y = FloatArray(CAPACITY)
    val vx = FloatArray(CAPACITY) // pixels per second
    val vy = FloatArray(CAPACITY)
    val ay = FloatArray(CAPACITY) // pixels per second squared
    val size = FloatArray(CAPACITY)
    val rotation = FloatArray(CAPACITY) // degrees
    val spin = FloatArray(CAPACITY) // degrees per second
    val born = LongArray(CAPACITY)
    val life = IntArray(CAPACITY)
    private var next = 0

    /** Adds the particles of [effect] for a key pressed at ([cx], [cy]); [unit] is about the height of a key. */
    fun spawn(effect: String, cx: Float, cy: Float, unit: Float, now: Long) {
        when (effect) {
            TouchEffects.RIPPLE -> add(RING, cx, cy, 0f, 0f, 0f, unit * 0.95f, 0f, 0f, now, 600)
            TouchEffects.RIPPLE2 -> {
                add(RING, cx, cy, 0f, 0f, 0f, unit * 0.8f, 0f, 0f, now, 550)
                add(RING, cx, cy, 0f, 0f, 0f, unit * 1.3f, 0f, 0f, now + 130, 700)
            }
            TouchEffects.BUBBLE -> repeat(5) {
                val r = unit * (0.1f + 0.14f * random.nextFloat())
                add(BUBBLE, cx + unit * (random.nextFloat() - 0.5f) * 0.9f, cy + unit * 0.1f,
                    unit * (random.nextFloat() - 0.5f) * 0.4f, -unit * (1.1f + random.nextFloat()), 0f,
                    r, 0f, 0f, now + it * 40L, 800 + random.nextInt(250))
            }
            TouchEffects.STAR -> repeat(5) {
                val angle = (it + random.nextFloat() * 0.5f) * (2 * Math.PI.toFloat() / 5)
                val speed = unit * (1.5f + random.nextFloat())
                add(STAR, cx, cy, cos(angle) * speed, sin(angle) * speed, unit * 1.2f,
                    unit * 0.2f, random.nextFloat() * 72f, (random.nextFloat() - 0.5f) * 360f, now, 650)
            }
            TouchEffects.PETAL -> repeat(6) {
                add(PETAL, cx + unit * (random.nextFloat() - 0.5f) * 0.5f, cy,
                    unit * (random.nextFloat() - 0.5f) * 1.8f, -unit * (0.5f + random.nextFloat() * 0.6f), unit * 3.2f,
                    unit * (0.16f + 0.08f * random.nextFloat()), random.nextFloat() * 360f,
                    (random.nextFloat() - 0.5f) * 300f, now + it * 30L, 900 + random.nextInt(200))
            }
            TouchEffects.SPARKLE -> repeat(7) {
                val angle = random.nextFloat() * 2 * Math.PI.toFloat()
                val speed = unit * (0.5f + random.nextFloat() * 0.9f)
                add(SPARK, cx, cy, cos(angle) * speed, sin(angle) * speed, 0f,
                    unit * (0.1f + 0.1f * random.nextFloat()), random.nextFloat() * 90f, 0f,
                    now + random.nextInt(120), 450 + random.nextInt(150))
            }
        }
    }

    private fun add(
        k: Int, px: Float, py: Float, pvx: Float, pvy: Float, pay: Float,
        psize: Float, rot: Float, pspin: Float, start: Long, duration: Int,
    ) {
        val i = next
        next = (next + 1) % CAPACITY
        kind[i] = k; x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy; ay[i] = pay
        size[i] = psize; rotation[i] = rot; spin[i] = pspin; born[i] = start; life[i] = duration
    }

    /** How far through its life particle [i] is at [now]: 0..1, or -1 if it has not started or is over. */
    fun progress(i: Int, now: Long): Float {
        val age = now - born[i]
        if (age < 0 || age >= life[i]) return -1f
        return age.toFloat() / life[i]
    }

    fun positionX(i: Int, now: Long): Float = x[i] + vx[i] * (now - born[i]) / 1000f

    fun positionY(i: Int, now: Long): Float {
        val t = (now - born[i]) / 1000f
        return y[i] + vy[i] * t + 0.5f * ay[i] * t * t
    }

    /** The number of particles on screen at [now]. */
    fun activeCount(now: Long): Int {
        var count = 0
        for (i in 0 until CAPACITY) if (progress(i, now) >= 0f) count++
        return count
    }

    /** True while something is on screen or about to start (the view then keeps asking for new frames). */
    fun isBusy(now: Long): Boolean {
        for (i in 0 until CAPACITY) if (now < born[i] + life[i]) return true
        return false
    }

    fun clear() {
        for (i in 0 until CAPACITY) {
            born[i] = 0
            life[i] = 0
        }
    }

    companion object {
        const val CAPACITY = 40
        const val RING = 0
        const val BUBBLE = 1
        const val STAR = 2
        const val PETAL = 3
        const val SPARK = 4
    }
}
