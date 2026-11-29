// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.MindfulSettings
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.NextScreenIcon
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ListPickerDialog
import helium314.keyboard.settings.preferences.Preference

/** "Chánh niệm": the switches of the mindfulness layer, and the way to the mood journal. */
@Composable
fun MindfulnessScreen(onClickBack: () -> Unit, onClickJournal: () -> Unit) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.mindful_title)) },
        filteredItems = { emptyList<Unit>() },
        itemContent = { },
        icon = { }, // nothing to search here
        content = { MindfulnessContent(onClickJournal, Modifier.verticalScroll(rememberScrollState())) },
    )
}

@Composable
private fun MindfulnessContent(onClickJournal: () -> Unit, modifier: Modifier = Modifier) {
    val prefs = LocalContext.current.prefs()
    var settings by remember { mutableStateOf(MindfulSettings.from(prefs)) }
    var showHoursDialog by rememberSaveable { mutableStateOf(false) }
    val on = settings.enabled // the rows under the master switch rest when it is off

    fun change(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
        settings = MindfulSettings.from(prefs)
    }

    Column(modifier.fillMaxWidth()) {
        SwitchRow(
            title = stringResource(R.string.mindful_master_title),
            summary = stringResource(R.string.mindful_master_summary),
            checked = settings.enabled,
            enabled = true,
        ) { change(Settings.PREF_MINDFUL_ENABLED, it) }
        SwitchRow(
            title = stringResource(R.string.mindful_nudges_title),
            summary = stringResource(R.string.mindful_nudges_summary),
            checked = settings.nudges,
            enabled = on,
        ) { change(Settings.PREF_MINDFUL_NUDGES, it) }
        SwitchRow(
            title = stringResource(R.string.mindful_send_pause_title),
            summary = stringResource(R.string.mindful_send_pause_summary),
            checked = settings.sendPause,
            enabled = on,
        ) { change(Settings.PREF_MINDFUL_SEND_PAUSE, it) }
        Preference(
            name = stringResource(R.string.mindful_check_in_title),
            description = stringResource(R.string.mindful_check_in_summary),
            onClick = { if (on) showHoursDialog = true },
            modifier = Modifier.alpha(if (on) 1f else DISABLED_ALPHA),
            value = { Text(stringResource(checkInHoursName(settings.checkInHours)), style = MaterialTheme.typography.bodyLarge) },
        )
        Text(
            stringResource(R.string.mindful_check_in_night_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp).alpha(if (on) 1f else DISABLED_ALPHA),
        )
        SwitchRow(
            title = stringResource(R.string.mindful_journal_switch_title),
            summary = stringResource(R.string.mindful_journal_switch_summary),
            checked = settings.journal,
            enabled = on,
        ) { change(Settings.PREF_MINDFUL_JOURNAL, it) }
        // always open: looking at the journal, or deleting it, must not depend on the switch
        Preference(
            name = stringResource(R.string.mindful_journal_row_title),
            description = stringResource(R.string.mindful_journal_row_summary),
            onClick = onClickJournal,
        ) { NextScreenIcon() }
        Text(
            stringResource(R.string.mindful_privacy),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 20.dp),
        )
    }

    if (showHoursDialog) {
        ListPickerDialog(
            onDismissRequest = { showHoursDialog = false },
            items = MindfulSettings.CHECK_IN_HOURS_CHOICES,
            selectedItem = settings.checkInHours,
            title = { Text(stringResource(R.string.mindful_check_in_title)) },
            getItemName = { stringResource(checkInHoursName(it)) },
            onItemSelected = {
                prefs.edit { putInt(Settings.PREF_MINDFUL_CHECK_IN_HOURS, it) }
                settings = MindfulSettings.from(prefs)
            },
        )
    }
}

private const val DISABLED_ALPHA = 0.4f

private fun checkInHoursName(hours: Int): Int = when (hours) {
    0 -> R.string.mindful_check_in_off
    2 -> R.string.mindful_check_in_2h
    24 -> R.string.mindful_check_in_24h
    else -> R.string.mindful_check_in_4h
}

/** A settings row with a big switch; when [enabled] is false it is dimmed and does nothing. */
@Composable
private fun SwitchRow(title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Preference(
        name = title,
        description = summary,
        onClick = { if (enabled) onChange(!checked) },
        modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
    ) {
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}
