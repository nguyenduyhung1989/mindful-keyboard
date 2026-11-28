// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The touch effects: which one is drawn, the "remove animations" switch, and the particle pool. */
class TouchEffectsTest {
    private val drawn = TouchEffects.all.map { it.id }.filter { it != TouchEffects.OFF }

    @Test fun unknownEffectIsOff() {
        assertEquals(TouchEffects.OFF, TouchEffects.resolve(null))
        assertEquals(TouchEffects.OFF, TouchEffects.resolve("fireworks"))
        assertEquals(TouchEffects.STAR, TouchEffects.resolve("star"))
    }

    @Test fun thereAreSixOfOurOwnEffects() = assertEquals(6, drawn.size)

    @Test fun removingAnimationsTurnsEveryEffectOff() {
        for (id in TouchEffects.all.map { it.id }) {
            assertEquals(TouchEffects.OFF, TouchEffects.effective(id, 0f))
            assertEquals(id, TouchEffects.effective(id, 1f))
            assertEquals(id, TouchEffects.effective(id, 0.5f))
        }
        assertEquals(TouchEffects.OFF, TouchEffects.effective(TouchEffects.RIPPLE, -1f))
        assertEquals(TouchEffects.OFF, TouchEffects.effective("nonsense", 1f))
    }

    @Test fun everyEffectDrawsSomething() {
        for (id in drawn) {
            val pool = TouchEffectPool(Random(1))
            pool.spawn(id, 100f, 100f, 50f, now = 1000)
            assertTrue(pool.isBusy(1000), id)
            assertTrue(pool.activeCount(1400) > 0, id)
        }
    }

    @Test fun effectsEndAndTheViewStopsAskingForFrames() {
        for (id in drawn) {
            val pool = TouchEffectPool(Random(2))
            pool.spawn(id, 100f, 100f, 50f, now = 1000)
            assertFalse(pool.isBusy(3000), id)
            assertEquals(0, pool.activeCount(3000), id)
        }
    }

    @Test fun neverMoreParticlesThanTheCap() {
        for (id in drawn) {
            val pool = TouchEffectPool(Random(3))
            var maxActive = 0
            for (press in 0 until 200) { // fast typing: a key every 20 ms
                val now = 1000L + press * 20
                pool.spawn(id, 10f * press, 80f, 60f, now)
                maxActive = maxOf(maxActive, pool.activeCount(now + 150)) // some start a little later, count then too
                assertTrue(pool.activeCount(now) <= TouchEffectPool.CAPACITY, id)
            }
            assertTrue(maxActive in 1..TouchEffectPool.CAPACITY, "$id $maxActive")
        }
    }

    @Test fun bubblesRisePetalsFallStarsFlyOutwards() {
        val bubbles = TouchEffectPool(Random(5)).also { it.spawn(TouchEffects.BUBBLE, 100f, 100f, 50f, 0) }
        assertTrue((0 until 5).all { bubbles.positionY(it, 300) < 100f })
        val petals = TouchEffectPool(Random(5)).also { it.spawn(TouchEffects.PETAL, 100f, 100f, 50f, 0) }
        assertTrue((0 until 6).any { petals.positionY(it, 850) > 100f })
        val stars = TouchEffectPool(Random(5)).also { it.spawn(TouchEffects.STAR, 100f, 100f, 50f, 0) }
        assertTrue((0 until 5).all { Math.hypot((stars.positionX(it, 300) - 100f).toDouble(), (stars.positionY(it, 300) - 100f).toDouble()) > 10 })
    }

    @Test fun clearRemovesEverything() {
        val pool = TouchEffectPool(Random(6))
        pool.spawn(TouchEffects.SPARKLE, 1f, 1f, 50f, 0)
        pool.clear()
        assertFalse(pool.isBusy(0))
    }
}
