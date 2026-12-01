// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The bottom bar: three top screens show it, every sub-screen hides it. */
class SettingsTabsTest {
    @Test fun threeTabsInOrderThemesMindfulnessSettings() {
        assertEquals(
            listOf(SettingsDestination.MyThemes, SettingsDestination.Mindfulness, SettingsDestination.Settings),
            SettingsTabs.routes
        )
    }

    @Test fun theTopScreensShowTheBar() {
        SettingsTabs.routes.forEach { assertTrue(SettingsTabs.showsBottomBar(it), it) }
    }

    @Test fun everySubScreenHidesTheBar() {
        val subScreens = listOf(
            SettingsDestination.About, SettingsDestination.TryKeyboard, SettingsDestination.TextCorrection,
            SettingsDestination.Preferences, SettingsDestination.VietnameseMacros, SettingsDestination.SyncLearnedWords,
            SettingsDestination.MoodJournal, SettingsDestination.Notes, SettingsDestination.QuickSearch, SettingsDestination.ThemeCreator,
            SettingsDestination.ThemeCreatorEdit + "{id}", SettingsDestination.NotesAdd, SettingsDestination.Toolbar,
            SettingsDestination.GestureTyping, SettingsDestination.DataGathering, SettingsDestination.DataReview,
            SettingsDestination.Advanced, SettingsDestination.Debug, SettingsDestination.Appearance,
            SettingsDestination.Colors + "{theme}", SettingsDestination.ColorsNight + "{theme}",
            SettingsDestination.PersonalDictionaries, SettingsDestination.PersonalDictionary + "{locale}",
            SettingsDestination.Languages, SettingsDestination.Subtype + "{subtype}", SettingsDestination.Layouts,
            SettingsDestination.Dictionaries,
        )
        subScreens.forEach { assertFalse(SettingsTabs.showsBottomBar(it), it) }
    }

    @Test fun noRouteMeansNoBar() {
        assertFalse(SettingsTabs.showsBottomBar(null))
    }

    @Test fun theBarHidesWhileTheKeyboardIsOpen() {
        assertFalse(SettingsTabs.showsBottomBar(SettingsDestination.Settings, imeVisible = true))
    }

    @Test fun onlyTheThreeRoutesAreTabs() {
        assertTrue(SettingsTabs.isTab(SettingsDestination.Mindfulness))
        assertFalse(SettingsTabs.isTab(SettingsDestination.MoodJournal))
        assertFalse(SettingsTabs.isTab(null))
    }
}
