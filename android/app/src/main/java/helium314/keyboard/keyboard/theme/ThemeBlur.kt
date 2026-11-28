// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

/** A box blur on ARGB pixels (three passes look like a soft Gaussian blur). Works on any Android version and without the GPU. */
object ThemeBlur {
    const val MAX_RADIUS = 25

    /** Blurs [pixels] (row after row, [width] x [height]) in place; a [radius] of 0 or less changes nothing. */
    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        require(pixels.size >= width * height) { "pixel array is too small" }
        val r = radius.coerceAtMost(MAX_RADIUS)
        if (r <= 0 || width <= 0 || height <= 0) return
        val temp = IntArray(pixels.size)
        repeat(3) {
            pass(pixels, temp, width, height, r, horizontal = true)
            pass(temp, pixels, width, height, r, horizontal = false)
        }
    }

    private fun pass(src: IntArray, dst: IntArray, width: Int, height: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) height else width
        val length = if (horizontal) width else height
        val window = 2 * r + 1
        for (line in 0 until lines) {
            fun index(i: Int) = if (horizontal) line * width + i else i * width + line
            var a = 0
            var red = 0
            var g = 0
            var b = 0
            // the window at position 0 covers -r..r, positions outside the photo repeat the edge pixel
            for (i in -r..r) {
                val p = src[index(i.coerceIn(0, length - 1))]
                a += p ushr 24
                red += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until length) {
                dst[index(i)] = ((a / window) shl 24) or ((red / window) shl 16) or ((g / window) shl 8) or (b / window)
                val out = src[index((i - r).coerceIn(0, length - 1))]
                val inc = src[index((i + r + 1).coerceIn(0, length - 1))]
                a += (inc ushr 24) - (out ushr 24)
                red += ((inc shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inc shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inc and 0xFF) - (out and 0xFF)
            }
        }
    }
}
