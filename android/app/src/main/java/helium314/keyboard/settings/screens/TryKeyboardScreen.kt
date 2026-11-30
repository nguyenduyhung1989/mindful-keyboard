// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.TypingStyle
import kotlinx.coroutines.delay

/** The screen opened by the keyboard icon of the settings: greeting, the typing choices and a field to try them in. */
@Composable
fun TryKeyboardScreen(onClickBack: () -> Unit) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.mk_try_title)) },
        filteredItems = { emptyList<Unit>() },
        itemContent = { },
        icon = { }, // nothing to search here
        compactTitle = true, // MindfulKey: these screens need all the room, so the title bar stays small
        content = {
            TryKeyboardContent(Modifier.verticalScroll(rememberScrollState()).imePadding(), offerPicker = true)
        }
    )
}

/**
 * Greeting, "Telex / VNI", "w = ư" and a field to type in. The choices are the same settings as in the typing settings.
 * With [offerPicker] it says so, with a button for the system keyboard picker, when MindfulKey is not the keyboard in use.
 */
@Composable
fun TryKeyboardContent(modifier: Modifier = Modifier, offerPicker: Boolean = false) {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val appName = stringResource(R.string.english_ime_name)
    var inputType by remember { mutableIntStateOf(prefs.getInt(Settings.PREF_VIETNAMESE_INPUT_TYPE, Defaults.PREF_VIETNAMESE_INPUT_TYPE)) }
    fun choose(value: Int) {
        if (value == inputType) return
        inputType = value
        prefs.edit { putInt(Settings.PREF_VIETNAMESE_INPUT_TYPE, value) }
        KeyboardSwitcher.getInstance().setThemeNeedsReload() // VNI marks on the number keys
    }
    var text by rememberSaveable { mutableStateOf("") }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.mk_try_greeting, appName), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.mk_try_intro), style = MaterialTheme.typography.bodyLarge)
        if (offerPicker) PickerHint(appName)
        Text(stringResource(R.string.mk_try_method), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MethodButton(stringResource(R.string.mk_try_telex), TypingStyle.isTelex(inputType), Modifier.weight(1f)) {
                choose(TypingStyle.withTelex(inputType))
            }
            MethodButton(stringResource(R.string.mk_try_vni), TypingStyle.isVni(inputType), Modifier.weight(1f)) {
                choose(TypingStyle.withVni())
            }
        }
        Text(
            stringResource(if (TypingStyle.isVni(inputType)) R.string.mk_try_example_vni else R.string.mk_try_example_telex),
            style = MaterialTheme.typography.bodyLarge
        )
        val telex = TypingStyle.isTelex(inputType)
        val wMakesU = TypingStyle.wMakesU(inputType)
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(enabled = telex) { choose(TypingStyle.withWMakesU(inputType, !wMakesU)) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mk_try_w), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(when {
                        !telex -> R.string.mk_try_w_vni
                        wMakesU -> R.string.mk_try_w_on
                        else -> R.string.mk_try_w_off
                    }),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            Switch(checked = wMakesU, enabled = telex, onCheckedChange = { choose(TypingStyle.withWMakesU(inputType, it)) })
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            label = { Text(stringResource(R.string.mk_try_field)) },
            textStyle = MaterialTheme.typography.titleLarge,
            minLines = 3,
        )
    }
}

@Composable
private fun MethodButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val mod = modifier.heightIn(min = 56.dp)
    if (selected) Button(onClick, mod) { Text("✓ $label", style = MaterialTheme.typography.titleMedium) }
    else OutlinedButton(onClick, mod) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun PickerHint(appName: String) {
    val ctx = LocalContext.current
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    var current by remember { mutableStateOf(UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            current = UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm)
        }
    }
    if (current) return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.mk_try_not_current, appName), style = MaterialTheme.typography.bodyLarge)
            Button(imm::showInputMethodPicker, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.mk_try_pick, appName), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
