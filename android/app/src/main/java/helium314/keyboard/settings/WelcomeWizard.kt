// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.preferences.UiLanguagePreference
import helium314.keyboard.settings.screens.TryKeyboardContent
import kotlinx.coroutines.delay

/**
 * The first-run setup: a short welcome, "turn on", "choose", then trying the keyboard.
 * Every page has a "Tiếp" button that works whether or not the step is done; the rules are in [SetupFlow].
 * [close] leaves the setup for the settings, [finish] closes the app.
 */
@Composable
fun WelcomeWizard(
    close: () -> Unit,
    finish: () -> Unit
) {
    val ctx = LocalContext.current
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    fun readProgress() = SetupProgress(
        enabled = UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, imm),
        selected = UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm),
    )
    var page by rememberSaveable { mutableStateOf(SetupFlow.first) }
    var progress by remember { mutableStateOf(readProgress()) }
    // the system settings and the picker are other screens, so look at the system every moment instead of waiting for a result
    LaunchedEffect(Unit) {
        while (true) {
            delay(300)
            val new = readProgress()
            if (new != progress) {
                page = SetupFlow.afterChange(page, progress, new)
                progress = new
            }
        }
    }
    BackHandler(enabled = SetupFlow.previous(page) != null) { SetupFlow.previous(page)?.let { page = it } }

    val appName = stringResource(R.string.english_ime_name)
    fun goNext() { page = SetupFlow.next(page) ?: return }
    fun openKeyboardList() {
        ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT))
    }

    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (page == SetupPage.INTRO) {
                    Text(
                        stringResource(R.string.setup_welcome_title, appName),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(stringResource(R.string.mk_setup_intro_about, appName), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.mk_setup_intro_how), style = MaterialTheme.typography.titleMedium)
                    UiLanguagePreference() // the setup follows the phone's language; switch it here before going on
                    StepList(page, progress) { page = it }
                    BigButton(stringResource(R.string.mk_setup_start), primary = true, onClick = ::goNext)
                } else {
                    StepList(page, progress) { page = it }
                    when (page) {
                        SetupPage.ENABLE -> StepCard(
                            title = stringResource(R.string.mk_setup_enable_title, appName),
                            what = stringResource(R.string.mk_setup_enable_what, appName),
                            see = listOf(
                                stringResource(R.string.mk_setup_enable_see, appName),
                                stringResource(R.string.mk_setup_enable_warning, appName),
                            ),
                            doneText = stringResource(R.string.mk_setup_enable_done, appName).takeIf { progress.enabled },
                            missing = null,
                            actionText = stringResource(R.string.mk_setup_enable_button, appName),
                            onAction = ::openKeyboardList,
                            appName = appName,
                            onGoTo = { page = it },
                        )
                        SetupPage.CHOOSE -> StepCard(
                            title = stringResource(R.string.mk_setup_choose_title, appName),
                            what = stringResource(R.string.mk_setup_choose_what, appName),
                            see = listOf(stringResource(R.string.mk_setup_choose_see, appName)),
                            doneText = stringResource(R.string.mk_setup_choose_done, appName).takeIf { progress.selected },
                            missing = SetupFlow.missingStep(page, progress),
                            actionText = stringResource(R.string.mk_setup_choose_button, appName),
                            onAction = imm::showInputMethodPicker,
                            appName = appName,
                            onGoTo = { page = it },
                        )
                        else -> {
                            StepCard(
                                title = stringResource(R.string.mk_setup_try_title),
                                what = stringResource(R.string.mk_setup_try_what),
                                see = emptyList(),
                                doneText = null,
                                missing = SetupFlow.missingStep(page, progress),
                                actionText = null,
                                onAction = {},
                                appName = appName,
                                onGoTo = { page = it },
                            )
                            TryKeyboardContent(Modifier.padding(horizontal = 0.dp), offerPicker = false)
                        }
                    }
                    if (page == SetupPage.TRY)
                        BigButton(stringResource(R.string.mk_setup_finish), primary = true, onClick = finish)
                    else
                        BigButton(stringResource(R.string.mk_setup_next), primary = false, onClick = ::goNext)
                }
            }
        }
    }
}

/** All the steps from step 1, always visible: tap one to go to it. The current one is filled, finished ones show a tick. */
@Composable
private fun StepList(page: SetupPage, progress: SetupProgress, onGoTo: (SetupPage) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            SetupPage.ENABLE to R.string.mk_setup_chip_enable,
            SetupPage.CHOOSE to R.string.mk_setup_chip_choose,
            SetupPage.TRY to R.string.mk_setup_chip_try,
        ).forEach { (target, label) ->
            val done = SetupFlow.isDone(target, progress)
            val text = (if (done) "✓ " else "") + SetupFlow.stepNumber(target) + ". " + stringResource(label)
            val mod = Modifier.weight(1f).heightIn(min = 56.dp)
            if (target == page) Button(onClick = { onGoTo(target) }, modifier = mod, contentPadding = ChipPadding) { ChipText(text) }
            else OutlinedButton(onClick = { onGoTo(target) }, modifier = mod, contentPadding = ChipPadding) { ChipText(text) }
        }
    }
}

private val ChipPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)

@Composable
private fun ChipText(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = TextAlign.Center)
}

/**
 * One step: what it does, what the user will see, whether it is done, a warning with a way back when an earlier step is missing,
 * and the big button of the step ([actionText] null: no button).
 */
@Composable
private fun StepCard(
    title: String,
    what: String,
    see: List<String>,
    doneText: String?,
    missing: SetupPage?,
    actionText: String?,
    onAction: () -> Unit,
    appName: String,
    onGoTo: (SetupPage) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.mk_setup_what), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(what, style = MaterialTheme.typography.titleMedium)
            if (see.isNotEmpty()) {
                Text(stringResource(R.string.mk_setup_see), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                see.forEach { Text(it, style = MaterialTheme.typography.titleMedium) }
            }
            if (doneText != null)
                Text("✓ $doneText", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
    if (missing != null) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shape = MaterialTheme.shapes.large
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (missing == SetupPage.ENABLE) R.string.mk_setup_needs_enable else R.string.mk_setup_needs_choose,
                        appName
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                BigButton(
                    stringResource(if (missing == SetupPage.ENABLE) R.string.mk_setup_back_to_enable else R.string.mk_setup_back_to_choose),
                    primary = false,
                    onClick = { onGoTo(missing) }
                )
            }
        }
    }
    if (actionText != null)
        BigButton(actionText, primary = doneText == null, onClick = onAction)
}

@Composable
private fun BigButton(text: String, primary: Boolean, onClick: () -> Unit) {
    val mod = Modifier.fillMaxWidth().heightIn(min = 64.dp)
    if (primary) Button(onClick, mod) { Text(text, style = MaterialTheme.typography.titleLarge) }
    else OutlinedButton(onClick, mod) { Text(text, style = MaterialTheme.typography.titleLarge) }
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        Surface {
            WelcomeWizard({}) {  }
        }
    }
}
