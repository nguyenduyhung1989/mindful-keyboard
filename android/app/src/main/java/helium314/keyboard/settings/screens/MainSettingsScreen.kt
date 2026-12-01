// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.utils.NextScreenIcon
import helium314.keyboard.latin.utils.SubtypeLocaleUtils.displayName
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.mkAccent
import helium314.keyboard.latin.utils.previewDark
import helium314.keyboard.settings.GroupedRow
import helium314.keyboard.settings.LocalGroupAccent
import helium314.keyboard.settings.RowPosition
import helium314.keyboard.settings.GroupedRows
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.SetupFlow
import helium314.keyboard.settings.SetupPage
import helium314.keyboard.settings.SetupProgress
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.PreferenceCategory
import helium314.keyboard.settings.preferences.ResetSettingsPreference
import helium314.keyboard.settings.preferences.UiLanguagePreference
import helium314.keyboard.settings.screens.gesturedata.END_DATE_EPOCH_MILLIS
import helium314.keyboard.settings.screens.gesturedata.TWO_WEEKS_IN_MILLIS
import kotlinx.coroutines.delay

/**
 * "Cài đặt", the third tab: a status card, the way to try the keyboard, and the settings in four rounded groups.
 * Mindfulness and the themes are tabs of their own, so they have no row here.
 */
