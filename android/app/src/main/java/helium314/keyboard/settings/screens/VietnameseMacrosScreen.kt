// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.event.VietnameseMacro
import helium314.keyboard.event.VietnameseMacros
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.settings.preferences.SwitchPreference

/** The text shortcut ("gõ tắt") manager: on/off switch and the table of shortcut / phrase pairs. */
@Composable
fun VietnameseMacrosScreen(onClickBack: () -> Unit) {
    val prefs = LocalContext.current.prefs()
    var macros by remember {
        mutableStateOf(VietnameseMacros.decode(prefs.getString(Settings.PREF_VIETNAMESE_MACROS, Defaults.PREF_VIETNAMESE_MACROS)))
    }
    var selected: VietnameseMacro? by remember { mutableStateOf(null) }
    var adding by remember { mutableStateOf(false) }
    fun store(newMacros: List<VietnameseMacro>) {
        macros = newMacros
        prefs.edit { putString(Settings.PREF_VIETNAMESE_MACROS, VietnameseMacros.encode(newMacros)) }
    }

    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.vietnamese_macro_title)) },
        filteredItems = { term ->
            macros.filter { it.shortcut.contains(term, true) || it.phrase.contains(term, true) }
        },
        itemContent = { MacroRow(it) { selected = it } },
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SwitchPreference(
                    name = stringResource(R.string.vietnamese_macro_enable),
                    key = Settings.PREF_VIETNAMESE_USE_MACRO,
                    default = Defaults.PREF_VIETNAMESE_USE_MACRO,
                )
                if (macros.isEmpty()) {
                    Text(
                        stringResource(R.string.vietnamese_macro_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                } else {
                    macros.forEach { MacroRow(it) { selected = it } }
                }
                // keep the last row clear of the add button
                Column(Modifier.padding(bottom = 88.dp)) { }
            }
        }
    )
    if (adding || selected != null) {
        EditMacroDialog(
            macro = selected,
            macros = macros,
            onDismissRequest = { adding = false; selected = null },
            onSave = { store(VietnameseMacros.upsert(macros, selected, it)) },
            onDelete = { selected?.let { old -> store(VietnameseMacros.remove(macros, old)) } },
        )
    }
    ExtendedFloatingActionButton(
        onClick = { selected = null; adding = true },
        text = { Text(stringResource(R.string.vietnamese_macro_add)) },
        icon = { Icon(painter = painterResource(R.drawable.ic_edit), stringResource(R.string.vietnamese_macro_add)) },
        modifier = Modifier.wrapContentSize(Alignment.BottomEnd).padding(all = 12.dp)
            .then(Modifier.safeDrawingPadding())
    )
}

@Composable
private fun MacroRow(macro: VietnameseMacro, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 16.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(macro.shortcut, style = MaterialTheme.typography.bodyLarge)
            Text(macro.phrase, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.vietnamese_macro_edit_title))
    }
}

/** [macro] is null when adding a new shortcut. */
@Composable
private fun EditMacroDialog(
    macro: VietnameseMacro?,
    macros: List<VietnameseMacro>,
    onDismissRequest: () -> Unit,
    onSave: (VietnameseMacro) -> Unit,
    onDelete: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var shortcut by remember { mutableStateOf(macro?.shortcut ?: "") }
    var phrase by remember { mutableStateOf(macro?.phrase ?: "") }
    val shortcutValid = shortcut.isEmpty() || VietnameseMacros.isValidShortcut(shortcut)
    val shortcutTaken = VietnameseMacros.isTaken(macros, shortcut, macro)
    val canSave = VietnameseMacros.isValidShortcut(shortcut) && !shortcutTaken && VietnameseMacros.isValidPhrase(phrase)
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { onSave(VietnameseMacro(shortcut, phrase.trim())) },
        checkOk = { canSave },
        confirmButtonText = stringResource(R.string.save),
        neutralButtonText = if (macro == null) null else stringResource(R.string.delete),
        onNeutral = {
            onDelete()
            onDismissRequest()
        },
        title = {
            Text(stringResource(if (macro == null) R.string.vietnamese_macro_add_title else R.string.vietnamese_macro_edit_title))
        },
        content = {
            LaunchedEffect(macro) {
                if (macro == null) focusRequester.requestFocus()
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = shortcut,
                    onValueChange = { shortcut = it.trim() },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    singleLine = true,
                    isError = !shortcutValid || shortcutTaken,
                    label = { Text(stringResource(R.string.vietnamese_macro_shortcut)) },
                    supportingText = {
                        Text(
                            when {
                                !shortcutValid -> stringResource(R.string.vietnamese_macro_error_invalid)
                                shortcutTaken -> stringResource(R.string.vietnamese_macro_error_taken)
                                else -> stringResource(R.string.vietnamese_macro_shortcut_hint)
                            }
                        )
                    },
                )
                TextField(
                    value = phrase,
                    onValueChange = { if (it.length <= VietnameseMacros.MAX_PHRASE_LENGTH) phrase = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.vietnamese_macro_phrase)) },
                    supportingText = { Text(stringResource(R.string.vietnamese_macro_phrase_hint)) },
                )
            }
        }
    )
}
