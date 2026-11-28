// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pages of the first-run setup: what is done, what moves on by itself, what "Tiếp" does. */
class SetupFlowTest {
    private val nothing = SetupProgress(enabled = false, selected = false)
    private val enabled = SetupProgress(enabled = true, selected = false)
    private val all = SetupProgress(enabled = true, selected = true)

    @Test fun stepsAreDoneByWhatTheSystemSays() {
        assertFalse(SetupFlow.isDone(SetupPage.ENABLE, nothing))
        assertTrue(SetupFlow.isDone(SetupPage.ENABLE, enabled))
        assertFalse(SetupFlow.isDone(SetupPage.CHOOSE, enabled))
        assertTrue(SetupFlow.isDone(SetupPage.CHOOSE, all))
        assertFalse(SetupFlow.isDone(SetupPage.INTRO, all))
        assertFalse(SetupFlow.isDone(SetupPage.TRY, all))
    }

    @Test fun nextWorksOnEveryPageWhateverIsDone() {
        assertEquals(SetupPage.ENABLE, SetupFlow.next(SetupPage.INTRO))
        assertEquals(SetupPage.CHOOSE, SetupFlow.next(SetupPage.ENABLE))
        assertEquals(SetupPage.TRY, SetupFlow.next(SetupPage.CHOOSE))
        assertNull(SetupFlow.next(SetupPage.TRY)) // the last page finishes instead
        // pressing Tiếp only: from the welcome page to the last one in three presses, with nothing done
        var page = SetupFlow.first
        repeat(3) { page = SetupFlow.next(page)!! }
        assertEquals(SetupPage.TRY, page)
    }

    @Test fun previousIsTheReverseOfNext() {
        assertNull(SetupFlow.previous(SetupPage.INTRO))
        listOf(SetupPage.INTRO, SetupPage.ENABLE, SetupPage.CHOOSE).forEach {
            assertEquals(it, SetupFlow.previous(SetupFlow.next(it)!!))
        }
    }

    @Test fun enablingMovesOnToChoosing() {
        assertEquals(SetupPage.CHOOSE, SetupFlow.afterChange(SetupPage.ENABLE, nothing, enabled))
    }

    @Test fun choosingMovesOnToTryTyping() {
        assertEquals(SetupPage.TRY, SetupFlow.afterChange(SetupPage.CHOOSE, enabled, all))
    }

    @Test fun enablingAndChoosingAtOnceLandsOnTryTyping() {
        assertEquals(SetupPage.TRY, SetupFlow.afterChange(SetupPage.ENABLE, nothing, all))
    }

    @Test fun nothingMovesByItselfWithoutAChange() {
        for (page in SetupPage.values()) for (p in listOf(nothing, enabled, all))
            assertEquals(page, SetupFlow.afterChange(page, p, p), "$page $p")
    }

    @Test fun aStepThatWasAlreadyDoneDoesNotMoveThePage() {
        // the user came to step 1 although it is done: stay, the card says it is done
        assertEquals(SetupPage.ENABLE, SetupFlow.afterChange(SetupPage.ENABLE, enabled, enabled))
    }

    @Test fun neverMovesBackwardsOrOutOfAnUnrelatedPage() {
        // the user pressed Tiếp ahead to the choose page and then switched MindfulKey off: stay on that page
        assertEquals(SetupPage.CHOOSE, SetupFlow.afterChange(SetupPage.CHOOSE, enabled, nothing))
        // enabling while on the welcome or choose page does not skip to another page
        assertEquals(SetupPage.INTRO, SetupFlow.afterChange(SetupPage.INTRO, nothing, enabled))
        assertEquals(SetupPage.CHOOSE, SetupFlow.afterChange(SetupPage.CHOOSE, nothing, enabled))
        assertEquals(SetupPage.TRY, SetupFlow.afterChange(SetupPage.TRY, nothing, all))
    }

    @Test fun chooseNeedsEnableFirst() {
        assertEquals(SetupPage.ENABLE, SetupFlow.missingStep(SetupPage.CHOOSE, nothing))
        assertNull(SetupFlow.missingStep(SetupPage.CHOOSE, enabled))
    }

    @Test fun tryTypingNamesTheFirstStepThatIsMissing() {
        assertEquals(SetupPage.ENABLE, SetupFlow.missingStep(SetupPage.TRY, nothing))
        assertEquals(SetupPage.CHOOSE, SetupFlow.missingStep(SetupPage.TRY, enabled))
        assertNull(SetupFlow.missingStep(SetupPage.TRY, all))
    }

    @Test fun theFirstStepsNeedNothing() {
        assertNull(SetupFlow.missingStep(SetupPage.INTRO, nothing))
        assertNull(SetupFlow.missingStep(SetupPage.ENABLE, nothing))
    }

    @Test fun stepsAreNumberedFromOne() {
        assertEquals(listOf(0, 1, 2, 3), SetupPage.values().map { SetupFlow.stepNumber(it) })
    }
}
