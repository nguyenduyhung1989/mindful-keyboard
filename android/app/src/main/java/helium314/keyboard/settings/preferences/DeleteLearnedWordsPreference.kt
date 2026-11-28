// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.latin.R
import helium314.keyboard.settings.SettingsReset
import helium314.keyboard.settings.dialogs.ConfirmationDialog

/** "Gợi ý từ cá nhân" with a red "Xoá" on the right: after asking, forgets all the words the keyboard learned. */
@Composable
fun DeleteLearnedWordsPreference() {
    val ctx = LocalContext.current
    var showDialog by rememberSaveable { mutableStateOf(false) }
    Preference(
        name = stringResource(R.string.delete_learned_words_title),
        description = stringResource(R.string.delete_learned_words_summary),
        onClick = { showDialog = true },
    ) {
        Text(stringResource(R.string.delete_learned_words_action), color = MaterialTheme.colorScheme.error)
    }
    if (showDialog)
        ConfirmationDialog(
            onDismissRequest = { showDialog = false },
            onConfirmed = {
                SettingsReset.deleteLearnedWords(ctx)
                Toast.makeText(ctx, R.string.delete_learned_words_done, Toast.LENGTH_LONG).show()
            },
            title = { Text(stringResource(R.string.delete_learned_words_question)) },
            confirmButtonText = stringResource(R.string.delete_learned_words_yes),
            cancelButtonText = stringResource(R.string.delete_learned_words_no),
            content = { Text(stringResource(R.string.delete_learned_words_message)) },
        )
}
