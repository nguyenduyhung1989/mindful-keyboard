// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.text.InputType
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The coordinator with a fake clock, a fake timer and a fake strip: the read triggers, the nudge, the send pause and the check-in. */
class MindfulCoordinatorTest {
    private val vietnam = TimeZone.getTimeZone("GMT+7")
    private val chat = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE
    private val password = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

    private var now = Calendar.getInstance(vietnam).apply { clear(); set(2026, Calendar.MARCH, 10, 12, 0, 0) }.timeInMillis

    // ---- fakes ----

    private inner class FakeTimer : MindfulTimer {
        private val waiting = HashMap<Int, Pair<Long, Runnable>>()

        override fun postDelayed(key: Int, delayMillis: Long, action: Runnable) {
            waiting[key] = Pair(now + delayMillis, action)
        }

        override fun cancel(key: Int) {
            waiting.remove(key)
        }

        fun advance(millis: Long) {
            val target = now + millis
            while (true) {
                val next = waiting.entries.filter { it.value.first <= target }.minByOrNull { it.value.first } ?: break
                waiting.remove(next.key)
                now = maxOf(now, next.value.first)
                next.value.second.run()
            }
            now = target
        }
    }

    private class FakeUi : MindfulUi {
        var canShow = true
        val calls = ArrayList<String>()
        var onNudgeTap: (() -> Unit)? = null
        var onNudgeClose: (() -> Unit)? = null
        var onAnswer: ((CheckInAnswer) -> Unit)? = null
        var onCheckInClose: (() -> Unit)? = null
        var nudgeMood: Mood? = null

        override fun canShow() = canShow
        override fun showNudge(mood: Mood, onTap: () -> Unit, onClose: () -> Unit) {
            calls += "nudge"; nudgeMood = mood; onNudgeTap = onTap; onNudgeClose = onClose
        }
        override fun showSendWarning() { calls += "warning" }
        override fun showCheckIn(onAnswer: (CheckInAnswer) -> Unit, onClose: () -> Unit) {
            calls += "checkin"; this.onAnswer = onAnswer; onCheckInClose = onClose
        }
        override fun showThanks() { calls += "thanks" }
        override fun hideStripMessage() { calls += "hide" }
        override fun showBreathing(): Boolean { calls += "breathing"; return true }
        override fun hideBreathing() { calls += "hideBreathing" }
        fun count(name: String) = calls.count { it == name }
    }

    private val timer = FakeTimer()
    private val ui = FakeUi()
    private var text: String? = ""
    private var textReads = 0
    private val journal = ArrayList<MoodEvent>()
    private var settings = MindfulSettings(enabled = true, nudges = true, sendPause = true, checkInHours = 4, journal = true)
    private var lastCheckIn = now // by default the question is not due
    private val marks = ArrayList<Long>()
    private var scorer: EmotionScorer? = EmotionScorer { t ->
        when {
            "giận" in t -> MoodReading(Mood.ANGRY, if ("!!!" in t) 3 else 2)
            "buồn" in t -> MoodReading(Mood.SAD, 2)
            "mệt" in t -> MoodReading(Mood.STRESSED, 2)
            "vui" in t -> MoodReading(Mood.POSITIVE, 2)
            else -> MoodReading.NONE
        }
    }
    private val direct = Executor { it.run() }
    private var background: Executor = direct
    private val policy = MindfulPolicy({ now }, { vietnam })

    private fun newCoordinator() = MindfulCoordinator(
        clock = { now },
        settings = { settings },
        lastCheckIn = { lastCheckIn },
        markCheckIn = { marks += it; lastCheckIn = it },
        readText = { textReads++; text },
        timer = timer,
        background = background,
        mainThread = direct,
        ui = ui,
        journal = { journal += it },
        loadScorer = { scorer ?: error("no word list") },
        policy = policy,
    )

    private val c = newCoordinator()

    private fun openChat(coordinator: MindfulCoordinator = c) {
        coordinator.onStartInput()
        coordinator.onStartInputView(chat, 0, false)
        timer.advance(MindfulCoordinator.CHECK_IN_DELAY_MILLIS) // the keyboard window comes up
    }

    /** Types [typed] as the user would: the text is the whole message, the last key is [last]. */
    private fun type(message: String, last: Char = 'x') {
        text = message
        c.onTextChanged(last.code)
    }

    // ---- when to read ----

    @Test fun readTriggerCodePoints() {
        for (ch in listOf(' ', '\n', '.', ',', ';', ':', '!', '?', '…', '\t')) assertTrue(MindfulCoordinator.isReadTrigger(ch.code), "'$ch'")
        for (ch in listOf('a', 'Z', 'ế', '5', '-', '\'', '@', '#')) assertFalse(MindfulCoordinator.isReadTrigger(ch.code), "'$ch'")
        assertFalse(MindfulCoordinator.isReadTrigger(-1)) // backspace and other non-characters
    }

