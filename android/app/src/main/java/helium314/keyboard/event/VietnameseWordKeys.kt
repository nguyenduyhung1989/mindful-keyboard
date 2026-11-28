// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import java.text.Normalizer

/**
 * Turns an existing Vietnamese word (text already in the editor) back into the keys that would have
 * typed it, so the engine can be seeded with it silently and a tone / vowel-mark key can be applied
 * to the whole word, like Laban Key and Unikey do when the cursor is put into a finished word.
 */
object VietnameseWordKeys {
    private const val ACUTE = '\u0301'
    private const val GRAVE = '\u0300'
    private const val HOOK_ABOVE = '\u0309'
    private const val TILDE = '\u0303'
    private const val DOT_BELOW = '\u0323'
    private const val CIRCUMFLEX = '\u0302'
    private const val BREVE = '\u0306'
    private const val HORN = '\u031B'

    private val TELEX_TONES = mapOf(ACUTE to 's', GRAVE to 'f', HOOK_ABOVE to 'r', TILDE to 'x', DOT_BELOW to 'j')
    private val VNI_TONES = mapOf(ACUTE to '1', GRAVE to '2', HOOK_ABOVE to '3', TILDE to '4', DOT_BELOW to '5')
    private val TONE_MARKS = TELEX_TONES.keys

    /**
     * The keys that type [word] for the given input method, or null if the word is not made of
     * Vietnamese letters (digits, punctuation, foreign letters, more than one tone mark).
     */
    fun keysFor(word: String, inputType: Int): IntArray? {
        val vni = inputType == VietnameseConfig.INPUT_VNI
        val tones = if (vni) VNI_TONES else TELEX_TONES
        val keys = ArrayList<Int>()
        var toneKey = 0
        val decomposed = Normalizer.normalize(word, Normalizer.Form.NFD)
        var i = 0
        while (i < decomposed.length) {
            val base = decomposed[i++]
            when {
                base == '\u0111' || base == '\u0110' -> {
                    keys.add(if (base == '\u0111') 'd'.code else 'D'.code)
                    keys.add(if (vni) '9'.code else if (base == '\u0111') 'd'.code else 'D'.code)
                }
                base in 'a'..'z' || base in 'A'..'Z' -> {
                    keys.add(base.code)
                    while (i < decomposed.length && decomposed[i] in COMBINING_RANGE) {
                        val mark = decomposed[i++]
                        when (mark) {
                            CIRCUMFLEX -> keys.add(if (vni) '6'.code else base.code)
                            BREVE -> keys.add(if (vni) '8'.code else if (base.isUpperCase()) 'W'.code else 'w'.code)
                            HORN -> keys.add(if (vni) '7'.code else if (base.isUpperCase()) 'W'.code else 'w'.code)
                            in TONE_MARKS -> {
                                if (toneKey != 0) return null
                                toneKey = tones.getValue(mark).code
                            }
                            else -> return null
                        }
                    }
                }
                else -> return null
            }
        }
        if (keys.isEmpty()) return null
        if (toneKey != 0) keys.add(toneKey)
        return keys.toIntArray()
    }

    /**
     * Whether [a] and [b] are the same word, not counting where the tone mark sits
     * ("hòa" and "hoà" are the same word written with the old and the new tone placement).
     */
    fun sameWord(a: String, b: String): Boolean {
        val (letters1, tone1) = split(a)
        val (letters2, tone2) = split(b)
        return letters1 == letters2 && tone1 == tone2
    }

    private fun split(word: String): Pair<String, String> {
        val letters = StringBuilder()
        val tones = StringBuilder()
        for (c in Normalizer.normalize(word, Normalizer.Form.NFD)) {
            if (c in TONE_MARKS) tones.append(c) else letters.append(c)
        }
        return letters.toString() to tones.toString()
    }

    private val COMBINING_RANGE = '\u0300'..'\u036F'
}
