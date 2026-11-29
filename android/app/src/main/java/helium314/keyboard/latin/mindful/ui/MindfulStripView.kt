// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.mindful.CheckInAnswer
import helium314.keyboard.latin.mindful.labelRes
import helium314.keyboard.latin.settings.Settings

/**
 * The one-line messages of the mindfulness layer, drawn over the whole suggestion strip (same size, so the keys never move).
 * It sits on top of the strip's normal content instead of replacing it: the suggestions keep updating underneath while the user types,
 * and come back by themselves when this view is hidden. Gone (and out of the way of touches) until a message is shown.
 * No sound and no vibration on any tap.
 */
class MindfulStripView(context: Context) : LinearLayout(context) {
    private val colors = Settings.getValues().mColors
    private val textColor = colors.get(ColorType.KEY_TEXT)
    private val density = resources.displayMetrics.density

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = GONE
        isClickable = true // keeps touches on the empty parts from reaching the strip below
        quiet(this)
        setBackgroundColor(colors.get(ColorType.STRIP_BACKGROUND) or OPAQUE)
        setPadding(dp(6), 0, 0, 0)
    }

    /** The nudge: a leaf, [sentence] (tap = [onTap]) and an "×" ([onClose]). */
    fun showNudge(sentence: CharSequence, onTap: () -> Unit, onClose: () -> Unit) {
        begin()
        val area = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(6), 0)
            background = chip(dp(18), 24, 70)
            isClickable = true
            contentDescription = sentence
            setOnClickListener { onTap() }
            quiet(this)
        }
        area.addView(leaf(dp(22)))
        area.addView(label(sentence, minSp = 11, maxSp = 17, bold = false).apply { setPadding(dp(8), 0, 0, 0) },
            LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(area, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(0, dp(2), dp(2), dp(2)) })
        addView(closeButton(onClose))
        finish()
    }

    /** A plain message with a leaf: the send warning, the thank-you. */
    fun showText(text: CharSequence, withLeaf: Boolean) {
        begin()
        val area = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(10), 0)
        }
        if (withLeaf) area.addView(leaf(dp(22)))
        area.addView(label(text, minSp = 11, maxSp = 17, bold = false).apply { setPadding(if (withLeaf) dp(8) else 0, 0, 0, 0) },
            LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        addView(area, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        finish()
    }

    /** The check-in question: [question], one button per answer (emoji over a short label), and an "×" ([onClose]). */
    fun showCheckIn(question: CharSequence, onAnswer: (CheckInAnswer) -> Unit, onClose: () -> Unit) {
        begin()
        addView(label(question, minSp = 10, maxSp = 15, bold = true).apply { setPadding(dp(4), 0, dp(4), 0) },
            LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.2f))
        for (answer in CheckInAnswer.values()) {
            val name = context.getString(answer.labelRes())
            val button = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                background = chip(dp(10), 24, 70)
                isClickable = true
                contentDescription = name
                setOnClickListener { onAnswer(answer) }
                quiet(this)
            }
            button.addView(TextView(context).apply {
                text = answer.emoji
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                includeFontPadding = false
                gravity = Gravity.CENTER
            }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            button.addView(TextView(context).apply {
                text = name
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                includeFontPadding = false
                maxLines = 1
                gravity = Gravity.CENTER
            }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(button, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        }
        addView(closeButton(onClose))
        finish()
    }

    /** Hides the message; the strip below is visible again. */
    fun hide() {
        visibility = GONE
        removeAllViews()
    }

    // ---- pieces ----

    private fun begin() {
        removeAllViews()
    }

    private fun finish() {
        visibility = VISIBLE
    }

    private fun leaf(size: Int) = ImageView(context).apply {
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_mindful_leaf))
        setColorFilter(LEAF_GREEN)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LayoutParams(size, size)
    }

    private fun label(text: CharSequence, minSp: Int, maxSp: Int, bold: Boolean) = TextView(context).apply {
        this.text = text
        setTextColor(textColor)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        // fits the text into the fixed height of the strip: two lines of a smaller size or one line of a bigger one
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, minSp, maxSp, 1, TypedValue.COMPLEX_UNIT_SP)
    }

    private fun closeButton(onClose: () -> Unit) = TextView(context).apply {
        text = "×"
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        includeFontPadding = false
        gravity = Gravity.CENTER
        contentDescription = context.getString(R.string.mindful_nudge_close)
        isClickable = true
        setOnClickListener { onClose() }
        quiet(this)
        layoutParams = LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT)
    }

    /** A rounded chip in the text colour at [normalAlpha]/255 (pressed: [pressedAlpha]/255), so it fits every theme. */
    private fun chip(radius: Int, normalAlpha: Int, pressedAlpha: Int): StateListDrawable {
        fun shape(alpha: Int) = GradientDrawable().apply {
            cornerRadius = radius.toFloat()
            setColor(ColorUtils.setAlphaComponent(textColor, alpha))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(pressedAlpha))
            addState(intArrayOf(), shape(normalAlpha))
        }
    }

    private fun quiet(view: View) {
        view.isSoundEffectsEnabled = false
        view.isHapticFeedbackEnabled = false
    }

    private fun dp(value: Int) = (value * density + 0.5f).toInt()

    private companion object {
        const val OPAQUE = 0xFF000000.toInt()
        val LEAF_GREEN = Color.rgb(0x4C, 0xAF, 0x7D)
    }
}
