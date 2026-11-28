// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsReset
import helium314.keyboard.settings.dialogs.ConfirmationDialog

/** "Thiết lập lại cài đặt": asks first, and deletes the user's own data only if the extra box is ticked. */
@Composable
fun ResetSettingsPreference(name: String = stringResource(R.string.mk_reset_title), description: String? = stringResource(R.string.mk_reset_summary)) {
    val ctx = LocalContext.current
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var deleteData by rememberSaveable { mutableStateOf(false) }
    Preference(
        name = name,
        description = description,
        onClick = { deleteData = false; showDialog = true },
        icon = R.drawable.ic_settings_default,
    )
    if (showDialog)
        ConfirmationDialog(
            onDismissRequest = { showDialog = false },
            onConfirmed = {
                SettingsReset.resetAll(ctx, deleteData)
                (ctx.getActivity() as? SettingsActivity)?.prefChanged()
                Toast.makeText(ctx, R.string.mk_reset_done, Toast.LENGTH_LONG).show()
            },
            title = { Text(stringResource(R.string.mk_reset_question)) },
            confirmButtonText = stringResource(R.string.mk_reset_yes),
            cancelButtonText = stringResource(R.string.mk_reset_no),
            content = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.mk_reset_changes))
                    Text(stringResource(R.string.mk_reset_kept))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { deleteData = !deleteData },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = deleteData, onCheckedChange = { deleteData = it })
                        Text(stringResource(R.string.mk_reset_check), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(stringResource(R.string.mk_reset_check_list))
                }
            },
        )
}
