// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import helium314.keyboard.latin.mindful.ui.BreathingTimeline
import helium314.keyboard.latin.mindful.ui.BreathingTimeline.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BreathingTimelineTest {
    private fun frame(ms: Long) = BreathingTimeline.frameAt(ms)

    @Test fun startsInhalingWithASmallCircle() {
        val f = frame(0)
        assertEquals(1, f.cycle)
        assertEquals(Phase.INHALE, f.phase)
        assertEquals(4, f.secondsLeft)
        assertEquals(0f, f.circleScale, 0.001f)
        assertFalse(f.finished)
    }

    @Test fun inhaleTakesFourSecondsAndExhaleSix() {
        assertEquals(Phase.INHALE, frame(3_999).phase)
        assertEquals(Phase.EXHALE, frame(4_000).phase)
        assertEquals(1f, frame(4_000).circleScale, 0.001f)
        assertEquals(Phase.EXHALE, frame(9_999).phase)
        val second = frame(10_000)
        assertEquals(2, second.cycle)
        assertEquals(Phase.INHALE, second.phase)
    }

    @Test fun circleGrowsThenShrinks() {
        assertTrue(frame(1_000).circleScale < frame(3_000).circleScale)
        assertTrue(frame(5_000).circleScale > frame(8_000).circleScale)
        assertEquals(0.5f, frame(2_000).circleScale, 0.001f)
        assertEquals(0.5f, frame(7_000).circleScale, 0.001f)
    }

    @Test fun countdownSecondsRoundUp() {
        assertEquals(4, frame(1).secondsLeft)
        assertEquals(1, frame(3_999).secondsLeft)
        assertEquals(6, frame(4_000).secondsLeft)
        assertEquals(1, frame(9_999).secondsLeft)
    }

    @Test fun threeCyclesThenFinished() {
        assertEquals(3, frame(20_000).cycle)
        assertEquals(3, frame(29_999).cycle)
        assertFalse(frame(29_999).finished)
        val end = frame(30_000)
        assertTrue(end.finished)
        assertEquals(3, end.cycle)
        assertTrue(frame(99_999).finished)
    }
}
