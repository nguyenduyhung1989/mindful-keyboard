// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.notes.NOTE_TEXT_ON_COLOR
import helium314.keyboard.latin.settings.Settings

/** One entry of the notes or text shortcut tab: [text] is what gets inserted, [label] is shown in front of it. */
data class PanelItem(val text: String, val label: String? = null, val color: Int? = null) {
    val shown get() = if (label == null) text else "$label  →  $text"
}

/** Lists text entries that are inserted with one tap, using the same entry layout as the clipboard history. */
class PanelTextAdapter(
    private val clipboardLayoutParams: ClipboardLayoutParams,
    private val onPress: () -> Unit,
    private val onInsert: (String) -> Unit,
) : RecyclerView.Adapter<PanelTextAdapter.ViewHolder>() {

    var itemBackgroundId = 0
    var itemTypeFace: Typeface? = null
    var itemTextColor = 0
    var itemTextSize = 0f

    var items: List<PanelItem> = emptyList()
        @SuppressLint("NotifyDataSetChanged") // the whole list is replaced when a tab is shown
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.clipboard_entry_key, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.setContent(items[position])

    override fun getItemCount() = items.size

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view), View.OnClickListener, View.OnTouchListener {
        private val contentTextView: TextView = view.findViewById(R.id.clipboard_entry_text_content)

        init {
            view.apply {
                setOnClickListener(this@ViewHolder)
                setOnTouchListener(this@ViewHolder)
                isHapticFeedbackEnabled = false
            }
            view.findViewById<View>(R.id.clipboard_entry_pinned_icon).visibility = View.GONE
            contentTextView.apply {
                typeface = itemTypeFace
                setTextSize(TypedValue.COMPLEX_UNIT_PX, itemTextSize)
            }
            clipboardLayoutParams.setItemProperties(view)
        }

        fun setContent(item: PanelItem) {
            itemView.tag = item.text
            contentTextView.text = item.shown.take(1000) // truncate displayed text for performance reasons
            val color = item.color
            if (color == null) {
                itemView.setBackgroundResource(itemBackgroundId)
                Settings.getValues().mColors.setBackground(itemView, ColorType.KEY_BACKGROUND)
                contentTextView.setTextColor(itemTextColor)
            } else {
                // colored cards keep dark text, so they stay readable in every keyboard theme
                itemView.setBackgroundResource(itemBackgroundId)
                itemView.background?.mutate()?.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP)
                contentTextView.setTextColor(NOTE_TEXT_ON_COLOR)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onPress()
            return false
        }

        override fun onClick(view: View) {
            onInsert(view.tag as String)
        }
    }
}
