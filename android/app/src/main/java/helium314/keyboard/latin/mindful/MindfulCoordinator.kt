// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

/** Runs an action later on the main thread; at most one pending action per key. Replaces the Android Handler in tests. */
interface MindfulTimer {
    /** Runs [action] after [delayMillis] unless [cancel] is called for [key] first. Replaces an action still waiting under the same key. */
    fun postDelayed(key: Int, delayMillis: Long, action: Runnable)

    fun cancel(key: Int)
}

/** What the coordinator shows. Every method is called on the main thread, and every callback is called on it too. */
interface MindfulUi {
    /** True if the suggestion strip exists and is on screen, so a one-line message would be seen. */
    fun canShow(): Boolean

    /** The nudge for [mood] in the strip: [onTap] when the sentence is tapped, [onClose] for the "×". */
    fun showNudge(mood: Mood, onTap: () -> Unit, onClose: () -> Unit)

    /** "Tin này đang nóng. Bấm gửi lần nữa nếu vẫn muốn gửi." in the strip. */
    fun showSendWarning()

    /** The question with the 5 answers and "×". */
    fun showCheckIn(onAnswer: (CheckInAnswer) -> Unit, onClose: () -> Unit)

    /** "Cảm ơn bạn 🌿". */
    fun showThanks()

    /** Back to the normal suggestions. */
    fun hideStripMessage()

    /** Opens the breathing panel over the keys; false if it cannot be shown now. */
    fun showBreathing(): Boolean

    fun hideBreathing()
}

/**
 * Connects the pure mindfulness parts (scorer, policy, journal) to the live keyboard. One instance per keyboard service.
 *
 * Thread rules: every public method is called on the main thread. The text is read on the main thread (from the keyboard's text cache,
 * no IPC) and scored on [background]; only the verdict comes back through [mainThread]. The text is never stored or logged: only the last
 * scored text is kept (in memory) to skip scoring the same words twice.
 *
 * Never blocks typing: the timers only schedule a read; the only synchronous work is the Send check (scoring ~500 characters, well under 1 ms).
 */
