// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.io.File
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoodJournalTest {
    private val vietnam = TimeZone.getTimeZone("GMT+7")
    private val dir: File = Files.createTempDirectory("mood-journal-test").toFile()
    private val day = TimeUnit.DAYS.toMillis(1)
    private val hour = TimeUnit.HOURS.toMillis(1)

    private fun at(dayOfMonth: Int, hourOfDay: Int, minute: Int = 0): Long =
        Calendar.getInstance(vietnam).apply { clear(); set(2026, Calendar.MARCH, dayOfMonth, hourOfDay, minute, 0) }.timeInMillis

    private var now = at(10, 15)
    private val journal = MoodJournal(dir, { now }, { vietnam })

    private fun event(time: Long, mood: Mood = Mood.SAD, intensity: Int = 2, source: MoodSource = MoodSource.CHECK_IN) =
        MoodEvent(time, mood, intensity, source)

    @AfterTest fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test fun recordedEventsComeBackInTimeOrder() {
        val a = event(now - 3 * hour, Mood.ANGRY, 3, MoodSource.TYPING)
        val b = event(now - 2 * hour, Mood.POSITIVE, 1)
        val c = event(now - hour, Mood.STRESSED, 2)
        journal.record(b)
        journal.record(a)
        journal.record(c)
        assertEquals(listOf(a, b, c), journal.events())
    }

    @Test fun eventsSinceFiltersByTime() {
        journal.record(event(now - 5 * hour))
        val keep = event(now - hour)
        journal.record(keep)
        assertEquals(listOf(keep), journal.events(now - 2 * hour))
    }

    @Test fun aNewJournalObjectOnTheSameFolderSeesTheOldEvents() {
        val e = event(now - hour)
        journal.record(e)
        assertEquals(listOf(e), MoodJournal(dir, { now }, { vietnam }).events())
    }

    @Test fun theFileHoldsNoTextOnlyTimeMoodStrengthAndSource() {
        journal.record(event(now - hour, Mood.ANGRY, 3, MoodSource.TYPING))
        val lines = journal.file.readLines()
        assertEquals(1, lines.size)
        assertEquals(listOf((now - hour).toString(), "ANGRY", "3", "TYPING"), lines[0].split("\t"))
    }

    @Test fun corruptAndPartialLinesAreSkipped() {
        val good1 = event(now - 2 * hour)
        val good2 = event(now - hour, Mood.ANGRY, 3, MoodSource.TYPING)
        journal.record(good1)
        journal.file.appendText("garbage\n\n12\tSAD\n${now}\tHAPPY\t2\tTYPING\n${now}\tSAD\t9\tTYPING\n${now}\tSAD\t2\tELSEWHERE\nabc\tSAD\t2\tTYPING\n")
        journal.file.appendText("${now - 30 * 60_000}\tSAD\t2\tCHECK") // cut off in the middle, no newline
        assertEquals(listOf(good1), journal.events()) // reading never crashes
        journal.file.appendText("\n")
        journal.record(good2)
        assertEquals(listOf(good1, good2), journal.events())
    }

    @Test fun aWriteThatWasCutOffDoesNotSpoilTheNextEvent() {
        journal.file.parentFile.mkdirs()
        journal.file.writeText("${now}\tSAD\t2\tCHECK") // a write that was cut off, no newline
        val e = event(now - hour)
        journal.record(e)
        assertEquals(listOf(e), journal.events())
    }

    @Test fun clearRemovesEverything() {
        journal.record(event(now - hour))
        journal.clear()
        assertTrue(journal.events().isEmpty())
        assertFalse(journal.file.exists())
        journal.clear() // nothing there: still fine
        journal.record(event(now))
        assertEquals(1, journal.events().size)
    }

    @Test fun anEmptyFolderGivesNoEvents() {
        assertTrue(MoodJournal(File(dir, "not-there-yet"), { now }, { vietnam }).events().isEmpty())
    }

    @Test fun eventsOlderThan90DaysAreDroppedOnTheNextPrune() {
        val old = event(now - 91 * day)
        val edge = event(now - 89 * day)
        journal.file.parentFile.mkdirs()
        journal.file.writeText("${old.timeMillis}\tSAD\t2\tCHECK_IN\n${edge.timeMillis}\tSAD\t2\tCHECK_IN\nbroken line\n")
        val fresh = event(now - hour)
        journal.record(fresh) // the first write of a new object prunes
        assertEquals(listOf(edge, fresh), journal.events())
        assertEquals(2, journal.file.readLines().size) // the file itself is cleaned, broken line included
    }

    @Test fun pruningIsNotDoneOnEveryWrite() {
        journal.record(event(now - hour)) // first write: prunes
        journal.file.appendText("${now - 100 * day}\tSAD\t2\tCHECK_IN\n")
        journal.record(event(now - 2 * hour)) // a few hours later: no prune, the old line is still in the file
        assertEquals(3, journal.file.readLines().size)
        now += 25 * hour
        journal.record(event(now)) // a day later: prune again
        assertEquals(3, journal.file.readLines().size)
        assertEquals(3, journal.events().size)
    }

    @Test fun readingDoesNotShowEventsOlderThan90DaysEvenBeforeAPrune() {
        journal.record(event(now - hour))
        journal.file.appendText("${now - 100 * day}\tSAD\t2\tCHECK_IN\n")
        assertEquals(1, journal.events().size)
    }

    @Test fun dailySummaryHasOneEntryPerDayOldestFirstWithEmptyDays() {
        journal.record(event(at(10, 8), Mood.ANGRY, 3, MoodSource.TYPING))
        journal.record(event(at(10, 9), Mood.ANGRY, 2, MoodSource.TYPING))
        journal.record(event(at(10, 10), Mood.POSITIVE, 1))
        journal.record(event(at(8, 23, 59), Mood.SAD))
        journal.record(event(at(9, 0, 0), Mood.STRESSED))
        val summary = journal.dailySummary(7)
        assertEquals(7, summary.size)
        assertEquals((4..10).map { at(it, 0) }, summary.map { it.dayStartMillis })
        assertEquals(0, summary[0].total)
        assertEquals(Mood.entries.filter { it != Mood.NEUTRAL }.toSet(), summary[0].counts.keys)
        assertTrue(summary[0].counts.values.all { it == 0 })
        assertEquals(1, summary[4].counts[Mood.SAD]) // March 8, 23:59 local
        assertEquals(1, summary[5].counts[Mood.STRESSED]) // March 9, 00:00 local
        assertEquals(2, summary[6].counts[Mood.ANGRY])
        assertEquals(1, summary[6].counts[Mood.POSITIVE])
        assertEquals(3, summary[6].total)
        assertEquals(2, summary[6].negative)
        assertEquals(1, summary[6].positive)
    }

    @Test fun dailySummaryUsesTheLocalDayNotUtc() {
        // 00:30 local on March 10 is 17:30 UTC on March 9
        journal.record(event(at(10, 0, 30), Mood.SAD))
        val last = journal.dailySummary(3).last()
        assertEquals(at(10, 0), last.dayStartMillis)
        assertEquals(1, last.counts[Mood.SAD])
    }

    @Test fun dailySummaryIgnoresEventsOutsideTheWindowAndInTheFuture() {
        journal.record(event(at(2, 12), Mood.SAD))
        journal.record(event(at(11, 0, 1), Mood.SAD)) // tomorrow
        assertEquals(listOf(0, 0, 0), journal.dailySummary(3).map { it.total })
    }

    @Test fun neutralEventsAreNotCounted() {
        journal.record(MoodEvent(at(10, 8), Mood.NEUTRAL, 0, MoodSource.TYPING))
        assertEquals(0, journal.dailySummary(1).single().total)
    }

    @Test fun gentleTipsNeedThreeOfTheLastSevenDaysMoreNegativeThanPositive() {
        fun day(neg: Int, pos: Int) = DaySummary(0, mapOf(Mood.SAD to neg, Mood.POSITIVE to pos, Mood.ANGRY to 0, Mood.STRESSED to 0))
        val bad = day(2, 1)
        val fine = day(1, 1) // equal: not "more negative"
        val empty = day(0, 0)
        assertTrue(MoodJournal.needsGentleTips(listOf(bad, empty, bad, fine, empty, bad, empty)))
        assertFalse(MoodJournal.needsGentleTips(listOf(bad, empty, bad, fine, empty, day(0, 5), empty)))
        assertFalse(MoodJournal.needsGentleTips(emptyList()))
    }

    @Test fun manyThreadsWritingAtOnceLoseNothingAndKeepLinesWhole() {
        val pool = Executors.newFixedThreadPool(8)
        val done = CountDownLatch(8)
        repeat(8) { t ->
            pool.execute {
                repeat(50) { i -> journal.record(event(now - (t * 50L + i + 1) * 1000)) }
                done.countDown()
            }
        }
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(400, journal.events().size)
        assertEquals(400, journal.file.readLines().size)
    }
}
