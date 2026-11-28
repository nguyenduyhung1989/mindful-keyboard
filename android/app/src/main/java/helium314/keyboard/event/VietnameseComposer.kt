// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

/**
 * Keeps the Vietnamese word being typed and applies the engine's "N backspaces + new characters"
 * output to it, so the target app only ever sees the updated composing word.
 *
 * Invariant: the engine's current word is always a suffix of [text]. Anything typed without the
 * engine (resumed text, non-ASCII letters) is appended literally and starts a fresh engine session.
 */
class VietnameseComposer(private val engine: VietnameseKeyEngine) {
    private val word = StringBuilder()

    // number of code points of [word] the engine knows about
    private var engineLength = 0

    val text: String get() = word.toString()

    val isEmpty: Boolean get() = word.isEmpty()

    /** Forget the current word and start a new engine session (with the current settings). */
    fun reset() {
        word.setLength(0)
        engineLength = 0
        engine.configure(VietnameseConfig.current)
    }

    /** Type an ASCII letter, or a digit inside a word (digits are tone/diacritic keys in VNI). */
    fun type(codePoint: Int) {
        val result = engine.key(codePoint)
        when (result.code) {
            VietnameseKeyResult.UNKNOWN -> appendLiteral(codePoint)
            else -> apply(result, codePoint, appendTypedKey = true)
        }
    }

    /**
     * Seeds the engine with [existing] (a word that is already in the editor) by replaying its keys, then
     * types [key]. Succeeds only if the engine rebuilds the same word and [key] changes it by more than
     * appending a letter (a tone or vowel-mark key); then the composer holds the new word and the engine
     * continues it like a freshly typed word. Otherwise nothing changes: the composer stays empty.
     */
    fun retone(existing: String, key: Int): Boolean {
        val keys = VietnameseWordKeys.keysFor(existing, VietnameseConfig.current.inputType) ?: return false
        word.setLength(0)
        engineLength = 0
        engine.breakWord()
        for (k in keys) type(k)
        var ok = VietnameseWordKeys.sameWord(text, existing)
        if (ok) {
            val before = text
            type(key)
            ok = text != before + String(Character.toChars(key))
        }
        if (!ok) {
            word.setLength(0)
            engineLength = 0
            engine.breakWord()
        }
        return ok
    }

    /** Append text that must not be transformed (e.g. a letter that is not on the Telex/VNI key map). */
    fun appendLiteral(codePoint: Int) {
        word.appendCodePoint(codePoint)
        engineLength = 0
        engine.breakWord()
    }

    /**
     * Backspace inside the word, handled like the desktop engine does.
     * @return false if there is no word, so the key must be handled by the caller.
     */
    fun backspace(): Boolean {
        if (word.isEmpty()) return false
        if (engineLength <= 1) {
            // Deleting the last character the engine knows about: do not hand the engine a backspace
            // that would make it resume a previous word, just end its session.
            removeLastCodePoint()
            engineLength = 0
            engine.breakWord()
            return true
        }
        val result = engine.key(VietnameseKeyEngine.DELETE)
        if (result.code == VietnameseKeyResult.WILL_PROCESS) {
            // the engine already counted the deleted character in its backspace count
            apply(result, 0, appendTypedKey = false)
        } else {
            removeLastCodePoint()
            engineLength--
        }
        return true
    }

    /**
     * A word boundary (space, punctuation, enter, ...): lets the engine restore non-Vietnamese words,
     * then ends the word. The boundary character itself is not part of the result.
     * @return the final text of the word, empty if there was none.
     */
    fun finish(boundary: Int): String {
        if (word.isEmpty()) return ""
        if (engineLength > 0 && boundary != NO_BOUNDARY) {
            val result = engine.key(boundary)
            if (result.code != VietnameseKeyResult.UNKNOWN) apply(result, boundary, appendTypedKey = false)
        }
        val result = word.toString()
        word.setLength(0)
        engineLength = 0
        engine.breakWord()
        return result
    }

    private fun apply(result: VietnameseKeyResult, typed: Int, appendTypedKey: Boolean) {
        when (result.code) {
            VietnameseKeyResult.WILL_PROCESS, VietnameseKeyResult.REPLACE_MACRO -> replaceTail(result)
            VietnameseKeyResult.RESTORE, VietnameseKeyResult.RESTORE_AND_START_NEW_SESSION -> {
                replaceTail(result)
                if (appendTypedKey) appendTyped(typed)
            }
            else -> if (appendTypedKey) appendTyped(typed)
        }
    }

    private fun replaceTail(result: VietnameseKeyResult) {
        var remaining = result.backspaces
        while (remaining > 0 && word.isNotEmpty()) {
            removeLastCodePoint()
            remaining--
        }
        for (cp in result.chars) word.appendCodePoint(cp)
        engineLength = maxOf(0, engineLength - result.backspaces) + result.chars.size
    }

    private fun appendTyped(codePoint: Int) {
        word.appendCodePoint(codePoint)
        engineLength++
    }

    private fun removeLastCodePoint() {
        if (word.isEmpty()) return
        word.setLength(word.length - Character.charCount(word.codePointBefore(word.length)))
    }

    companion object {
        /** pass to [finish] to end the word without telling the engine about a boundary key */
        const val NO_BOUNDARY = Int.MIN_VALUE
    }
}
