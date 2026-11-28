// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

/** The pages of the first-run setup: a short welcome, the two steps, and the try-typing page. */
enum class SetupPage { INTRO, ENABLE, CHOOSE, TRY }

/** What the system says right now: MindfulKey is switched on in the keyboard list, and is the keyboard in use. */
data class SetupProgress(val enabled: Boolean, val selected: Boolean)

/**
 * The rules of the setup pages, free of any screen code.
 * The page only moves forward by itself, and only when a step turns from not done to done while its page is shown.
 * "Tiếp" always moves on, whether or not the step is done.
 */
object SetupFlow {
    val first = SetupPage.INTRO

    /** The page "Tiếp" leads to, or null on the last page (there the button finishes the setup). */
    fun next(page: SetupPage): SetupPage? = when (page) {
        SetupPage.INTRO -> SetupPage.ENABLE
        SetupPage.ENABLE -> SetupPage.CHOOSE
        SetupPage.CHOOSE -> SetupPage.TRY
        SetupPage.TRY -> null
    }

    /** The page before [page], or null on the welcome page. */
    fun previous(page: SetupPage): SetupPage? = when (page) {
        SetupPage.INTRO -> null
        SetupPage.ENABLE -> SetupPage.INTRO
        SetupPage.CHOOSE -> SetupPage.ENABLE
        SetupPage.TRY -> SetupPage.CHOOSE
    }

    /** The page to show after the system state changed from [old] to [new]. */
    fun afterChange(page: SetupPage, old: SetupProgress, new: SetupProgress): SetupPage {
        var result = page
        if (result == SetupPage.ENABLE && !old.enabled && new.enabled) result = SetupPage.CHOOSE
        if (result == SetupPage.CHOOSE && !old.selected && new.selected) result = SetupPage.TRY
        return result
    }

    /** Whether the step of [page] is done. The welcome and try-typing pages are never "done". */
    fun isDone(page: SetupPage, progress: SetupProgress): Boolean = when (page) {
        SetupPage.ENABLE -> progress.enabled
        SetupPage.CHOOSE -> progress.selected
        else -> false
    }

    /** The earlier step that [page] needs but that is not done yet, or null if nothing is missing. */
    fun missingStep(page: SetupPage, progress: SetupProgress): SetupPage? = when (page) {
        SetupPage.CHOOSE -> if (progress.enabled) null else SetupPage.ENABLE
        SetupPage.TRY -> when {
            !progress.enabled -> SetupPage.ENABLE
            !progress.selected -> SetupPage.CHOOSE
            else -> null
        }
        else -> null
    }

    /** 1, 2 or 3 for the steps shown in the list of steps, 0 for the welcome page. */
    fun stepNumber(page: SetupPage): Int = when (page) {
        SetupPage.INTRO -> 0
        SetupPage.ENABLE -> 1
        SetupPage.CHOOSE -> 2
        SetupPage.TRY -> 3
    }
}
