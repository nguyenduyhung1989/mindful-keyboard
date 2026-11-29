// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import androidx.annotation.StringRes
import helium314.keyboard.latin.R

/** The word for a mood inside a sentence or a legend ("vui", "đang nóng", "buồn", "mệt"); null for [Mood.NEUTRAL]. */
@StringRes
fun Mood.wordRes(): Int? = when (this) {
    Mood.POSITIVE -> R.string.mindful_mood_positive
    Mood.ANGRY -> R.string.mindful_mood_angry
    Mood.SAD -> R.string.mindful_mood_sad
    Mood.STRESSED -> R.string.mindful_mood_stressed
    Mood.NEUTRAL -> null
}

/** The label of a check-in button ("Vui", "Ổn", "Mệt", "Buồn", "Bực"). The question itself is R.string.mindful_checkin_question. */
@StringRes
fun CheckInAnswer.labelRes(): Int = when (this) {
    CheckInAnswer.GREAT -> R.string.mindful_checkin_great
    CheckInAnswer.OK -> R.string.mindful_checkin_ok
    CheckInAnswer.TIRED -> R.string.mindful_checkin_tired
    CheckInAnswer.SAD -> R.string.mindful_checkin_sad
    CheckInAnswer.ANGRY -> R.string.mindful_checkin_angry
}
