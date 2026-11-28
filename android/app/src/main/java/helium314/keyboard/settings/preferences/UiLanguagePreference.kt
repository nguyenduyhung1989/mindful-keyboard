// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.AppLanguage
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.dialogs.ListPickerDialog

/** Choice between Vietnamese (default) and English for the texts of the app. The settings screen reloads itself on change. */
@Composable
fun UiLanguagePreference() {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val prefs = LocalContext.current.prefs()
    val items = listOf(
        stringResource(R.string.ui_language_vietnamese) to AppLanguage.VIETNAMESE,
        stringResource(R.string.ui_language_english) to AppLanguage.ENGLISH,
    )
    val current = AppLanguage.code(prefs)
    val selected = items.first { it.second == current }
    val title = stringResource(R.string.ui_language_title)
    Preference(
        name = title,
        description = selected.first,
        onClick = { showDialog = true },
        icon = R.drawable.ic_settings_languages,
    )
    if (showDialog) {
        ListPickerDialog(
            onDismissRequest = { showDialog = false },
            items = items,
            onItemSelected = {
                if (it == selected) return@ListPickerDialog
                prefs.edit { putString(Settings.PREF_UI_LANGUAGE, it.second) }
            },
            selectedItem = selected,
            title = { Text(title) },
            getItemName = { it.first },
            onDefault = null,
        )
    }
}
