// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * One local day of the journal. [counts] has an entry for every mood except [Mood.NEUTRAL] (0 when there was none).
 * [dayStartMillis] is local midnight.
 */
data class DaySummary(val dayStartMillis: Long, val counts: Map<Mood, Int>) {
    val total: Int get() = counts.values.sum()
    val negative: Int get() = counts.filterKeys { it.isNegative }.values.sum()
    val positive: Int get() = counts[Mood.POSITIVE] ?: 0
}

/**
 * The mood journal: an append-only file on the phone, kept out of backups. Each line is `time<TAB>mood<TAB>intensity<TAB>source`;
 * no text, no app name, nothing else. 90 days are kept.
 *
 * Thread-safe. [record] is a small append, but it is disk work: call it off the main thread. Nothing else in the app reads or
 * deletes this file: not the learned-words sync, not "Xoá từ đã học", not the settings reset. Only [clear] (the "Xoá nhật ký cảm xúc"
 * button) wipes it. Corrupt or cut-off lines are skipped, never an error.
 *
 * Use [getInstance] in the app; the constructor with a folder and a clock is for tests.
 */
class MoodJournal(
    private val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = { TimeZone.getDefault() },
) {
    private val lock = Any()
    private var lastPruneMillis: Long? = null

    /** The journal file (may not exist yet). */
    val file: File get() = File(dir, FILE_NAME)

    private val tempFile: File get() = File(dir, "$FILE_NAME.tmp")

    /**
     * Adds one event. The first write of a process, and then at most once a day, also drops lines older than 90 days and any
     * line that cannot be read. Neutral events are not written. Never throws: a disk problem loses that one event.
     */
    fun record(event: MoodEvent) {
        if (event.mood == Mood.NEUTRAL) return
        synchronized(lock) {
            try {
                dir.mkdirs()
                val now = clock()
                val last = lastPruneMillis
                if (last == null || now - last >= PRUNE_EVERY_MILLIS || now < last) prune(now)
                FileOutputStream(file, true).use { it.write(encode(event).toByteArray(Charsets.UTF_8)) }
            } catch (_: IOException) {
                // the event is lost, the app goes on
            }
        }
    }

    /** The events at or after [sinceMillis] (and not older than 90 days), oldest first. */
    fun events(sinceMillis: Long = 0L): List<MoodEvent> = synchronized(lock) {
        val from = maxOf(sinceMillis, clock() - RETENTION_MILLIS)
        readAll().filter { it.timeMillis >= from }.sortedBy { it.timeMillis }
    }

    /**
     * One [DaySummary] for each of the last [days] local days, oldest first, today last. Days without events are included, empty.
     * Events in the future are ignored.
     */
    fun dailySummary(days: Int = 7): List<DaySummary> {
        require(days > 0) { "days must be positive" }
        val cal = Calendar.getInstance(timeZone()).apply {
            timeInMillis = clock()
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        val starts = ArrayList<Long>(days + 1)
        repeat(days + 1) {
            starts.add(cal.timeInMillis)
            cal.add(Calendar.DAY_OF_YEAR, 1) // calendar days, so a daylight-saving day of 23 or 25 hours is still one day
        }
        val counts = List(days) { counts() }
        for (e in events(starts.first())) {
            if (e.timeMillis >= starts.last()) continue
            val i = starts.indexOfLast { it <= e.timeMillis }
            val map = counts[i]
            if (e.mood in map) map[e.mood] = map.getValue(e.mood) + 1
        }
        return List(days) { DaySummary(starts[it], counts[it]) }
    }

    /** Deletes the whole journal. */
    fun clear() {
        synchronized(lock) {
            file.delete()
            tempFile.delete()
        }
    }

    private fun counts(): MutableMap<Mood, Int> = LinkedHashMap<Mood, Int>().also { map ->
        Mood.entries.filter { it != Mood.NEUTRAL }.forEach { map[it] = 0 }
    }

    private fun readAll(): List<MoodEvent> {
        if (!file.exists()) return emptyList()
        return try {
            file.useLines(Charsets.UTF_8) { lines -> lines.mapNotNull { decode(it) }.toList() }
        } catch (_: IOException) {
            emptyList()
        }
    }

    /** Rewrites the file without old and unreadable lines. Called with the lock held. */
    private fun prune(now: Long) {
        lastPruneMillis = now
        if (!file.exists()) return
        val keep = readAll().filter { it.timeMillis >= now - RETENTION_MILLIS }
        val text = keep.joinToString("") { encode(it) }
        tempFile.writeText(text, Charsets.UTF_8)
        file.delete()
        if (!tempFile.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tempFile.delete()
        }
    }

    companion object {
        private const val FILE_NAME = "mood_journal.log"
        const val RETENTION_DAYS = 90
        private val RETENTION_MILLIS = TimeUnit.DAYS.toMillis(RETENTION_DAYS.toLong())
        private val PRUNE_EVERY_MILLIS = TimeUnit.DAYS.toMillis(1)

        @Volatile private var instance: MoodJournal? = null

        /** The journal of the app: `noBackupFilesDir/mindful/`. */
        @JvmStatic
        fun getInstance(context: Context): MoodJournal = instance ?: synchronized(this) {
            instance ?: MoodJournal(File(context.noBackupFilesDir, "mindful")).also { instance = it }
        }

        /**
         * True when at least 3 of the last 7 days of [days] (oldest first) had more heavy moments (angry, sad, stressed) than
         * light ones: then the journal screen shows its gentle card.
         */
        fun needsGentleTips(days: List<DaySummary>): Boolean = days.takeLast(7).count { it.negative > it.positive } >= 3

        private fun encode(e: MoodEvent) = "${e.timeMillis}\t${e.mood.name}\t${e.intensity}\t${e.source.name}\n"

        private fun decode(line: String): MoodEvent? {
            val parts = line.split('\t')
            if (parts.size != 4) return null
            val time = parts[0].toLongOrNull()?.takeIf { it >= 0 } ?: return null
            val mood = Mood.entries.firstOrNull { it.name == parts[1] }?.takeIf { it != Mood.NEUTRAL } ?: return null
            val intensity = parts[2].toIntOrNull()?.takeIf { it in 1..3 } ?: return null
            val source = MoodSource.entries.firstOrNull { it.name == parts[3] } ?: return null
            return MoodEvent(time, mood, intensity, source)
        }
    }
}
