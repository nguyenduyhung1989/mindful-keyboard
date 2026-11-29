// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful.ui

import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.CheckInAnswer
import helium314.keyboard.latin.mindful.Mood
import helium314.keyboard.latin.mindful.MindfulUi
import helium314.keyboard.latin.suggestions.SuggestionStripView

/**
 * Shows the messages of the mindfulness layer in the keyboard: one line over the suggestion strip, and the breathing panel over the keys.
 * The views are looked up on every call because the keyboard view is rebuilt when the theme changes.
 */
class MindfulStripUi(
    private val stripSource: () -> SuggestionStripView?,
    private val panelSource: () -> BreathingPanelView?,
    /** Height of the visible main keyboard in pixels; 0 when the keys are not on screen (emoji, clipboard, hidden). */
    private val keyboardHeight: () -> Int,
) : MindfulUi {
    private fun strip(): MindfulStripView? = stripSource()?.mindfulView

    override fun canShow(): Boolean = stripSource()?.isShown == true

    override fun showNudge(mood: Mood, onTap: () -> Unit, onClose: () -> Unit) {
        val view = stripSource() ?: return
        val sentence = when (mood) {
            Mood.ANGRY -> R.string.mindful_nudge_angry
            Mood.SAD -> R.string.mindful_nudge_sad
            else -> R.string.mindful_nudge_stressed
        }
        view.mindfulView.showNudge(view.context.getString(sentence), onTap, onClose)
    }

    override fun showSendWarning() {
        val view = stripSource() ?: return
        view.mindfulView.showText(view.context.getString(R.string.mindful_send_warning), withLeaf = true)
    }

    override fun showCheckIn(onAnswer: (CheckInAnswer) -> Unit, onClose: () -> Unit) {
        val view = stripSource() ?: return
        view.mindfulView.showCheckIn(view.context.getString(R.string.mindful_checkin_question), onAnswer, onClose)
    }

    override fun showThanks() {
        val view = stripSource() ?: return
        view.mindfulView.showText(view.context.getString(R.string.mindful_checkin_thanks), withLeaf = false)
    }

    override fun hideStripMessage() {
        strip()?.hide()
    }

    override fun showBreathing(): Boolean {
        val panel = panelSource() ?: return false
        val height = keyboardHeight()
        if (height <= 0) return false
        panel.show(height)
        return true
    }

    override fun hideBreathing() {
        panelSource()?.hide()
    }
}
