// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.internal

import android.graphics.Canvas
import android.os.SystemClock
import helium314.keyboard.keyboard.PointerTracker

/**
 * Draws the touch effects over the keyboard, in the same light overlay view as the gesture trail. Everything is made once
 * (paints, shapes, particle arrays); a key press only fills a few array slots, and the view is redrawn every frame only
 * while a particle is on screen.
 */
class TouchEffectDrawingPreview(density: Float) : AbstractDrawingPreview() {
    private val pool = TouchEffectPool()
    private val painter = TouchEffectPainter(density)

    init {
        setPreviewEnabled(true)
    }

    fun setColor(argb: Int) {
        painter.color = argb
    }

    /** Starts [effect] for a key whose centre is at ([cx], [cy]) in keyboard coordinates and that is [keyHeight] high. */
    fun show(effect: String, cx: Float, cy: Float, keyHeight: Float) {
        if (effect == TouchEffects.OFF) return
        pool.spawn(effect, cx, cy, keyHeight, SystemClock.uptimeMillis())
        invalidateDrawingView()
    }

    override fun setPreviewPosition(tracker: PointerTracker) {}

    override fun onDeallocateMemory() = pool.clear()

    override fun drawPreview(canvas: Canvas) {
        if (!isPreviewEnabled) return
        val now = SystemClock.uptimeMillis()
        painter.draw(canvas, pool, now)
        if (pool.isBusy(now)) invalidateDrawingView()
    }
}
