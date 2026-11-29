// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

/**
 * The mindfulness layer ("nhắc tâm") reads the mood of the message being typed, on the phone only.
 * The typed text is never stored, logged or sent anywhere; only [MoodEvent]s (time, mood, strength) are kept.
 */
enum class Mood {
    NEUTRAL, POSITIVE, ANGRY, SAD, STRESSED;

    val isNegative: Boolean get() = this == ANGRY || this == SAD || this == STRESSED
}

/** [intensity]: 0 = nothing, 1 = mild, 2 = clear, 3 = strong. [Mood.NEUTRAL] always comes with 0. */
data class MoodReading(val mood: Mood, val intensity: Int) {
    init {
        require(intensity in 0..3) { "intensity must be 0..3, was $intensity" }
        require(mood != Mood.NEUTRAL || intensity == 0) { "NEUTRAL must have intensity 0" }
    }

    companion object {
        @JvmField val NONE = MoodReading(Mood.NEUTRAL, 0)
    }
}

/**
 * Reads the mood of a piece of text. Implementations must be thread-safe, fast (well under 5 ms for 500 characters
 * on a 2018 phone) and must never keep or send the text. The first one is a word list ([LexiconMoodScorer]); a small
 * on-device classifier can replace it later behind this same interface.
 */
fun interface EmotionScorer {
    fun score(text: String): MoodReading
}

enum class MoodSource { TYPING, CHECK_IN }

/** One line of the on-device mood journal. No text, no app name: only when, which mood, how strong, from where. */
data class MoodEvent(val timeMillis: Long, val mood: Mood, val intensity: Int, val source: MoodSource)