class MindfulCoordinator(
    private val clock: () -> Long,
    private val settings: () -> MindfulSettings,
    private val lastCheckIn: () -> Long,
    private val markCheckIn: (Long) -> Unit,
    /** The text before the cursor (at most [MAX_TEXT_CHARS] characters) from the keyboard's cache; main thread only. */
    private val readText: () -> String?,
    private val timer: MindfulTimer,
    private val background: Executor,
    private val mainThread: Executor,
    private val ui: MindfulUi,
    private val journal: (MoodEvent) -> Unit,
    /** Loads the scorer; called once on [background]. */
    private val loadScorer: () -> EmotionScorer,
    private val policy: MindfulPolicy,
) {
    private enum class Shown { NONE, NUDGE, WARNING, CHECK_IN, THANKS }

    private val session = AtomicLong(0)

    @Volatile private var scorer: EmotionScorer? = null
    private var fieldActive = false
    private var shown = Shown.NONE
    private var shownId = 0 // changes with every message shown or cleared: a late tap on an old one does nothing
    private var readPending = false
    private var lastReadText: String? = null
    private var checkInShownThisOpening = false

    init {
        background.execute {
            try {
                scorer = loadScorer()
            } catch (_: Exception) {
                // no word list: the layer stays silent
            }
        }
    }

    /** A new text field session (onStartInput, also when the app restarts input in the same field). */
    fun onStartInput() {
        session.incrementAndGet()
        fieldActive = false
        lastReadText = null
        readPending = false
        timer.cancel(KEY_READ)
        timer.cancel(KEY_CHECK_IN)
        clearMessage()
        ui.hideBreathing()
    }

    /** The keyboard view is up in this field. [incognito] is the keyboard's own incognito mode (or the app's no-learning request). */
    fun onStartInputView(inputType: Int, imeOptions: Int, incognito: Boolean) {
        val s = settings()
        fieldActive = !MindfulFieldFilter.isLayerOff(inputType, imeOptions, incognito, s.enabled)
        // the keyboard window is not on screen yet at this point (so the strip would not count as visible): ask a moment later
        if (fieldActive) timer.postDelayed(KEY_CHECK_IN, CHECK_IN_DELAY_MILLIS) { maybeShowCheckIn(settings()) }
    }

    /** The text of the field changed through a key of ours; [codePoint] is the character typed or a negative value. */
    fun onTextChanged(codePoint: Int) {
        if (!fieldActive) return
        if (shown == Shown.CHECK_IN) skipCheckIn() // typing instead of answering
        readPending = true
        timer.postDelayed(KEY_READ, if (isReadTrigger(codePoint)) 0L else DEBOUNCE_MILLIS, readRunnable)
    }

    /** The cursor or the text changed in a way we did not see (paste, the app, dictation). Never pushes a waiting read later. */
    fun onSelectionChanged() {
        if (!fieldActive || readPending) return
        readPending = true
        timer.postDelayed(KEY_READ, DEBOUNCE_MILLIS, readRunnable)
    }

    /**
     * Enter that is a Send action was pressed. Returns false when the keyboard must NOT send now (the warning is shown instead).
     * Always true when the layer is off, nothing can be shown, or the word list is not loaded yet.
     */
    fun allowSend(): Boolean {
        if (!fieldActive) return true
        val s = settings()
        if (!s.enabled || !s.sendPause) return true
        val activeScorer = scorer ?: return true
        if (!ui.canShow()) return true // never swallow a Send when we cannot say why
        val text = readText() ?: return true
        val reading = activeScorer.score(text)
        return when (policy.onSendPressed(s, session.get(), reading, true)) {
            SendDecision.WARN -> {
                show(Shown.WARNING, SEND_WARNING_MILLIS)
                ui.showSendWarning()
                false
            }
            SendDecision.SEND -> {
                if (shown == Shown.WARNING) clearMessage()
                true
            }
        }
    }

    /** The keyboard window went away: the next opening may ask the check-in question again. */
    fun onWindowHidden() {
        checkInShownThisOpening = false
        ui.hideBreathing()
    }

    /** The text field session ended: write what the session read to the journal. */
    fun onFinishInput() {
        fieldActive = false
        readPending = false
        timer.cancel(KEY_READ)
        timer.cancel(KEY_CHECK_IN)
        clearMessage()
        ui.hideBreathing()
        val s = settings()
        background.execute { policy.onSessionEnd(s).forEach(journal) }
    }

    // ---- reading ----

    private val readRunnable = Runnable { readNow() }

    private fun readNow() {
        readPending = false
        if (!fieldActive) return
        val s = settings()
        if (!s.enabled) return
        val text = readText() ?: return
        if (text == lastReadText) return
        lastReadText = text
        if (text.isBlank()) {
            if (shown == Shown.NUDGE) clearMessage() // the message was sent or wiped
            return
        }
        val sessionId = session.get()
        background.execute { scoreAndReport(sessionId, s, text) }
    }

    /** Runs on [background]. */
    private fun scoreAndReport(sessionId: Long, s: MindfulSettings, text: String) {
        val activeScorer = scorer ?: return
        val reading = activeScorer.score(text)
        if (session.get() != sessionId) return // a reading of an old field must not touch the new session
        policy.onTypingReading(s, sessionId, reading).forEach(journal)
        mainThread.execute { onReading(sessionId, s, reading) }
    }

    private fun onReading(sessionId: Long, s: MindfulSettings, reading: MoodReading) {
        if (sessionId != session.get() || !fieldActive) return
        if (!reading.mood.isNegative) return
        if (shown != Shown.NONE && shown != Shown.NUDGE) return
        if (!ui.canShow()) return // shouldNudge counts a nudge as shown, so ask only when it will be seen
        if (!policy.shouldNudge(s, sessionId, reading)) return
        val id = show(Shown.NUDGE, NUDGE_MILLIS)
        ui.showNudge(
            reading.mood,
            onTap = {
                if (id == shownId) {
                    clearMessage()
                    ui.showBreathing()
                }
            },
            onClose = {
                if (id == shownId) {
                    policy.onNudgeDismissed(sessionId)
                    clearMessage()
                }
            },
        )
    }

    // ---- check-in ----

    private fun maybeShowCheckIn(s: MindfulSettings) {
        if (!fieldActive || !s.enabled || checkInShownThisOpening || shown != Shown.NONE || !ui.canShow()) return
        if (!policy.shouldCheckIn(s, lastCheckIn(), sensitiveField = false)) return
        checkInShownThisOpening = true
        val id = show(Shown.CHECK_IN, null)
        ui.showCheckIn(
            onAnswer = { answer -> if (id == shownId) answerCheckIn(answer) },
            onClose = { if (id == shownId) skipCheckIn() },
        )
    }

    private fun answerCheckIn(answer: CheckInAnswer) {
        val s = settings()
        background.execute { policy.checkInEvent(s, answer)?.let(journal) }
        markCheckIn(clock())
        show(Shown.THANKS, THANKS_MILLIS)
        ui.showThanks()
    }

    private fun skipCheckIn() {
        markCheckIn(clock())
        clearMessage()
    }

    // ---- the message in the strip ----

    /** Records what is shown and replaces the timeout ([millis] null = none). Returns the id of this message. */
    private fun show(what: Shown, millis: Long?): Int {
        timer.cancel(KEY_MESSAGE)
        shown = what
        shownId++
        val id = shownId
        if (millis != null) {
            timer.postDelayed(KEY_MESSAGE, millis) { if (id == shownId) clearMessage() }
        }
        return id
    }

    private fun clearMessage() {
        timer.cancel(KEY_MESSAGE)
        if (shown == Shown.NONE) return
        shown = Shown.NONE
        shownId++
        ui.hideStripMessage()
    }

    companion object {
        const val MAX_TEXT_CHARS = 500
        const val DEBOUNCE_MILLIS = 700L
        const val NUDGE_MILLIS = 8_000L
        const val SEND_WARNING_MILLIS = 10_000L
        const val THANKS_MILLIS = 1_500L
        const val CHECK_IN_DELAY_MILLIS = 400L

        private const val KEY_READ = 1
        private const val KEY_MESSAGE = 2
        private const val KEY_CHECK_IN = 3

        private const val READ_NOW_CHARS = ".,;:!?…"

        /** True for a code point that ends a word or a sentence (space, new line, punctuation): the text is read at once, not after a pause. */
        @JvmStatic
        fun isReadTrigger(codePoint: Int): Boolean =
            codePoint >= 0 && (Character.isWhitespace(codePoint) || (codePoint <= Char.MAX_VALUE.code && codePoint.toChar() in READ_NOW_CHARS))
    }
}
