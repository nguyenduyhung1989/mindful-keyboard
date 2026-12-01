// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.android.EverythingBridgeConfig
import helium314.keyboard.latin.search.android.MindfulSearchEngine
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import kotlinx.coroutines.launch

@Composable
internal fun EverythingBridgeConfigDialog(
    engine: MindfulSearchEngine,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { EverythingBridgeConfig.load(context) }

    var enabled by remember { mutableStateOf(initial.enabled) }
    var url by remember { mutableStateOf(initial.url) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    ThreeButtonAlertDialog(
        onDismissRequest = onDismiss,
        onConfirmed = {
            EverythingBridgeConfig.save(
                context,
                EverythingBridgeConfig(enabled, url.trim(), username.trim(), password),
            )
            onSaved()
        },
        scrollContent = true,
        confirmButtonText = stringResource(R.string.save),
        title = { Text(stringResource(R.string.quick_search_pc_config_title)) },
        content = {
            EverythingBridgeConfigFields(
                enabled = enabled,
                url = url,
                username = username,
                password = password,
                testing = testing,
                testResult = testResult,
                onEnabledChange = { enabled = it },
                onUrlChange = { url = it; testResult = null },
                onUserChange = { username = it; testResult = null },
                onPassChange = { password = it; testResult = null },
                onTestClick = {
                    testing = true
                    testResult = null
                    val draft = EverythingBridgeConfig(true, url.trim(), username.trim(), password)
                    scope.launch {
                        testResult = engine.testEverythingConnection(draft)
                        testing = false
                    }
                },
            )
        },
    )
}

@Composable
private fun EverythingBridgeConfigFields(
    enabled: Boolean,
    url: String,
    username: String,
    password: String,
    testing: Boolean,
    testResult: Pair<Boolean, String>?,
    onEnabledChange: (Boolean) -> Unit,
    onUrlChange: (String) -> Unit,
    onUserChange: (String) -> Unit,
    onPassChange: (String) -> Unit,
    onTestClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.quick_search_pc_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.quick_search_pc_enable),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
        OutlinedTextField(
            value = url, onValueChange = onUrlChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.quick_search_pc_url_label)) },
            placeholder = { Text(stringResource(R.string.quick_search_pc_url_hint)) },
        )
        OutlinedTextField(
            value = username, onValueChange = onUserChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.quick_search_pc_user_label)) },
        )
        OutlinedTextField(
            value = password, onValueChange = onPassChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            label = { Text(stringResource(R.string.quick_search_pc_pass_label)) },
        )
        OutlinedButton(enabled = !testing, onClick = onTestClick, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (testing) R.string.quick_search_pc_testing else R.string.quick_search_pc_test))
        }
        testResult?.let { (ok, message) ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}
