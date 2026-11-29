// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncPlannerTest {
    private val old = dict(words = mapOf("cũ" to word(3, 1_000)))
    private val recent = dict(words = mapOf("mới" to word(2, 9_000)))
    private fun vi(d: LearnedDictionary, epoch: Long = 0) = LearnedData(epoch, mapOf("vi" to d))

    @Test fun noFileInGoogleDriveYetUploadsThisPhone() {
        val plan = SyncPlanner.plan(vi(old), null)
        assertEquals(vi(old), plan.target)
        assertTrue(plan.upload)
        assertFalse(plan.wipeLocalFirst)
    }

    @Test fun nothingLearnedAndNothingInDriveUploadsNothing() {
        val plan = SyncPlanner.plan(LearnedData(0, emptyMap()), null)
        assertFalse(plan.upload)
    }

    @Test fun sameResetTimeMergesBothWays() {
        val plan = SyncPlanner.plan(vi(old), vi(recent))
        assertEquals(setOf("cũ", "mới"), plan.target.dictionaries.getValue("vi").words.keys)
        assertTrue(plan.upload)
        assertFalse(plan.wipeLocalFirst)
    }

    @Test fun nothingNewOnEitherSideUploadsNothing() {
        val plan = SyncPlanner.plan(vi(old), vi(old))
        assertEquals(vi(old), plan.target)
        assertFalse(plan.upload)
    }

    @Test fun thisPhoneHasNothingNewButDriveHasMoreSoNothingIsUploaded() {
        val plan = SyncPlanner.plan(vi(old), vi(LearnedWordsMerge.merge(old, recent)))
        assertFalse(plan.upload)
        assertEquals(setOf("cũ", "mới"), plan.target.dictionaries.getValue("vi").words.keys)
    }

    @Test fun deleteOnAnotherPhoneIsNotUndone() {
        // the other phone deleted at 5000; this phone's word "cũ" was used at 1000, before that
        val plan = SyncPlanner.plan(vi(old, epoch = 0), vi(recent, epoch = 5_000))
        assertTrue(plan.wipeLocalFirst)
        assertEquals(5_000, plan.target.resetEpochMillis)
        assertEquals(setOf("mới"), plan.target.dictionaries.getValue("vi").words.keys)
        assertFalse(plan.upload)
    }

    @Test fun wordsTypedHereAfterTheOtherPhonesDeleteSurvive() {
        val local = vi(dict(words = mapOf("cũ" to word(3, 1_000), "sau" to word(1, 6_000))), epoch = 0)
        val plan = SyncPlanner.plan(local, vi(recent, epoch = 5_000))
        assertEquals(setOf("sau", "mới"), plan.target.dictionaries.getValue("vi").words.keys)
        assertTrue(plan.wipeLocalFirst)
        assertTrue(plan.upload)
    }

    @Test fun deleteOnThisPhoneReplacesWhatIsInDrive() {
        // this phone deleted at 5000 and learned "mới" afterwards; Drive still has the old "cũ" from before
        val plan = SyncPlanner.plan(vi(recent, epoch = 5_000), vi(old, epoch = 0))
        assertFalse(plan.wipeLocalFirst)
        assertEquals(5_000, plan.target.resetEpochMillis)
        assertEquals(setOf("mới"), plan.target.dictionaries.getValue("vi").words.keys)
        assertTrue(plan.upload)
    }

    @Test fun deleteOnThisPhoneKeepsRemoteWordsTypedAfterIt() {
        val remote = vi(dict(words = mapOf("cũ" to word(3, 1_000), "khác" to word(1, 7_000))), epoch = 0)
        val plan = SyncPlanner.plan(vi(LearnedDictionary(), epoch = 5_000), remote)
        assertEquals(setOf("khác"), plan.target.dictionaries.getValue("vi").words.keys)
        assertTrue(plan.upload)
    }

    @Test fun deleteWithNothingLearnedAfterwardsStillWritesTheNewResetTime() {
        val plan = SyncPlanner.plan(LearnedData(5_000, emptyMap()), vi(old))
        assertEquals(LearnedData(5_000, emptyMap()), plan.target)
        assertTrue(plan.upload)
    }

    @Test fun resetTimesThatAreEqualAreNotAReset() {
        val plan = SyncPlanner.plan(vi(old, epoch = 5_000), vi(recent, epoch = 5_000))
        assertFalse(plan.wipeLocalFirst)
        assertEquals(setOf("cũ", "mới"), plan.target.dictionaries.getValue("vi").words.keys)
    }

    @Test fun targetIsAlreadyInTheFormTheNativeDictionaryReaches() {
        val local = vi(dict(words = mapOf("w" to word(5, 100), "p" to word(1, 1))))
        val remote = vi(dict(
            words = mapOf("w" to word(5, 100), "p" to word(1, 1)),
            ngrams = mapOf(ngram("w", "p") to word(5, 100)),
        ))
        val plan = SyncPlanner.plan(local, remote)
        val vi = plan.target.dictionaries.getValue("vi")
        assertEquals(LearnedWordsWritePlan.normalize(vi), vi)
    }
}
