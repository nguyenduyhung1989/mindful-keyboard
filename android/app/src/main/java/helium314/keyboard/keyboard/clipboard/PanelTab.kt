// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode

/** The tabs of the panel that is built on the clipboard view: notes, clipboard history and text shortcuts. */
enum class PanelTab { NOTES, CLIPBOARD, SHORTCUTS }

/** What a key that opens the panel has to do right now. */
enum class PanelAction { OPEN, SWITCH, CLOSE }

data class PanelDecision(val action: PanelAction, val tab: PanelTab)

/** Which tab the panel shows. Only one panel exists, so this is global; it is read when the panel is opened. */
object PanelState {
    @JvmStatic var tab = PanelTab.CLIPBOARD
}

object PanelTabs {
    /**
     * What pressing the key with [code] does when the panel is [panelOpen] and shows [current]; null if [code] is not a panel key.
     * - The clipboard key opens the panel on the clipboard tab, and closes it from any tab. The same code is used by
     *   the "close" key in the panel strip, which must always close.
     * - The notes key opens the panel on the notes tab, switches to the notes tab if another tab is shown, and
     *   closes the panel if the notes tab is already shown.
     */
    fun resolve(code: Int, panelOpen: Boolean, current: PanelTab): PanelDecision? = when (code) {
        KeyCode.CLIPBOARD ->
            if (panelOpen) PanelDecision(PanelAction.CLOSE, current) else PanelDecision(PanelAction.OPEN, PanelTab.CLIPBOARD)
        KeyCode.NOTES_PANEL -> when {
            !panelOpen -> PanelDecision(PanelAction.OPEN, PanelTab.NOTES)
            current == PanelTab.NOTES -> PanelDecision(PanelAction.CLOSE, current)
            else -> PanelDecision(PanelAction.SWITCH, PanelTab.NOTES)
        }
        else -> null
    }
}
