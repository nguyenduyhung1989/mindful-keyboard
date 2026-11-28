// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.event

import java.text.Normalizer

/**
 * A small stand-in for the OpenKey engine (the native library is not available in JVM tests): Telex and
 * VNI tone keys, vowel marks, đ, old / new tone placement and a rough spell check. Like the real engine,
 * a key that does not change the word other than by adding a letter answers DO_NOTHING.
 */
class FakeTelexEngine : VietnameseKeyEngine {
    private class Letter(val base: Char, val upper: Boolean, var shape: Int = 0)

    private val letters = ArrayList<Letter>()
    private var tone = 0
    private var config = VietnameseConfig()

    override fun configure(config: VietnameseConfig) {
        this.config = config
        breakWord()
    }

    override fun breakWord() {
        letters.clear()
        tone = 0
    }

    override fun key(ch: Int): VietnameseKeyResult {
        if (ch == VietnameseKeyEngine.DELETE) {
            if (letters.isNotEmpty()) letters.removeAt(letters.size - 1)
            return nothing()
        }
        if (ch > 'z'.code || !Character.isLetterOrDigit(ch)) return if (ch == ' '.code || ch < 128) nothing() else VietnameseKeyResult.unknown
        val typed = ch.toChar()
        val before = render()
        val vni = config.inputType == VietnameseConfig.INPUT_VNI
        val lower = typed.lowercaseChar()
        val valid = isValidWord()
        var handled = false
        if (valid) handled = if (vni) applyVni(lower) else applyTelex(lower)
        if (!handled) letters.add(Letter(lower, typed.isUpperCase()))
        val after = render()
        if (after == before + typed) return nothing()
        val oldPoints = before.codePoints().toArray()
        val newPoints = after.codePoints().toArray()
        var common = 0
        while (common < oldPoints.size && common < newPoints.size && oldPoints[common] == newPoints[common]) common++
        return VietnameseKeyResult(
            VietnameseKeyResult.WILL_PROCESS, oldPoints.size - common, newPoints.copyOfRange(common, newPoints.size),
        )
    }

    private fun nothing() = VietnameseKeyResult(VietnameseKeyResult.DO_NOTHING, 0, IntArray(0))

    private fun applyTelex(key: Char): Boolean {
        when (key) {
            's' -> return setTone(1)
            'f' -> return setTone(2)
            'r' -> return setTone(3)
            'x' -> return setTone(4)
            'j' -> return setTone(5)
            'z' -> return setTone(0, mustHaveTone = true)
            'w' -> {
                val last = letters.lastOrNull() ?: return false
                if (last.shape == 0 && last.base in "aou") { last.shape = 2; return true }
            }
            'a', 'e', 'o', 'd' -> {
                val last = letters.lastOrNull() ?: return false
                if (last.base == key && last.shape == 0) { last.shape = 1; return true }
            }
        }
        return false
    }

    private fun applyVni(key: Char): Boolean {
        when (key) {
            '1' -> return setTone(1)
            '2' -> return setTone(2)
            '3' -> return setTone(3)
            '4' -> return setTone(4)
            '5' -> return setTone(5)
            '0' -> return setTone(0, mustHaveTone = true)
        }
        val (targets, shape) = when (key) {
            '6' -> "aeo" to 1
            '7' -> "ou" to 2
            '8' -> "a" to 2
            '9' -> "d" to 1
            else -> return false
        }
        val letter = letters.lastOrNull { it.base in targets && it.shape == 0 } ?: return false
        letter.shape = shape
        return true
    }

    private fun setTone(value: Int, mustHaveTone: Boolean = false): Boolean {
        if (mustHaveTone && tone == 0) return false
        if (!mustHaveTone && tone == value) return false
        if (letters.none { it.base in VOWELS }) return false
        tone = value
        return true
    }

    private fun isValidWord(): Boolean {
        val skeleton = letters.joinToString("") { if (it.base == 'd' && it.shape == 1) "đ" else it.base.toString() }
        return VALID_WORD.matches(skeleton)
    }

    private fun toneIndex(): Int {
        val vowels = letters.indices.filter { letters[it].base in VOWELS }.toMutableList()
        if (vowels.isEmpty()) return -1
        // "gi" and "qu": the second letter is part of the consonant
        if (vowels.size > 1 && vowels[0] == 1 && ((letters[0].base == 'g' && letters[1].base == 'i') || (letters[0].base == 'q' && letters[1].base == 'u'))) {
            vowels.removeAt(0)
        }
        vowels.lastOrNull { letters[it].shape != 0 && letters[it].base != 'd' }?.let { return it }
        if (vowels.size == 1) return vowels[0]
        val closed = vowels.last() != letters.size - 1
        if (closed) return vowels[1]
        if (vowels.size == 3) return vowels[1]
        val pair = "" + letters[vowels[0]].base + letters[vowels[1]].base
        return if (config.modernOrthography && pair in setOf("oa", "oe", "uy")) vowels[1] else vowels[0]
    }

    private fun render(): String {
        val index = if (tone == 0) -1 else toneIndex()
        val sb = StringBuilder()
        for ((i, letter) in letters.withIndex()) {
            val marks = StringBuilder().append(letter.base)
            when {
                letter.base == 'd' && letter.shape == 1 -> { marks.setLength(0); marks.append('đ') }
                letter.shape == 1 -> marks.append(0x0302.toChar())
                letter.shape == 2 && letter.base == 'a' -> marks.append(0x0306.toChar())
                letter.shape == 2 -> marks.append(0x031B.toChar())
            }
            if (i == index) marks.append(TONES[tone - 1])
            val composed = Normalizer.normalize(marks, Normalizer.Form.NFC)
            sb.append(if (letter.upper) composed.uppercase() else composed)
        }
        return sb.toString()
    }

    companion object {
        private const val VOWELS = "aeiouy"
        private val TONES = charArrayOf(0x0301.toChar(), 0x0300.toChar(), 0x0309.toChar(), 0x0303.toChar(), 0x0323.toChar())
        private val VALID_WORD = Regex(
            "^(b|c|ch|d|đ|g|gh|gi|h|k|kh|l|m|n|ng|ngh|nh|p|ph|q|qu|r|s|t|th|tr|v|x)?[aeiouy]*(c|ch|m|n|ng|nh|p|t)?$",
        )
    }
}
