// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.mindful.ui.BreathingTimeline.Phase
import helium314.keyboard.latin.settings.Settings
import kotlin.math.min

/**
 * The breathing exercise, drawn over the keys (same size as the keyboard, so nothing jumps): a circle grows while the user breathes in
 * for 4 s and shrinks while breathing out for 6 s, 3 times, with the round counter and a big "Xong" button that works at any time.
 * When the system animations are off the circle stays still and the same texts count down the seconds instead.
 * Timing comes from [BreathingTimeline] and the real clock. No sound, no vibration, nothing is recorded.
 */
class BreathingPanelView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private val colors = Settings.getValues().mColors
    private val textColor = colors.get(ColorType.KEY_TEXT)
    private val density = resources.displayMetrics.density

    private val counter = TextView(context)
    private val done = TextView(context)
    private val circle = CircleView(context)

    private var startMillis = 0L
    private var animated = true
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val frame = BreathingTimeline.frameAt(SystemClock.uptimeMillis() - startMillis)
            if (frame.finished) {
                hide()
                return
            }
            counter.text = context.getString(R.string.mindful_breath_counter, frame.cycle, BreathingTimeline.CYCLES)
            val phaseText = context.getString(if (frame.phase == Phase.INHALE) R.string.mindful_breath_in else R.string.mindful_breath_out)
            if (animated) {
                circle.update(frame.circleScale, phaseText)
                postOnAnimation(this)
            } else {
                circle.update(RESTING_SCALE, "$phaseText ${frame.secondsLeft}")
                postDelayed(this, STILL_REFRESH_MILLIS)
            }
        }
    }

    init {
        orientation = VERTICAL
        visibility = GONE
        isClickable = true // the keys underneath must not get these touches
        isSoundEffectsEnabled = false
        isHapticFeedbackEnabled = false
        setBackgroundColor(colors.get(ColorType.MAIN_BACKGROUND) or OPAQUE)
        setPadding(dp(12), dp(4), dp(12), dp(4))

        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        counter.apply {
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding(dp(8), 0, 0, 0)
        }
        bar.addView(counter, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        done.apply {
            text = context.getString(R.string.mindful_breath_done)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(120)
            minHeight = dp(52)
            background = chip()
            isClickable = true
            isSoundEffectsEnabled = false
            isHapticFeedbackEnabled = false
            setOnClickListener { hide() }
        }
        bar.addView(done, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(bar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(circle, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    val isShowing: Boolean get() = visibility == VISIBLE

    /** Starts the exercise over the keys; [heightPx] is the height of the keyboard so the panel covers it exactly. */
    fun show(heightPx: Int) {
        layoutParams = layoutParams.apply { height = heightPx }
        animated = animationsEnabled(context)
        startMillis = SystemClock.uptimeMillis()
        running = true
        visibility = VISIBLE
        removeCallbacks(tick)
        tick.run()
    }

    /** Back to the keys. */
    fun hide() {
        running = false
        removeCallbacks(tick)
        visibility = GONE
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun chip(): StateListDrawable {
        fun shape(alpha: Int) = GradientDrawable().apply {
            cornerRadius = dp(26).toFloat()
            setColor(ColorUtils.setAlphaComponent(textColor, alpha))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(90))
            addState(intArrayOf(), shape(40))
        }
    }

    private fun dp(value: Int) = (value * density + 0.5f).toInt()

    private inner class CircleView(context: Context) : View(context) {
        private var scale = RESTING_SCALE
        private var caption = ""
        private val accent = ColorUtils.setAlphaComponent(colors.get(ColorType.ACTION_KEY_BACKGROUND), 255)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(accent, 110) }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(accent, 230)
            style = Paint.Style.STROKE
            strokeWidth = dp(3).toFloat()
        }
        private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textAlign = Paint.Align.CENTER
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 26f, resources.displayMetrics)
        }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        fun update(newScale: Float, newCaption: String) {
            scale = newScale
            caption = newCaption
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val maxRadius = min(width, height) / 2f - dp(4)
            val radius = maxRadius * (MIN_RADIUS_FRACTION + (1f - MIN_RADIUS_FRACTION) * scale)
            canvas.drawCircle(cx, cy, radius, fill)
            canvas.drawCircle(cx, cy, radius, ring)
            val baseline = cy - (captionPaint.descent() + captionPaint.ascent()) / 2f
            canvas.drawText(caption, cx, baseline, captionPaint)
        }
    }

    companion object {
        private const val OPAQUE = 0xFF000000.toInt()
        private const val RESTING_SCALE = 0.6f
        private const val MIN_RADIUS_FRACTION = 0.4f
        private const val STILL_REFRESH_MILLIS = 250L

        /** False when the user turned the system animations off (the animator duration scale is 0): then nothing moves. */
        fun animationsEnabled(context: Context): Boolean {
            val scale = try {
                android.provider.Settings.Global.getFloat(
                    context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
                )
            } catch (_: RuntimeException) {
                1f
            }
            return scale > 0f
        }
    }
}
