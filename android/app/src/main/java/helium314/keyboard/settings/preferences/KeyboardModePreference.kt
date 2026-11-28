// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.KeyboardMode
import helium314.keyboard.latin.settings.KeyboardModes
import helium314.keyboard.latin.settings.ModeAction
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.dialogs.ListPickerDialog

private fun KeyboardMode.nameId() = when (this) {
    KeyboardMode.NORMAL -> R.string.keyboard_mode_normal
    KeyboardMode.ONE_HANDED -> R.string.keyboard_mode_one_handed
    KeyboardMode.FLOATING -> R.string.keyboard_mode_floating
    KeyboardMode.TOP -> R.string.keyboard_mode_top
}

private fun KeyboardMode.hintId() = when (this) {
    KeyboardMode.NORMAL -> R.string.keyboard_mode_normal_hint
    KeyboardMode.ONE_HANDED -> R.string.keyboard_mode_one_handed_hint
    KeyboardMode.FLOATING -> R.string.keyboard_mode_floating_hint
    KeyboardMode.TOP -> R.string.keyboard_mode_top_hint
}

/** "Chế độ bàn phím": picks one of the 4 modes; it is stored in the same prefs the toolbar buttons use, so both stay in sync. */
@Composable
fun KeyboardModePreference(setting: Setting) {
    val ctx = LocalContext.current
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var mode by remember { mutableStateOf(KeyboardModes.readMode(ctx)) }
    Preference(
        name = setting.title,
        description = stringResource(mode.hintId()),
        onClick = {
            mode = KeyboardModes.readMode(ctx) // the toolbar buttons may have changed it since
            showDialog = true
        },
        value = { Text(stringResource(mode.nameId())) },
    )
    if (showDialog) {
        ListPickerDialog(
            onDismissRequest = { showDialog = false },
            items = KeyboardMode.entries,
            selectedItem = mode,
            title = { Text(setting.title) },
            getItemName = { stringResource(it.nameId()) },
            onItemSelected = {
                KeyboardModes.apply(ctx, ModeAction.Pick(it))
                mode = it
                KeyboardSwitcher.getInstance().setThemeNeedsReload()
            },
        )
    }
}
