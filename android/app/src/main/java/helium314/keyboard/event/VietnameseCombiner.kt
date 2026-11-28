// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import java.util.ArrayList

/**
 * Combiner for Vietnamese typing (Telex, VNI, Simple Telex) on top of the OpenKey engine.
 *
 * The word being typed lives in [VietnameseComposer] and is shown as the composing text (through
 * [combiningStateFeedback]); the target app never sees intermediate states or fake backspaces.
 * A word boundary hands the final word on as a [KeyCode.MULTIPLE_CODE_POINTS] event, followed by the
 * boundary event itself, the same way [HangulCombiner] does.
 */
class VietnameseCombiner(engine: VietnameseKeyEngine = VietnameseNativeEngine) : Combiner {
    private val composer = VietnameseComposer(engine)

    /** While true, events are not transformed (used when existing text is put back into the composer). */
    var rawInput = false

    init {
        composer.reset()
    }

    /** Text held by the combiner (not yet part of the chain's combined text). */
    val pendingText: String get() = composer.text

    /**
     * Re-composes a finished word with the cursor in or at the end of it: if [event] is a tone or vowel-mark
     * key for that word (see [VietnameseComposer.retone]) the word becomes the pending text, now with the mark applied.
     */
    fun retone(existing: String, event: Event): Boolean {
        if (rawInput || !composer.isEmpty || event.isFunctionalKeyEvent || event.isSuggestionStripPress || event.isGesture) return false
        val codePoint = event.codePoint
        if (!isAsciiLetter(codePoint) && !isAsciiDigit(codePoint)) return false
        return composer.retone(existing, codePoint)
    }

    /** Ends the word without a boundary key; returns the text that was pending. */
    fun flush(): String = composer.finish(VietnameseComposer.NO_BOUNDARY)

    override fun processEvent(previousEvents: ArrayList<Event>?, event: Event): Event {
        if (rawInput || event.isSuggestionStripPress || event.isGesture) return event
        if (event.isFunctionalKeyEvent) {
            return when (event.keyCode) {
                KeyCode.DELETE -> if (composer.backspace()) Event.createConsumedEvent(event) else event
                in KEYS_KEEPING_THE_WORD -> event
                else -> endWord(event, VietnameseComposer.NO_BOUNDARY)
            }
        }
        val codePoint = event.codePoint
        return when {
            isAsciiLetter(codePoint) || (isAsciiDigit(codePoint) && !composer.isEmpty) -> {
                composer.type(codePoint)
                Event.createConsumedEvent(event)
            }
            Character.isLetter(codePoint) -> {
                // a letter the engine does not know (e.g. from a long-press popup): keep it as typed
                composer.appendLiteral(codePoint)
                Event.createConsumedEvent(event)
            }
            else -> endWord(event, codePoint)
        }
    }

    private fun endWord(event: Event, boundary: Int): Event {
        val text = composer.finish(boundary)
        if (text.isEmpty()) return event
        return Event.createSoftwareTextEvent(text, KeyCode.MULTIPLE_CODE_POINTS, event)
    }

    override val combiningStateFeedback: CharSequence get() = composer.text

    override fun reset() {
        composer.reset()
    }

    private fun isAsciiLetter(codePoint: Int) = codePoint in 'a'.code..'z'.code || codePoint in 'A'.code..'Z'.code

    private fun isAsciiDigit(codePoint: Int) = codePoint in '0'.code..'9'.code

    companion object {
        /** Keys that switch keyboard layers or modifiers; they do not end the word. */
        private val KEYS_KEEPING_THE_WORD = setOf(
            KeyCode.SHIFT, KeyCode.CAPS_LOCK, KeyCode.SYMBOL_ALPHA, KeyCode.ALPHA, KeyCode.SYMBOL, KeyCode.NUMPAD,
        )
    }
}
