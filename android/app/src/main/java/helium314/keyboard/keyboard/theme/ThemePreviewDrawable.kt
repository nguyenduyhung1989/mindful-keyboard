// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import helium314.keyboard.keyboard.KeyboardTheme

/** A small drawing of a keyboard in the colours of a [ThemeChoice], used for the preview tiles. The automatic theme is split in two halves. */
class ThemePreviewDrawable(private val choice: ThemeChoice) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val rect = RectF()
    private val cornerFactor = if (choice.style == KeyboardTheme.STYLE_ROUNDED) 0.4f else 0.2f

    override fun draw(canvas: Canvas) {
        val b = bounds
        val night = choice.nightPalette
        if (night == null) {
            drawPalette(canvas, choice.palette, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
            return
        }
        val mid = (b.left + b.right) / 2f
        canvas.save()
        canvas.clipRect(b.left.toFloat(), b.top.toFloat(), mid, b.bottom.toFloat())
        drawPalette(canvas, choice.palette, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        canvas.restore()
        canvas.save()
        canvas.clipRect(mid, b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        drawPalette(canvas, night, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        canvas.restore()
    }

    private fun drawPalette(canvas: Canvas, p: ThemePalette, left: Float, top: Float, right: Float, bottom: Float) {
        paint.color = p.background
        canvas.drawRect(left, top, right, bottom, paint)
        val w = right - left
        val h = bottom - top
        val pad = w * 0.03f
        val gap = w * 0.014f
        val keyH = (h - 2 * pad - 3 * gap) / 4f
        val radius = keyH * cornerFactor
        textPaint.textSize = keyH * 0.55f
        textPaint.color = p.text

        fun key(l: Float, t: Float, kw: Float, color: Int, label: String? = null) {
            paint.color = color
            rect.set(l, t, l + kw, t + keyH)
            canvas.drawRoundRect(rect, radius, radius, paint)
            if (label != null) canvas.drawText(label, rect.centerX(), rect.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        }

        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        rows.forEachIndexed { i, letters ->
            val y = top + pad + i * (keyH + gap)
            val unit = (w - 2 * pad - 9 * gap) / 10f // width of a key in the first row
            if (i == 2) {
                val wide = unit * 1.45f
                val rowStart = left + pad
                key(rowStart, y, wide, p.functionalKeys)
                letters.forEachIndexed { j, c -> key(rowStart + wide + gap + j * (unit + gap), y, unit, p.keys, c.toString()) }
                key(rowStart + wide + gap + letters.length * (unit + gap), y, wide, p.functionalKeys)
            } else {
                val rowStart = left + pad + if (i == 1) (unit + gap) / 2f else 0f
                letters.forEachIndexed { j, c -> key(rowStart + j * (unit + gap), y, unit, p.keys, c.toString()) }
            }
        }
        val y = top + pad + 3 * (keyH + gap)
        val unit = (w - 2 * pad - 9 * gap) / 10f
        var x = left + pad
        key(x, y, unit * 1.5f, p.functionalKeys); x += unit * 1.5f + gap
        key(x, y, unit, p.functionalKeys); x += unit + gap
        val spaceW = w - 2 * pad - (unit * 1.5f + gap) - (unit + gap) - (unit + gap) - (unit * 1.5f + gap)
        key(x, y, spaceW, p.spaceBar); x += spaceW + gap
        key(x, y, unit, p.functionalKeys); x += unit + gap
        key(x, y, right - pad - x, p.accent)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