@Composable
fun MainSettingsScreen(
    onClickAbout: () -> Unit,
    onClickTextCorrection: () -> Unit,
    onClickPreferences: () -> Unit,
    onClickToolbar: () -> Unit,
    onClickGestureTyping: () -> Unit,
    onClickDataGathering: () -> Unit,
    onClickAdvanced: () -> Unit,
    onClickAppearance: () -> Unit,
    onClickLanguage: () -> Unit,
    onClickLayouts: () -> Unit,
    onClickDictionaries: () -> Unit,
    onClickNotes: () -> Unit,
    onClickQuickSearch: () -> Unit = {},
    onClickTryKeyboard: () -> Unit,
    onClickBack: () -> Unit,
) {
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.ime_settings),
        settings = emptyList(),
        topLevel = true,
    ) {
        val enabledSubtypes = SubtypeSettings.getEnabledSubtypes(true)
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) { innerPadding ->
            Column(
                Modifier.verticalScroll(rememberScrollState()).then(Modifier.padding(innerPadding))
            ) {
                KeyboardStatusCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                Spacer(Modifier.height(8.dp))
                CompositionLocalProvider(LocalGroupAccent provides 0) {
                    GroupedRow(RowPosition.SINGLE) {
                        Preference(
                            name = stringResource(R.string.mk_try_title),
                            onClick = onClickTryKeyboard,
                            icon = R.drawable.ic_try_keyboard
                        ) { NextScreenIcon() }
                    }
                }

                // Gõ chữ
                SettingsGroup(R.string.settings_group_typing, accent = 0, rows = buildList {
                    add {
                        Preference(
                            name = stringResource(R.string.language_and_layouts_title),
                            description = enabledSubtypes.joinToString(", ") { it.displayName() },
                            onClick = onClickLanguage,
                            icon = R.drawable.ic_settings_languages
                        ) { NextScreenIcon() }
                    }
                    add {
                        Preference(
                            name = stringResource(R.string.settings_screen_preferences),
                            onClick = onClickPreferences,
                            icon = R.drawable.ic_settings_preferences
                        ) { NextScreenIcon() }
                    }
                    if (JniUtils.sHaveGestureLib)
                        add {
                            Preference(
                                name = stringResource(R.string.settings_screen_gesture),
                                onClick = onClickGestureTyping,
                                icon = R.drawable.ic_settings_gesture
                            ) { NextScreenIcon() }
                        }
                    // we don't even show the menu if data gathering phase ended more than 2 weeks ago
                    if (JniUtils.sHaveGestureLib && System.currentTimeMillis() < END_DATE_EPOCH_MILLIS + TWO_WEEKS_IN_MILLIS)
                        add {
                            Preference(
                                name = stringResource(R.string.gesture_data_screen),
                                onClick = onClickDataGathering,
                                icon = R.drawable.ic_settings_gesture
                            ) { NextScreenIcon() }
                        }
                    add {
                        Preference(
                            name = stringResource(R.string.settings_screen_correction),
                            onClick = onClickTextCorrection,
                            icon = R.drawable.ic_settings_correction
                        ) { NextScreenIcon() }
                    }
                    add {
                        Preference(
                            name = stringResource(R.string.dictionary_settings_category),
                            onClick = onClickDictionaries,
                            icon = R.drawable.ic_dictionary
                        ) { NextScreenIcon() }
                    }
                    add {
                        Preference(
                            name = stringResource(R.string.settings_screen_secondary_layouts),
                            onClick = onClickLayouts,
                            icon = R.drawable.ic_settings_layout
                        ) { NextScreenIcon() }
                    }
                })

                // Giao diện
                SettingsGroup(R.string.settings_group_look, accent = 1, rows = listOf(
                    {
                        Preference(
                            name = stringResource(R.string.settings_screen_appearance),
                            onClick = onClickAppearance,
                            icon = R.drawable.ic_settings_appearance
                        ) { NextScreenIcon() }
                    },
                    {
                        Preference(
                            name = stringResource(R.string.settings_screen_toolbar),
                            onClick = onClickToolbar,
                            icon = R.drawable.ic_settings_toolbar
                        ) { NextScreenIcon() }
                    },
                ))

                // Tiện ích
                SettingsGroup(R.string.settings_group_tools, accent = 2, rows = listOf(
                    {
                        Preference(
                            name = stringResource(R.string.quick_search_title),
                            description = stringResource(R.string.quick_search_summary),
                            onClick = onClickQuickSearch,
                            icon = R.drawable.sym_keyboard_search_lxx
                        ) { NextScreenIcon() }
                    },
                    {
                        Preference(
                            name = stringResource(R.string.notes),
                            onClick = onClickNotes,
                            icon = R.drawable.sym_keyboard_notes
                        ) { NextScreenIcon() }
                    },
                ))

                // Ứng dụng
                SettingsGroup(R.string.settings_group_app, accent = 3, rows = listOf(
                    { UiLanguagePreference() },
                    {
                        Preference(
                            name = stringResource(R.string.settings_screen_advanced),
                            onClick = onClickAdvanced,
                            icon = R.drawable.ic_settings_advanced
                        ) { NextScreenIcon() }
                    },
                    { ResetSettingsPreference() },
                    {
                        Preference(
                            name = stringResource(R.string.settings_screen_about),
                            onClick = onClickAbout,
                            icon = R.drawable.ic_settings_about
                        ) { NextScreenIcon() }
                    },
                ))
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** A coloured title and one rounded container with [rows]; the corners follow [GroupedRows]. */
@Composable
private fun SettingsGroup(@StringRes title: Int, accent: Int, rows: List<@Composable () -> Unit>) {
    CompositionLocalProvider(LocalGroupAccent provides accent) {
        PreferenceCategory(stringResource(title))
        val positions = GroupedRows.positions(rows.size)
        rows.forEachIndexed { i, row -> GroupedRow(positions[i]) { row() } }
    }
}

/**
 * Whether MindfulKey can be used right now. When a step is missing the card is prominent and has one big button that goes
 * straight to that step (the same two actions as the first-run setup); when all is well it is one calm line.
 */
@Composable
private fun KeyboardStatusCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    fun read() = SetupProgress(
        enabled = UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, imm),
        selected = UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm),
    )
    var progress by remember { mutableStateOf(read()) }
    // the system list and the picker are other windows, so look at the system every moment while this card is shown
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            val now = read()
            if (now != progress) progress = now
        }
    }
    val appName = stringResource(R.string.english_ime_name)
    when (SetupFlow.missingStep(SetupPage.TRY, progress)) {
        null -> {
            val accent = mkAccent(0)
            Row(
                modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(accent.container)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_mk_status_ok), null, tint = accent.title)
                Text(
                    stringResource(R.string.mk_status_ok, appName),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent.onContainer,
                )
            }
        }
        else -> {
            val enableStep = !progress.enabled
            val accent = mkAccent(2)
            Column(
                modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(accent.container)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(painterResource(R.drawable.ic_mk_status_warning), null, tint = accent.title)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(
                                if (enableStep) R.string.mk_status_enable_title else R.string.mk_status_choose_title, appName
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = accent.onContainer,
                        )
                        Text(
                            stringResource(if (enableStep) R.string.mk_status_enable_text else R.string.mk_status_choose_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent.onContainer,
                        )
                    }
                }
                Button(
                    onClick = {
                        if (enableStep)
                            ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT))
                        else imm.showInputMethodPicker()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = CircleShape,
                ) {
                    Text(
                        stringResource(if (enableStep) R.string.mk_setup_enable_button else R.string.mk_setup_choose_button, appName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewScreen() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            MainSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
