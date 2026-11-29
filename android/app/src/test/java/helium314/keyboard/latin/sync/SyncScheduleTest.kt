// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncScheduleTest {
    private val now = TimeUnit.DAYS.toMillis(100)
    private val hour = TimeUnit.HOURS.toMillis(1)
    private val minute = TimeUnit.MINUTES.toMillis(1)

    private fun due(enabled: Boolean = true, success: Long = 0, attempt: Long = 0, failure: SyncFailure? = null) =
        SyncSchedule.isDue(enabled, now, success, attempt, failure)

    @Test fun neverWhenTurnedOff() {
        assertFalse(due(enabled = false))
        assertFalse(due(enabled = false, success = now - 24 * hour))
    }

    @Test fun firstTimeAfterTurningOnIsDue() {
        assertTrue(due())
    }

    @Test fun atMostEverySixHours() {
        assertFalse(due(success = now - 5 * hour - 59 * minute, attempt = now - 5 * hour - 59 * minute))
        assertTrue(due(success = now - 6 * hour, attempt = now - 6 * hour))
        assertTrue(due(success = now - 30 * hour, attempt = now - 30 * hour))
    }

    @Test fun clockThatWentBackIsDueInsteadOfBlockedForever() {
        assertTrue(due(success = now + 10 * hour, attempt = now + 10 * hour))
    }

    @Test fun networkOrServerProblemsAreRetriedAfterFifteenMinutes() {
        for (failure in listOf(SyncFailure.NO_NETWORK, SyncFailure.SERVER, SyncFailure.LOCAL_NOT_READY, SyncFailure.CHANGED_DURING_SYNC, SyncFailure.OTHER)) {
            assertFalse(due(success = now - 50 * hour, attempt = now - 14 * minute, failure = failure), "$failure")
            assertTrue(due(success = now - 50 * hour, attempt = now - 15 * minute, failure = failure), "$failure")
        }
    }

    @Test fun problemsOnlyTheUserCanFixAreNotRetriedByTheKeyboard() {
        for (failure in listOf(SyncFailure.NEEDS_SIGN_IN, SyncFailure.NOT_ALLOWED, SyncFailure.NOT_AVAILABLE, SyncFailure.BAD_REMOTE_DATA)) {
            assertFalse(due(success = now - 50 * hour, attempt = now - 50 * hour, failure = failure), "$failure")
        }
    }

    @Test fun googleStatusCodesBecomePlainFailures() {
        assertEquals(SyncFailure.NOT_ALLOWED, GoogleStatus.failureOf(10)) // DEVELOPER_ERROR: app not registered yet
        assertEquals(SyncFailure.NO_NETWORK, GoogleStatus.failureOf(7))
        assertEquals(SyncFailure.NEEDS_SIGN_IN, GoogleStatus.failureOf(4))
        assertEquals(SyncFailure.NEEDS_SIGN_IN, GoogleStatus.failureOf(16))
        assertEquals(SyncFailure.NEEDS_SIGN_IN, GoogleStatus.failureOf(12501))
        assertEquals(SyncFailure.NOT_AVAILABLE, GoogleStatus.failureOf(17))
        assertEquals(SyncFailure.OTHER, GoogleStatus.failureOf(8))
    }
}
