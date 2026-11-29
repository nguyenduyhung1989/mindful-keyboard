// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import java.text.Normalizer

/** Small text helpers for the mood word list: NFC and accent stripping without regex or per-call normalizer work. */
internal object MoodText {
    private val COMBINING_MARKS = 0x0300..0x036F

    /** Maps every Latin letter with marks (Vietnamese and neighbours) to its plain ASCII letter; built once. */
    private val base = CharArray(0x1F00) { it.toChar() }

    init {
        for (code in 0xC0 until base.size) {
            val ch = code.toChar()
            if (!Character.isLetter(ch)) continue
            val first = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)[0]
            if (first.code < 0x80 && first.isLetter()) base[code] = first
        }
        base['đ'.code] = 'd'
        base['Đ'.code] = 'D'
    }

    /** NFC form of [s]. Text without combining marks is returned as is: Vietnamese typed on a phone is precomposed already. */
    fun nfc(s: String): String {
        for (c in s) if (c.code in COMBINING_MARKS) return Normalizer.normalize(s, Normalizer.Form.NFC)
        return s
    }

    private fun plainChar(c: Char): Char = if (c.code < base.size) base[c.code] else c

    /** [s] without tone marks and other accents (tone marks and the stroke of the d are removed). Returns [s] itself when nothing changes. */
    fun strip(s: String): String {
        var first = -1
        for (i in s.indices) {
            if (plainChar(s[i]) != s[i]) { first = i; break }
        }
        if (first < 0) return s
        val out = StringBuilder(s.length)
        out.append(s, 0, first)
        for (i in first until s.length) out.append(plainChar(s[i]))
        return out.toString()
    }
}
