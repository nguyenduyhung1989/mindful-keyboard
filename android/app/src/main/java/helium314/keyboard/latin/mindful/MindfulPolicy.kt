// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * The 5 buttons of the check-in question ("Bạn đang thấy thế nào?"), in the order the strip shows them.
 * [reading] is what the answer is written to the journal as. Labels: [labelRes] in MindfulLabels.kt.
 */
enum class CheckInAnswer(val emoji: String, val reading: MoodReading) {
    GREAT("😄", MoodReading(Mood.POSITIVE, 2)), // Vui
    OK("🙂", MoodReading(Mood.POSITIVE, 1)), // Ổn
    TIRED("😩", MoodReading(Mood.STRESSED, 2)), // Mệt
    SAD("😔", MoodReading(Mood.SAD, 2)), // Buồn
    ANGRY("😠", MoodReading(Mood.ANGRY, 2)); // Bực

    fun toEvent(timeMillis: Long) = MoodEvent(timeMillis, reading.mood, reading.intensity, MoodSource.CHECK_IN)
}

/** What the keyboard does with an Enter press that is a Send action. */
enum class SendDecision {
    /** Do not send: show the "are you sure" line instead. */
    WARN,

    /** Send as usual. */
    SEND,
}

/**
 * Decides when the mindfulness layer speaks up. Pure logic, no Android UI: the clock is injected and nothing is stored on disk.
 * One instance per process; every method is thread-safe. The keyboard passes in [MindfulSettings] read at that moment, so a
 * change in the settings applies at once.
 *
 * A "session" is one text field session: the caller passes an id that changes on every onStartInput (a counter is fine).
 *
 * Typical flow in the keyboard:
 *  - after the typed text is read: `if (policy.shouldNudge(s, session, reading)) showNudge()`; when the user taps the nudge's "×":
 *    `policy.onNudgeDismissed(session)`. Also `policy.onTypingReading(s, session, reading)` and write the returned events to the journal.
 *  - on onFinishInput (or when closing the keyboard): write `policy.onSessionEnd(s)` to the journal.
 *  - Enter that is a Send action: `policy.onSendPressed(s, session, reading)`; WARN means show the line and swallow the press.
 *  - keyboard opens: `policy.shouldCheckIn(s, MindfulSettings.lastCheckInMillis(prefs), isPasswordOrNumberField)`. On an answer or a
 *    skip call `MindfulSettings.markCheckIn(prefs, now)`; on an answer also write `policy.checkInEvent(s, answer)` to the journal.
 */
