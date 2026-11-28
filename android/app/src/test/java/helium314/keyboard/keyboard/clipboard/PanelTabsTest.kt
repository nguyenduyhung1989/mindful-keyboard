// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which tab a toolbar key opens, and whether pressing it again switches tabs or closes the panel. */
class PanelTabsTest {
    private fun resolve(code: Int, open: Boolean, current: PanelTab) = PanelTabs.resolve(code, open, current)

    @Test fun notesKeyOpensTheClosedPanelOnTheNotesTab() {
        assertEquals(PanelDecision(PanelAction.OPEN, PanelTab.NOTES), resolve(KeyCode.NOTES_PANEL, false, PanelTab.CLIPBOARD))
    }

    @Test fun notesKeySwitchesToNotesWhenAnotherTabIsShown() {
        assertEquals(PanelDecision(PanelAction.SWITCH, PanelTab.NOTES), resolve(KeyCode.NOTES_PANEL, true, PanelTab.CLIPBOARD))
        assertEquals(PanelDecision(PanelAction.SWITCH, PanelTab.NOTES), resolve(KeyCode.NOTES_PANEL, true, PanelTab.SHORTCUTS))
    }

    @Test fun notesKeyClosesThePanelWhenNotesAreShown() {
        assertEquals(PanelAction.CLOSE, resolve(KeyCode.NOTES_PANEL, true, PanelTab.NOTES)?.action)
    }

    @Test fun clipboardKeyOpensTheClosedPanelOnTheClipboardTab() {
        assertEquals(PanelDecision(PanelAction.OPEN, PanelTab.CLIPBOARD), resolve(KeyCode.CLIPBOARD, false, PanelTab.NOTES))
    }

    @Test fun clipboardKeyClosesThePanelFromEveryTab() {
        // the close key of the panel strip sends the clipboard code, it must close whatever tab is shown
        for (tab in PanelTab.entries)
            assertEquals(PanelAction.CLOSE, resolve(KeyCode.CLIPBOARD, true, tab)?.action)
    }

    @Test fun themeKeyOpensTheThemeGrid() {
        assertEquals(PanelDecision(PanelAction.OPEN, PanelTab.THEMES), resolve(KeyCode.THEME_PANEL, false, PanelTab.CLIPBOARD))
    }

    @Test fun themeKeySwitchesFromAnotherTabAndClosesFromTheGrid() {
        assertEquals(PanelDecision(PanelAction.SWITCH, PanelTab.THEMES), resolve(KeyCode.THEME_PANEL, true, PanelTab.NOTES))
        assertEquals(PanelAction.CLOSE, resolve(KeyCode.THEME_PANEL, true, PanelTab.THEMES)?.action)
    }

    @Test fun notesKeySwitchesAwayFromTheThemeGrid() {
        assertEquals(PanelDecision(PanelAction.SWITCH, PanelTab.NOTES), resolve(KeyCode.NOTES_PANEL, true, PanelTab.THEMES))
        assertEquals(PanelAction.CLOSE, resolve(KeyCode.CLIPBOARD, true, PanelTab.THEMES)?.action)
    }

    @Test fun otherKeysAreNotPanelKeys() {
        assertNull(resolve(KeyCode.EMOJI, false, PanelTab.NOTES))
        assertNull(resolve('a'.code, true, PanelTab.NOTES))
    }

    @Test fun theThemeGridIsTheFourthPanelAfterTheThreeTabs() {
        assertEquals(listOf(PanelTab.NOTES, PanelTab.CLIPBOARD, PanelTab.SHORTCUTS, PanelTab.THEMES), PanelTab.entries)
    }
}
