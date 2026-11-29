// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful.ui

/**
 * The timing of the breathing exercise: breathe in for 4 s, out for 6 s, 3 times (30 s). Pure: it only turns the time since the
 * start into what the panel should show. Driven by real elapsed time, so the system's animation speed setting cannot change it.
 */
object BreathingTimeline {
    const val INHALE_MILLIS = 4_000L
    const val EXHALE_MILLIS = 6_000L
    const val CYCLES = 3
    const val TOTAL_MILLIS = (INHALE_MILLIS + EXHALE_MILLIS) * CYCLES

    enum class Phase { INHALE, EXHALE }

    /**
     * [cycle] is 1..[CYCLES], [secondsLeft] the whole seconds left in this phase (rounded up, so it counts 4,3,2,1),
     * [circleScale] 0 (smallest) .. 1 (largest), [finished] true once all cycles are done.
     */
    data class Frame(val cycle: Int, val phase: Phase, val secondsLeft: Int, val circleScale: Float, val finished: Boolean)

    fun frameAt(elapsedMillis: Long): Frame {
        if (elapsedMillis >= TOTAL_MILLIS) return Frame(CYCLES, Phase.EXHALE, 0, 0f, true)
        val t = maxOf(0L, elapsedMillis)
        val cycleLength = INHALE_MILLIS + EXHALE_MILLIS
        val cycle = (t / cycleLength).toInt() + 1
        val into = t % cycleLength
        return if (into < INHALE_MILLIS) {
            Frame(cycle, Phase.INHALE, secondsLeft(INHALE_MILLIS - into), ease(into.toFloat() / INHALE_MILLIS), false)
        } else {
            val intoExhale = into - INHALE_MILLIS
            Frame(cycle, Phase.EXHALE, secondsLeft(EXHALE_MILLIS - intoExhale), 1f - ease(intoExhale.toFloat() / EXHALE_MILLIS), false)
        }
    }

    private fun secondsLeft(millisLeft: Long): Int = ((millisLeft + 999) / 1000).toInt()

    /** Slow at both ends, like a breath. */
    private fun ease(x: Float): Float = x * x * (3f - 2f * x)
}