    @Test fun readsOncePerPauseOf700Ms() {
        openChat()
        type("tôi giận", 'n')
        timer.advance(699)
        assertEquals(0, textReads)
        timer.advance(1)
        assertEquals(1, textReads)
    }

    @Test fun everyKeyPushesTheReadBack() {
        openChat()
        type("tôi g", 'g')
        timer.advance(500)
        type("tôi gi", 'i')
        timer.advance(500)
        type("tôi giậ", 'ậ')
        timer.advance(699)
        assertEquals(0, textReads)
        timer.advance(1)
        assertEquals(1, textReads)
    }

    @Test fun spaceAndPunctuationReadAtOnce() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        assertEquals(1, textReads)
        type("tôi giận.", '.')
        timer.advance(0)
        assertEquals(2, textReads)
        type("tôi giận\n", '\n')
        timer.advance(0)
        assertEquals(3, textReads)
    }

    @Test fun aSelectionUpdateNeverCancelsAnImmediateRead() {
        openChat()
        type("tôi giận ", ' ')
        c.onSelectionChanged() // the app tells us about the cursor right after our key
        timer.advance(0)
        assertEquals(1, textReads)
        timer.advance(10_000)
        assertEquals(1, textReads)
    }

    @Test fun aSelectionUpdateAloneReadsAfterThePause() {
        openChat()
        text = "tôi giận"
        c.onSelectionChanged()
        timer.advance(699)
        assertEquals(0, textReads)
        timer.advance(1)
        assertEquals(1, textReads)
    }

    @Test fun theSameTextIsNotScoredTwice() {
        var scored = 0
        val counting = EmotionScorer { scored++; MoodReading.NONE }
        scorer = counting
        val coordinator = newCoordinator()
        openChat(coordinator)
        text = "xin chào "
        repeat(3) { coordinator.onTextChanged(' '.code); timer.advance(0) }
        assertEquals(1, scored)
    }

    @Test fun nothingIsReadInFieldsWhereTheLayerIsOff() {
        c.onStartInput()
        c.onStartInputView(password, 0, false)
        type("tôi giận!!! ", ' ')
        timer.advance(5_000)
        assertEquals(0, textReads)
        assertEquals(0, ui.count("nudge"))
        assertTrue(c.allowSend())
        assertEquals(0, ui.count("warning"))
        assertEquals(0, ui.count("checkin"))
    }

    @Test fun nothingIsReadWhenTheLayerIsSwitchedOffOrIncognito() {
        settings = settings.copy(enabled = false)
        openChat()
        type("tôi giận ", ' ')
        timer.advance(1_000)
        assertEquals(0, textReads)
        settings = settings.copy(enabled = true)
        c.onStartInput()
        c.onStartInputView(chat, 0, true)
        type("tôi giận ", ' ')
        timer.advance(1_000)
        assertEquals(0, textReads)
    }

    @Test fun switchingTheLayerOffMidFieldStopsReading() {
        openChat()
        settings = settings.copy(enabled = false)
        type("tôi giận ", ' ')
        timer.advance(1_000)
        assertEquals(0, textReads)
        assertEquals(0, ui.count("nudge"))
    }

    // ---- the nudge ----

    @Test fun anAngryMessageShowsTheNudgeForEightSeconds() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        assertEquals(1, ui.count("nudge"))
        assertEquals(Mood.ANGRY, ui.nudgeMood)
        timer.advance(7_999)
        assertEquals(0, ui.count("hide"))
        timer.advance(1)
        assertEquals(1, ui.count("hide"))
    }

    @Test fun aCalmOrMildMessageShowsNothing() {
        openChat()
        type("hôm nay vui ", ' ')
        timer.advance(0)
        type("tức là mai mình đi ", ' ')
        timer.advance(0)
        assertEquals(0, ui.count("nudge"))
    }

    @Test fun theSameMoodIsNotNudgedTwiceInOneField() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        type("tôi giận lắm ", ' ')
        timer.advance(0)
        assertEquals(1, ui.count("nudge"))
    }

    @Test fun aNewFieldMayNudgeAgain() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        assertEquals(2, ui.count("nudge"))
    }

    @Test fun theCloseButtonDismissesForTheRestOfTheField() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        ui.onNudgeClose!!.invoke()
        assertEquals(1, ui.count("hide"))
        type("tôi buồn ", ' ')
        timer.advance(0)
        assertEquals(1, ui.count("nudge")) // sad is a different mood, but "×" silences the field
    }

    @Test fun tappingTheSentenceOpensTheBreathingPanelAndDoesNotDismiss() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        ui.onNudgeTap!!.invoke()
        assertEquals(1, ui.count("breathing"))
        assertEquals(1, ui.count("hide"))
        type("tôi buồn ", ' ')
        timer.advance(0)
        assertEquals(2, ui.count("nudge")) // not dismissed: a different mood can still be nudged
    }

    @Test fun noNudgeIsCountedWhenTheStripCannotShowIt() {
        ui.canShow = false
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        assertEquals(0, ui.count("nudge"))
        ui.canShow = true
        type("tôi giận ơi ", ' ')
        timer.advance(0)
        assertEquals(1, ui.count("nudge")) // the policy was not asked before, so it still has its turn
    }

    @Test fun aReadingOfAnOldFieldDoesNotNudgeTheNewOne() {
        val queue = ArrayList<Runnable>()
        background = Executor { queue += it }
        val coordinator = newCoordinator()
        queue.removeAll { it.run(); true } // the scorer loads
        openChat(coordinator)
        text = "tôi giận "
        coordinator.onTextChanged(' '.code)
        timer.advance(0)
        assertEquals(1, queue.size) // scoring waits on the background thread
        openChat(coordinator) // the field changes before it finishes
        queue.removeAll { it.run(); true }
        assertEquals(0, ui.count("nudge"))
        assertEquals(0, journal.size)
    }

    @Test fun theNudgeGoesWhenTheFieldIsEmptied() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        type("", ' ')
        timer.advance(0)
        assertEquals(1, ui.count("hide"))
    }

    @Test fun nudgesCanBeSwitchedOff() {
        settings = settings.copy(nudges = false)
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        assertEquals(0, ui.count("nudge"))
    }

    // ---- the send pause ----

    @Test fun aHeatedMessageIsHeldOnceThenSent() {
        openChat()
        text = "tôi giận !!!"
        assertFalse(c.allowSend())
        assertEquals(1, ui.count("warning"))
        assertTrue(c.allowSend())
        assertEquals(1, ui.count("hide")) // the warning goes
    }

    @Test fun theWarningStaysTenSecondsAndTheSecondPressAfterThatIsHeldAgain() {
        openChat()
        text = "tôi giận !!!"
        assertFalse(c.allowSend())
        timer.advance(9_999)
        assertEquals(0, ui.count("hide"))
        timer.advance(1)
        assertEquals(1, ui.count("hide"))
        timer.advance(1) // exactly 10 s still counts as the second press, so wait a moment more
        assertFalse(c.allowSend()) // more than 10 s later: asks again
        assertEquals(2, ui.count("warning"))
    }

    @Test fun aMessageThatIsOnlyClearlyAngryIsNotHeld() {
        openChat()
        text = "tôi giận"
        assertTrue(c.allowSend())
        assertEquals(0, ui.count("warning"))
    }

    @Test fun sendIsNeverHeldWhenThePauseIsOff() {
        settings = settings.copy(sendPause = false)
        openChat()
        text = "tôi giận !!!"
        assertTrue(c.allowSend())
        assertEquals(0, ui.count("warning"))
    }

    @Test fun sendIsNeverHeldWhenNothingCanBeShown() {
        ui.canShow = false
        openChat()
        text = "tôi giận !!!"
        assertTrue(c.allowSend())
        assertTrue(c.allowSend())
        ui.canShow = true
        assertFalse(c.allowSend()) // the policy had not been asked: this is still the first press
    }

    @Test fun sendIsNeverHeldBeforeTheWordListIsLoaded() {
        scorer = null
        val coordinator = newCoordinator()
        openChat(coordinator)
        text = "tôi giận !!!"
        assertTrue(coordinator.allowSend())
    }

    @Test fun sendReadsTheTextWithoutWaitingForTheTimer() {
        openChat()
        text = "tôi giận !!!"
        c.onTextChanged('!'.code) // typing: a read is waiting for the pause
        assertFalse(c.allowSend())
    }

    @Test fun sendIsNotHeldInAPasswordField() {
        c.onStartInput()
        c.onStartInputView(password, 0, false)
        text = "tôi giận !!!"
        assertTrue(c.allowSend())
        assertEquals(0, textReads)
    }

    @Test fun sendWithNoTextIsSent() {
        openChat()
        text = null
        assertTrue(c.allowSend())
    }

    // ---- the check-in ----

    @Test fun theCheckInAsksWhenTheKeyboardOpens() {
        lastCheckIn = 0L
        openChat()
        assertEquals(1, ui.count("checkin"))
    }

    @Test fun theCheckInWaitsUntilTheKeyboardIsOnScreenAndNeverOutlivesTheField() {
        lastCheckIn = 0L
        c.onStartInput()
        c.onStartInputView(chat, 0, false)
        timer.advance(MindfulCoordinator.CHECK_IN_DELAY_MILLIS - 1)
        assertEquals(0, ui.count("checkin"))
        c.onFinishInput() // the field ends before the question is due
        timer.advance(10_000)
        assertEquals(0, ui.count("checkin"))
    }

    @Test fun anAnswerIsJournaledMarkedAndThanked() {
        lastCheckIn = 0L
        openChat()
        ui.onAnswer!!.invoke(CheckInAnswer.SAD)
        assertEquals(listOf(now), marks)
        assertEquals(1, journal.size)
        assertEquals(MoodEvent(now, Mood.SAD, 2, MoodSource.CHECK_IN), journal[0])
        assertEquals(1, ui.count("thanks"))
        timer.advance(1_499)
        assertEquals(0, ui.count("hide"))
        timer.advance(1)
        assertEquals(1, ui.count("hide"))
    }

    @Test fun anAnswerIsNotJournaledWhenTheJournalIsOff() {
        lastCheckIn = 0L
        settings = settings.copy(journal = false)
        openChat()
        ui.onAnswer!!.invoke(CheckInAnswer.GREAT)
        assertEquals(0, journal.size)
        assertEquals(1, marks.size) // but the question still waits its interval
    }

    @Test fun theCloseButtonCountsAsASkip() {
        lastCheckIn = 0L
        openChat()
        ui.onCheckInClose!!.invoke()
        assertEquals(listOf(now), marks)
        assertEquals(0, journal.size)
        assertEquals(0, ui.count("thanks"))
        assertEquals(1, ui.count("hide"))
    }

    @Test fun typingInsteadOfAnsweringCountsAsASkip() {
        lastCheckIn = 0L
        openChat()
        type("a", 'a')
        assertEquals(listOf(now), marks)
        assertEquals(1, ui.count("hide"))
        assertEquals(0, journal.size)
    }

    @Test fun theCheckInIsShownOnceForOneOpeningOfTheKeyboard() {
        lastCheckIn = 0L
        openChat()
        ui.onCheckInClose!!.invoke()
        lastCheckIn = 0 // pretend it was not remembered
        openChat() // the app restarts input in the same keyboard opening
        assertEquals(1, ui.count("checkin"))
        c.onWindowHidden()
        openChat()
        assertEquals(2, ui.count("checkin"))
    }

    @Test fun noCheckInInAPasswordFieldOrWhenItIsNotTimeYet() {
        c.onStartInput()
        c.onStartInputView(password, 0, false)
        assertEquals(0, ui.count("checkin"))
        lastCheckIn = now - 60_000
        openChat()
        assertEquals(0, ui.count("checkin"))
    }

    @Test fun noCheckInWhenItIsSwitchedOffOrTheStripIsAbsent() {
        lastCheckIn = 0L
        settings = settings.copy(checkInHours = 0)
        openChat()
        assertEquals(0, ui.count("checkin"))
        settings = settings.copy(checkInHours = 4)
        ui.canShow = false
        openChat()
        assertEquals(0, ui.count("checkin"))
    }

    // ---- the journal ----

    @Test fun theStrongestReadingsAreWrittenWhenTheFieldEnds() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        type("tôi giận !!! ", ' ')
        timer.advance(0)
        assertEquals(0, journal.size) // nothing is written while typing
        c.onFinishInput()
        assertEquals(1, journal.size)
        assertEquals(Mood.ANGRY, journal[0].mood)
        assertEquals(3, journal[0].intensity)
        assertEquals(MoodSource.TYPING, journal[0].source)
    }

    @Test fun nothingIsJournaledWhenTheJournalIsOff() {
        settings = settings.copy(journal = false)
        openChat()
        type("tôi giận !!! ", ' ')
        timer.advance(0)
        c.onFinishInput()
        assertEquals(0, journal.size)
    }

    @Test fun finishingTheFieldClearsTheMessageAndStopsReading() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        c.onFinishInput()
        assertEquals(1, ui.count("hide"))
        type("tôi buồn ", ' ')
        timer.advance(10_000)
        assertEquals(1, textReads)
    }

    @Test fun aLateTapOnAnOldNudgeDoesNothing() {
        openChat()
        type("tôi giận ", ' ')
        timer.advance(0)
        val tap = ui.onNudgeTap!!
        timer.advance(8_000) // gone
        tap.invoke()
        assertEquals(0, ui.count("breathing"))
    }
}
