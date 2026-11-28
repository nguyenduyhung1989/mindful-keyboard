// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

/** Draws the particles of a [TouchEffectPool]. Paints and shapes are made once, so drawing a frame allocates nothing. */
class TouchEffectPainter(density: Float) {
    /** The colour of the rings, bubbles and sparkles: the label colour of the theme, which is readable on the keys. */
    var color = 0xFF37474F.toInt()

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * density }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val starPath = polygonStar(5, 1f, 0.45f)
    private val sparkPath = polygonStar(4, 1f, 0.18f)
    private val petalPath = Path().apply {
        moveTo(0f, -1f)
        quadTo(0.9f, -0.3f, 0f, 1f)
        quadTo(-0.9f, -0.3f, 0f, -1f)
        close()
    }

    fun draw(canvas: Canvas, pool: TouchEffectPool, now: Long) {
        for (i in 0 until TouchEffectPool.CAPACITY) {
            val p = pool.progress(i, now)
            if (p < 0f) continue
            val fade = 1f - p
            val px = pool.positionX(i, now)
            val py = pool.positionY(i, now)
            val size = pool.size[i]
            when (pool.kind[i]) {
                TouchEffectPool.RING -> {
                    strokePaint.color = withAlpha(color, 0.55f * fade)
                    canvas.drawCircle(px, py, size * (0.25f + 0.75f * p), strokePaint)
                }
                TouchEffectPool.BUBBLE -> {
                    val sway = sin(p * 9f + i) * size * 0.25f
                    strokePaint.color = withAlpha(color, 0.5f * fade)
                    fillPaint.color = withAlpha(color, 0.1f * fade)
                    canvas.drawCircle(px + sway, py, size, fillPaint)
                    canvas.drawCircle(px + sway, py, size, strokePaint)
                }
                TouchEffectPool.STAR -> drawShape(canvas, starPath, px, py, size, pool.rotation[i] + pool.spin[i] * p, withAlpha(STAR_COLOR, fade))
                TouchEffectPool.PETAL -> drawShape(canvas, petalPath, px, py, size, pool.rotation[i] + pool.spin[i] * p, withAlpha(PETAL_COLOR, 0.9f * fade))
                TouchEffectPool.SPARK -> {
                    val twinkle = 0.5f + 0.5f * cos(p * 18f + i)
                    drawShape(canvas, sparkPath, px, py, size * (0.6f + 0.6f * twinkle), pool.rotation[i], withAlpha(color, fade * (0.5f + 0.5f * twinkle)))
                }
            }
        }
    }

    private fun drawShape(canvas: Canvas, path: Path, px: Float, py: Float, size: Float, degrees: Float, argb: Int) {
        fillPaint.color = argb
        canvas.save()
        canvas.translate(px, py)
        canvas.rotate(degrees)
        canvas.scale(size, size)
        canvas.drawPath(path, fillPaint)
        canvas.restore()
    }

    private fun withAlpha(argb: Int, alpha: Float): Int {
        val a = ((argb ushr 24) * alpha.coerceIn(0f, 1f)).toInt()
        return (a shl 24) or (argb and 0xFFFFFF)
    }

    private companion object {
        const val STAR_COLOR = 0xFFFFB300.toInt()
        const val PETAL_COLOR = 0xFFF48FB1.toInt()

        /** A star with [points] points: outer radius [outer], inner radius [inner] times that, one point up. */
        fun polygonStar(points: Int, outer: Float, inner: Float): Path {
            val path = Path()
            for (i in 0 until points * 2) {
                val r = if (i % 2 == 0) outer else outer * inner
                val a = -Math.PI.toFloat() / 2 + i * Math.PI.toFloat() / points
                val px = cos(a) * r
                val py = sin(a) * r
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            return path
        }
    }
}
