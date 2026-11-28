// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.latin.notes

/** Dark text that stays readable on every colored card, whatever the keyboard or app theme is. */
const val NOTE_TEXT_ON_COLOR = 0xFF1C1B1F.toInt()

/** The card color of a note, or null for white, which follows the theme's own surface color. */
val NoteColor.cardColor: Int?
    get() = when (this) {
        NoteColor.WHITE -> null
        NoteColor.YELLOW -> 0xFFFFD580.toInt()
        NoteColor.GREEN -> 0xFF95D57B.toInt()
        NoteColor.RED -> 0xFFE87070.toInt()
    }
