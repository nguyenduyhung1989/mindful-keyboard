// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MindfulPolicyTest {
    private val vietnam = TimeZone.getTimeZone("GMT+7")
    private val hour = TimeUnit.HOURS.toMillis(1)
    private val minute = TimeUnit.MINUTES.toMillis(1)
    private val second = 1000L

    /** 2026-03-10 at the given local time in Vietnam. */
    private fun at(hourOfDay: Int, minuteOfHour: Int = 0): Long =
        Calendar.getInstance(vietnam).apply { clear(); set(2026, Calendar.MARCH, 10, hourOfDay, minuteOfHour, 0) }.timeInMillis

    private var now = at(12)
    private val policy = MindfulPolicy({ now }, { vietnam })
    private val on = MindfulSettings(enabled = true, nudges = true, sendPause = true, checkInHours = 4, journal = true)

    private val angry2 = MoodReading(Mood.ANGRY, 2)
    private val angry3 = MoodReading(Mood.ANGRY, 3)
    private val sad2 = MoodReading(Mood.SAD, 2)
    private val stressed2 = MoodReading(Mood.STRESSED, 2)

    // ---- nudge ----

    @Test fun nudgesAClearlyNegativeMessage() {
        assertTrue(policy.shouldNudge(on, 1, angry2))
    }

    @Test fun noNudgeBelowClearIntensityOrForNonNegativeMoods() {
        assertFalse(policy.shouldNudge(on, 1, MoodReading(Mood.ANGRY, 1)))
        assertFalse(policy.shouldNudge(on, 1, MoodReading.NONE))
        assertFalse(policy.shouldNudge(on, 1, MoodReading(Mood.POSITIVE, 3)))
    }

    @Test fun noNudgeWhenTurnedOff() {
        assertFalse(policy.shouldNudge(on.copy(enabled = false), 1, angry3))
        assertFalse(policy.shouldNudge(on.copy(nudges = false), 1, angry3))
        // the refusals did not use up the nudge
        assertTrue(policy.shouldNudge(on, 1, angry3))
    }

    @Test fun oncePerMoodInASession() {
        assertTrue(policy.shouldNudge(on, 1, angry2))
        assertFalse(policy.shouldNudge(on, 1, angry3))
        assertTrue(policy.shouldNudge(on, 1, sad2)) // another mood is a new reason
        assertFalse(policy.shouldNudge(on, 1, sad2))
    }

    @Test fun aNewSessionMayNudgeAgain() {
        assertTrue(policy.shouldNudge(on, 1, angry2))
        assertTrue(policy.shouldNudge(on, 2, angry2))
    }

    @Test fun noMoreNudgesInASessionAfterADismiss() {
        assertTrue(policy.shouldNudge(on, 1, angry2))
        policy.onNudgeDismissed(1)
        assertFalse(policy.shouldNudge(on, 1, sad2))
        assertFalse(policy.shouldNudge(on, 1, stressed2))
        assertTrue(policy.shouldNudge(on, 2, sad2)) // other text field: fine
    }

    @Test fun aDismissFromAnOldSessionChangesNothing() {
        assertTrue(policy.shouldNudge(on, 1, angry2))
        assertTrue(policy.shouldNudge(on, 2, angry2))
        policy.onNudgeDismissed(1)
        assertTrue(policy.shouldNudge(on, 2, sad2))
    }

    @Test fun atMostFourNudgesInARollingHour() {
        repeat(4) { assertTrue(policy.shouldNudge(on, it + 1L, angry2)) }
        assertFalse(policy.shouldNudge(on, 5, angry2))
        now += 59 * minute
        assertFalse(policy.shouldNudge(on, 6, angry2))
        now += 1 * minute + 1 // the first nudge is now more than an hour old
        for (session in 7L..10L) assertTrue(policy.shouldNudge(on, session, angry2)) // the old four have left the hour
        assertFalse(policy.shouldNudge(on, 11, angry2)) // four new ones within the hour
    }

    // ---- send pause ----

    @Test fun firstSendOfAStrongNegativeMessageWarnsSecondSends() {
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
        now += 9 * second
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, angry3))
        // sending resets: the next message warns again
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
    }

    @Test fun aSecondPressAfterTenSecondsWarnsAgain() {
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
        now += 10 * second + 1
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
        now += 10 * second
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, angry3))
    }

    @Test fun aChangedReadingOrANewSessionResetsTheWarning() {
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, MoodReading(Mood.SAD, 3)))
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 2, MoodReading(Mood.SAD, 3)))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 2, MoodReading(Mood.SAD, 3)))
    }

    @Test fun aWeakerReadingSendsAtOnceAndForgetsTheWarning() {
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, angry2))
        assertEquals(SendDecision.WARN, policy.onSendPressed(on, 1, angry3)) // starts over
    }

    @Test fun sendIsNeverHeldBackWhenOffOrNotASendKey() {
        assertEquals(SendDecision.SEND, policy.onSendPressed(on.copy(enabled = false), 1, angry3))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on.copy(sendPause = false), 1, angry3))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, angry3, enterIsSend = false))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, MoodReading(Mood.POSITIVE, 3)))
        assertEquals(SendDecision.SEND, policy.onSendPressed(on, 1, MoodReading.NONE))
    }

    // ---- check-in ----

    @Test fun checkInWhenTheIntervalHasPassed() {
        now = at(12)
        assertTrue(policy.shouldCheckIn(on, 0, false)) // never asked
        assertTrue(policy.shouldCheckIn(on, now - 4 * hour, false))
        assertFalse(policy.shouldCheckIn(on, now - 4 * hour + 1, false))
        assertFalse(policy.shouldCheckIn(on.copy(checkInHours = 2), now - 2 * hour + 1, false))
        assertTrue(policy.shouldCheckIn(on.copy(checkInHours = 2), now - 2 * hour, false))
        assertFalse(policy.shouldCheckIn(on.copy(checkInHours = 24), now - 23 * hour, false))
        assertTrue(policy.shouldCheckIn(on.copy(checkInHours = 24), now - 24 * hour, false))
    }

    @Test fun noCheckInWhenOff() {
        assertFalse(policy.shouldCheckIn(on.copy(enabled = false), 0, false))
        assertFalse(policy.shouldCheckIn(on.copy(checkInHours = 0), 0, false))
    }

    @Test fun noCheckInInPasswordOrNumberFields() {
        assertFalse(policy.shouldCheckIn(on, 0, true))
    }

    @Test fun checkInOnlyBetween7And22LocalTime() {
        now = at(6, 59)
        assertFalse(policy.shouldCheckIn(on, 0, false))
        now = at(7, 0)
        assertTrue(policy.shouldCheckIn(on, 0, false))
        now = at(21, 59)
        assertTrue(policy.shouldCheckIn(on, 0, false))
        now = at(22, 0)
        assertFalse(policy.shouldCheckIn(on, 0, false))
        now = at(2, 0)
        assertFalse(policy.shouldCheckIn(on, 0, false))
    }

    @Test fun theLocalTimeZoneDecidesNotUtc() {
        // 12:00 in Vietnam is 05:00 UTC (too early there); 22:30 in Vietnam is 15:30 UTC (still day there)
        now = at(12)
        assertEquals(5, Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY))
        assertTrue(policy.shouldCheckIn(on, 0, false))
        now = at(22, 30)
        assertFalse(policy.shouldCheckIn(on, 0, false))
    }

    // ---- journal ----

    @Test fun typingIsRecordedOncePerMoodPerSessionWithTheStrongest() {
        assertTrue(policy.onTypingReading(on, 1, MoodReading(Mood.ANGRY, 1)).isEmpty()) // too weak
        now += second
        assertTrue(policy.onTypingReading(on, 1, angry2).isEmpty())
        val t3 = now + second
        now = t3
        assertTrue(policy.onTypingReading(on, 1, angry3).isEmpty())
        now += second
        assertTrue(policy.onTypingReading(on, 1, angry2).isEmpty()) // weaker again: nothing new
        assertTrue(policy.onTypingReading(on, 1, sad2).isEmpty())
        val events = policy.onSessionEnd(on)
        assertEquals(
            setOf(MoodEvent(t3, Mood.ANGRY, 3, MoodSource.TYPING), MoodEvent(now, Mood.SAD, 2, MoodSource.TYPING)),
            events.toSet()
        )
        assertEquals(2, events.size)
        assertTrue(policy.onSessionEnd(on).isEmpty()) // handed out once
    }

    @Test fun positiveTypingIsRecordedToo() {
        policy.onTypingReading(on, 1, MoodReading(Mood.POSITIVE, 2))
        assertEquals(listOf(Mood.POSITIVE), policy.onSessionEnd(on).map { it.mood })
    }

    @Test fun weakAndNeutralTypingIsNeverRecorded() {
        policy.onTypingReading(on, 1, MoodReading(Mood.SAD, 1))
        policy.onTypingReading(on, 1, MoodReading.NONE)
        policy.onTypingReading(on, 1, MoodReading(Mood.POSITIVE, 1))
        assertTrue(policy.onSessionEnd(on).isEmpty())
    }

    @Test fun aNewSessionHandsOutTheOldSessionsEvents() {
        policy.onTypingReading(on, 1, angry2)
        val handedOut = policy.onTypingReading(on, 2, sad2)
        assertEquals(listOf(Mood.ANGRY), handedOut.map { it.mood })
        assertEquals(listOf(Mood.SAD), policy.onSessionEnd(on).map { it.mood })
    }

    @Test fun nothingIsRecordedWhenTheJournalOrTheLayerIsOff() {
        assertTrue(policy.onTypingReading(on.copy(journal = false), 1, angry3).isEmpty())
        assertTrue(policy.onTypingReading(on.copy(enabled = false), 1, angry3).isEmpty())
        assertTrue(policy.onSessionEnd(on).isEmpty())
        // turned off while a session was running: what was gathered is dropped, not written
        policy.onTypingReading(on, 2, angry3)
        assertTrue(policy.onSessionEnd(on.copy(journal = false)).isEmpty())
        assertTrue(policy.onSessionEnd(on).isEmpty())
    }

    @Test fun checkInAnswersMapToMoodsAndAreAlwaysRecordedWhenTheJournalIsOn() {
        val expected = mapOf(
            CheckInAnswer.GREAT to MoodReading(Mood.POSITIVE, 2),
            CheckInAnswer.OK to MoodReading(Mood.POSITIVE, 1),
            CheckInAnswer.TIRED to MoodReading(Mood.STRESSED, 2),
            CheckInAnswer.SAD to MoodReading(Mood.SAD, 2),
            CheckInAnswer.ANGRY to MoodReading(Mood.ANGRY, 2),
        )
        assertEquals(5, CheckInAnswer.entries.size)
        for ((answer, reading) in expected) {
            val event = assertNotNull(policy.checkInEvent(on, answer))
            assertEquals(MoodEvent(now, reading.mood, reading.intensity, MoodSource.CHECK_IN), event)
            assertEquals(reading, answer.reading)
        }
        assertEquals(
            listOf("😄", "🙂", "😩", "😔", "😠"),
            listOf(CheckInAnswer.GREAT, CheckInAnswer.OK, CheckInAnswer.TIRED, CheckInAnswer.SAD, CheckInAnswer.ANGRY).map { it.emoji }
        )
        // even a second answer in the same session
        assertNotNull(policy.checkInEvent(on, CheckInAnswer.SAD))
        assertNull(policy.checkInEvent(on.copy(journal = false), CheckInAnswer.SAD))
        assertNull(policy.checkInEvent(on.copy(enabled = false), CheckInAnswer.SAD))
    }
}
