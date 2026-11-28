// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.KeyboardMode
import helium314.keyboard.latin.settings.KeyboardModes
import helium314.keyboard.latin.settings.ModeAction
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.FoldableUtils
import helium314.keyboard.latin.utils.prefs

/**
 * "Trên cao" keyboard mode: the whole keyboard is lifted by an empty band below it (inside the keyboard window, in the
 * keyboard's own background colour). A "..." button in the band opens a small menu to set the height or go back to normal.
 */
class TopModeController(inputView: View) {
    private val context = inputView.context
    private val band: View = inputView.findViewById(R.id.top_mode_band)
    private val moreButton: ImageButton = inputView.findViewById(R.id.top_mode_more)
    private val menu: View = inputView.findViewById(R.id.top_mode_menu)
    private val adjust: TextView = inputView.findViewById(R.id.top_mode_adjust)
    private val backToNormal: TextView = inputView.findViewById(R.id.top_mode_back_to_normal)
    private val sliderRow: View = inputView.findViewById(R.id.top_mode_slider_row)
    private val seek: SeekBar = inputView.findViewById(R.id.top_mode_seek)
    private val done: TextView = inputView.findViewById(R.id.top_mode_done)
    private val density get() = context.resources.displayMetrics.density
    private val screenHeightDp get() = context.resources.configuration.screenHeightDp
    private val landscape get() = KeyboardModes.isLandscape(context)
    private val folded get() = FoldableUtils.isFolded
    private val minDp = KeyboardModes.TOP_HEIGHT_MIN_DP
    private var heightDp = Defaults.PREF_TOP_MODE_HEIGHT_DP
    /** The keyboard window reaches behind the system navigation bar, so the band must be that much taller to stay clear of it. */
    private var navBarPx = 0

    /** Height in pixels the band currently takes (0 when the mode is off). */
    val bandHeight get() = if (band.isShown) band.height else 0

    init {
        ViewCompat.setOnApplyWindowInsetsListener(band) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            if (nav != navBarPx) {
                navBarPx = nav
                if (band.isVisible) setBandHeightDp(heightDp)
            }
            insets
        }
        moreButton.setOnClickListener { if (menu.isVisible) closeMenu() else openMenu() }
        adjust.setOnClickListener {
            adjust.visibility = View.GONE
            backToNormal.visibility = View.GONE
            sliderRow.visibility = View.VISIBLE
        }
        backToNormal.setOnClickListener {
            closeMenu()
            KeyboardModes.apply(context, landscape, folded, ModeAction.Pick(KeyboardMode.NORMAL))
            KeyboardSwitcher.getInstance().reloadKeyboard()
        }
        done.setOnClickListener { closeMenu() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) setBandHeightDp(minDp + progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {
                // remembered only when the finger lifts: every pref write reloads all settings
                KeyboardModes.writeTopHeightDp(context.prefs(), landscape, folded, minDp + seekBar.progress, screenHeightDp)
            }
        })
    }

    /** Shows or hides the band, with the remembered height, for the given settings. */
    fun update(sv: SettingsValues) {
        if (!sv.mTopModeEnabled) {
            closeMenu()
            band.visibility = View.GONE
            return
        }
        setBandHeightDp(sv.mTopModeHeightDp)
        band.visibility = View.VISIBLE
        applyColors()
    }

    private fun setBandHeightDp(heightDp: Int) {
        val dp = KeyboardModes.clampTopHeightDp(heightDp, screenHeightDp)
        this.heightDp = dp
        val px = (dp * density).toInt()
        band.layoutParams = band.layoutParams.apply { height = px + navBarPx }
        moreButton.layoutParams = (moreButton.layoutParams as FrameLayout.LayoutParams).apply { height = px }
        (menu.layoutParams as FrameLayout.LayoutParams).bottomMargin = px + navBarPx
        menu.requestLayout()
    }

    private fun openMenu() {
        val max = KeyboardModes.maxTopHeightDp(screenHeightDp)
        seek.max = max - minDp
        seek.progress = KeyboardModes.readTopHeightDp(context.prefs(), landscape, folded, screenHeightDp) - minDp
        adjust.visibility = View.VISIBLE
        backToNormal.visibility = View.VISIBLE
        sliderRow.visibility = View.GONE
        menu.visibility = View.VISIBLE
        menu.bringToFront()
    }

    private fun closeMenu() {
        menu.visibility = View.GONE
        sliderRow.visibility = View.GONE
        adjust.visibility = View.VISIBLE
        backToNormal.visibility = View.VISIBLE
    }

    private fun applyColors() {
        val colors = Settings.getValues().mColors
        colors.setColor(moreButton, ColorType.ONE_HANDED_MODE_BUTTON)
        val text = colors.get(ColorType.KEY_TEXT)
        menu.background = GradientDrawable().apply {
            cornerRadius = 16 * density
            setColor(colors.get(ColorType.MAIN_BACKGROUND))
            setStroke((1.5f * density).toInt(), ColorUtils.setAlphaComponent(text, 110))
        }
        listOf(adjust, backToNormal, done).forEach { it.setTextColor(text) }
        val accent = ColorStateList.valueOf(text)
        seek.progressTintList = accent
        seek.thumbTintList = accent
    }
}
