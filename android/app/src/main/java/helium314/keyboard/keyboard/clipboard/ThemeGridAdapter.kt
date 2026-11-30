// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.graphics.Outline
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import helium314.keyboard.keyboard.theme.ThemeChoice
import helium314.keyboard.keyboard.theme.ThemePreviewDrawable
import helium314.keyboard.latin.R

/** The tiles of the theme grid on the keyboard: a preview, a star for favourites and the name of each theme. */
class ThemeGridAdapter(
    private val onPick: (ThemeChoice) -> Unit,
    private val onToggleFavorite: (ThemeChoice) -> Unit,
) : RecyclerView.Adapter<ThemeGridAdapter.ViewHolder>() {

    var tileHeight = 0
    var nameColor = 0
    var nameSize = 0f
    var nameTypeface: Typeface? = null
    var ringColor = 0

    private var choices: List<ThemeChoice> = emptyList()
    private var favorites: Set<String> = emptySet()
    private var selectedId: String? = null

    @SuppressLint("NotifyDataSetChanged") // the whole grid is redrawn when the order or the chosen theme changes
    fun submit(choices: List<ThemeChoice>, favorites: Collection<String>, selectedId: String?) {
        this.choices = choices
        this.favorites = favorites.toSet()
        this.selectedId = selectedId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.theme_grid_item, parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(choices[position])

    override fun getItemCount() = choices.size

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tile: View = view.findViewById(R.id.theme_tile)
        private val preview: ImageView = view.findViewById(R.id.theme_preview)
        private val ring: View = view.findViewById(R.id.theme_ring)
        private val check: View = view.findViewById(R.id.theme_check)
        private val star: ImageView = view.findViewById(R.id.theme_star)
        private val name: TextView = view.findViewById(R.id.theme_name)

        fun bind(choice: ThemeChoice) {
            val context = itemView.context
            val density = context.resources.displayMetrics.density
            val themeName = choice.displayName(context)
            tile.layoutParams.height = tileHeight
            tile.clipToOutline = true
            tile.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, 4 * density)
            }
            // MindfulKey: small pictures on the keyboard
            preview.setImageDrawable(ThemePreviewDrawable.forChoice(context, choice, small = true))
            val selected = choice.id == selectedId
            ring.visibility = if (selected) View.VISIBLE else View.GONE
            check.visibility = if (selected) View.VISIBLE else View.GONE
            ring.background = GradientDrawable().apply {
                setStroke((3 * density).toInt(), ringColor)
                cornerRadius = 4 * density
            }
            val favorite = choice.id in favorites
            star.setImageResource(if (favorite) R.drawable.ic_theme_star_on else R.drawable.ic_theme_star_off)
            star.contentDescription = context.getString(
                if (favorite) R.string.theme_favorite_remove else R.string.theme_favorite_add, themeName)
            star.setOnClickListener { onToggleFavorite(choice) }
            name.text = themeName
            name.setTextColor(nameColor)
            name.typeface = nameTypeface
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, nameSize)
            tile.contentDescription = themeName
            itemView.isSelected = selected
            itemView.setOnClickListener { onPick(choice) }
        }
    }
}