class MindfulPolicy(
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = { TimeZone.getDefault() },
) {
    // nudge state
    private var nudgeSession: Long? = null
    private val nudgedMoods = HashSet<Mood>()
    private var nudgeDismissed = false
    private val nudgeTimes = ArrayDeque<Long>()

    // send pause state
    private var pending: PendingSend? = null

    // journal state: the strongest reading per mood of the running session
    private var typingSession: Long? = null
    private val strongest = HashMap<Mood, MoodEvent>()

    private class PendingSend(val sessionId: Long, val reading: MoodReading, val timeMillis: Long)

    /**
     * True if the nudge should be shown now. Saying true counts the nudge as shown (once per mood per session, at most 4 per
     * rolling hour), so call it only when the nudge will really appear.
     */
    @Synchronized
    fun shouldNudge(settings: MindfulSettings, sessionId: Long, reading: MoodReading): Boolean {
        if (!settings.enabled || !settings.nudges) return false
        if (!reading.mood.isNegative || reading.intensity < NUDGE_MIN_INTENSITY) return false
        if (sessionId != nudgeSession) {
            nudgeSession = sessionId
            nudgedMoods.clear()
            nudgeDismissed = false
        }
        if (nudgeDismissed || reading.mood in nudgedMoods) return false
        val now = clock()
        while (nudgeTimes.isNotEmpty() && now - nudgeTimes.first() >= NUDGE_WINDOW_MILLIS) nudgeTimes.removeFirst()
        if (nudgeTimes.size >= NUDGE_MAX_PER_WINDOW) return false
        nudgeTimes.addLast(now)
        nudgedMoods.add(reading.mood)
        return true
    }

    /** The user closed a nudge with "×": no more nudges in this text field session. Ignored for any other session id. */
    @Synchronized
    fun onNudgeDismissed(sessionId: Long) {
        if (sessionId == nudgeSession) nudgeDismissed = true
    }

    /**
     * Call on every Send press. Only a strongest-level (3) negative message is held back: the first press returns [SendDecision.WARN],
     * a second press within 10 s with the same reading in the same session returns [SendDecision.SEND]. [enterIsSend] is false when
     * the Enter key is not a Send action (a new line, search, ...): then it is always SEND.
     */
    @Synchronized
    fun onSendPressed(settings: MindfulSettings, sessionId: Long, reading: MoodReading, enterIsSend: Boolean = true): SendDecision {
        if (!settings.enabled || !settings.sendPause || !enterIsSend || !reading.mood.isNegative || reading.intensity != 3) {
            pending = null
            return SendDecision.SEND
        }
        val now = clock()
        val p = pending
        if (p != null && p.sessionId == sessionId && p.reading == reading && now - p.timeMillis in 0..SEND_CONFIRM_MILLIS) {
            pending = null
            return SendDecision.SEND
        }
        pending = PendingSend(sessionId, reading, now)
        return SendDecision.WARN
    }

    /**
     * True if the check-in question should be shown now. [lastCheckInMillis] is when the user last answered or skipped it (0 = never),
     * [sensitiveField] is true for a password or number field. Only between 07:00 and 22:00 local time.
     * Not asking again until the user answers or skips is the caller's job: this only looks at the last answer or skip.
     */
    @Synchronized
    fun shouldCheckIn(settings: MindfulSettings, lastCheckInMillis: Long, sensitiveField: Boolean): Boolean {
        if (!settings.enabled || settings.checkInHours <= 0 || sensitiveField) return false
        val now = clock()
        val hourOfDay = Calendar.getInstance(timeZone()).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        if (hourOfDay < CHECK_IN_FIRST_HOUR || hourOfDay >= CHECK_IN_LAST_HOUR) return false
        if (lastCheckInMillis <= 0 || lastCheckInMillis > now) return true // never asked, or the phone clock went back
        return now - lastCheckInMillis >= TimeUnit.HOURS.toMillis(settings.checkInHours.toLong())
    }

    /**
     * Feed every reading of the typed text. Keeps, per session and mood, only the strongest reading of at least level 2 (positive
     * included); nothing is written until the session ends. Returns the events of the session before this one (to write to the
     * journal) when [sessionId] is new, else an empty list. Nothing is kept when the journal or the layer is off.
     */
    @Synchronized
    fun onTypingReading(settings: MindfulSettings, sessionId: Long, reading: MoodReading): List<MoodEvent> {
        val journalOn = settings.enabled && settings.journal
        var finished = emptyList<MoodEvent>()
        if (sessionId != typingSession) {
            finished = drain(journalOn)
            typingSession = sessionId
        }
        if (!journalOn || reading.mood == Mood.NEUTRAL || reading.intensity < JOURNAL_MIN_INTENSITY) return finished
        val known = strongest[reading.mood]
        if (known == null || reading.intensity > known.intensity) {
            strongest[reading.mood] = MoodEvent(clock(), reading.mood, reading.intensity, MoodSource.TYPING)
        }
        return finished
    }

    /** The text field session ended: the events to write to the journal (at most one per mood), empty when the journal is off. */
    @Synchronized
    fun onSessionEnd(settings: MindfulSettings): List<MoodEvent> = drain(settings.enabled && settings.journal)

    /** The event to write to the journal for a check-in answer, or null when the journal (or the layer) is off. Always recorded. */
    @Synchronized
    fun checkInEvent(settings: MindfulSettings, answer: CheckInAnswer): MoodEvent? =
        if (settings.enabled && settings.journal) answer.toEvent(clock()) else null

    private fun drain(keep: Boolean): List<MoodEvent> {
        val events = if (keep) strongest.values.sortedBy { it.timeMillis } else emptyList()
        strongest.clear()
        return events
    }

    companion object {
        const val NUDGE_MIN_INTENSITY = 2
        const val NUDGE_MAX_PER_WINDOW = 4
        val NUDGE_WINDOW_MILLIS = TimeUnit.HOURS.toMillis(1)
        val SEND_CONFIRM_MILLIS = TimeUnit.SECONDS.toMillis(10)
        const val JOURNAL_MIN_INTENSITY = 2
        const val CHECK_IN_FIRST_HOUR = 7 // from 07:00
        const val CHECK_IN_LAST_HOUR = 22 // until 22:00
    }
}
