// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import helium314.keyboard.keyboard.KeyboardTheme

/**
 * A small drawing of a keyboard in the colours of a [ThemeChoice], used for the preview tiles and the live preview of the
 * theme creator. The automatic theme is split in two halves. [background] (a photo, a painting or one of our backgrounds)
 * is drawn behind the keys, covering the drawing without stretching, the labels use [typeface] at [labelScale] times their size.
 */
class ThemePreviewDrawable(
    private val choice: ThemeChoice,
    private val background: Bitmap? = null,
    typeface: Typeface? = null,
    private val labelScale: Float = 1f,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        this.typeface = typeface ?: Typeface.DEFAULT
    }
    /** A theme the user made without key borders shows no key shapes, as the keyboard does. */
    private val drawKeyShapes = !(choice.userTheme != null && choice.borders == false)
    private val source = Rect()
    private val target = Rect()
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
        if (background != null) {
            target.set(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
            // MindfulKey: the picture covers the tile from its middle instead of being stretched to it
            val cover = ThemeArt.coverRect(background.width, background.height, target.width().coerceAtLeast(1), target.height().coerceAtLeast(1))
            source.set(cover.left, cover.top, cover.right, cover.bottom)
            canvas.drawBitmap(background, source, target, paint)
        }
        val w = right - left
        val h = bottom - top
        val pad = w * 0.03f
        val gap = w * 0.014f
        val keyH = (h - 2 * pad - 3 * gap) / 4f
        val radius = keyH * cornerFactor
        textPaint.textSize = keyH * 0.55f * labelScale.coerceIn(0.5f, 1.4f)
        textPaint.color = p.text

        fun key(l: Float, t: Float, kw: Float, color: Int, label: String? = null) {
            rect.set(l, t, l + kw, t + keyH)
            if (drawKeyShapes) {
                paint.color = color
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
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

    companion object {
        private val backgrounds = LruCache<String, Bitmap>(24)

        /**
         * The preview tile of [choice]: a theme with a background (the user's own, a painting or a generated background)
         * also shows its picture and font. [small] is for the keyboard's own picker, where the pictures are kept even smaller.
         */
        fun forChoice(context: Context, choice: ThemeChoice, small: Boolean = false): ThemePreviewDrawable {
            val theme = choice.userTheme ?: return ThemePreviewDrawable(choice)
            return ThemePreviewDrawable(choice, tileBackground(context, theme, small), typefaceOf(context, theme.fontId), theme.fontScale)
        }

        private fun tileBackground(context: Context, theme: UserTheme, small: Boolean): Bitmap? {
            if (!theme.background.hasImage) return null
            val width = if (small) 180 else 360
            val height = if (small) 95 else 190
            val stamp = if (theme.background is ThemeBackground.Photo) ThemeBitmaps.renderedFile(context, theme.id).lastModified() else 0L
            val key = "${theme.id}/${theme.background}/$stamp/$width"
            backgrounds.get(key)?.let { return it }
            return ThemeBitmaps.backgroundFor(context, theme, width, height)?.also { backgrounds.put(key, it) }
        }

        /** The typeface of a bundled font, or null for the system font. */
        fun typefaceOf(context: Context, fontId: String): Typeface? {
            val font = ThemeFonts.byId(fontId)
            return if (font.resId == 0) null else try { ResourcesCompat.getFont(context, font.resId) } catch (_: Exception) { null }
        }
    }
}
