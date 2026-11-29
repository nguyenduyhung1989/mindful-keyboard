// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import helium314.keyboard.event.VietnameseConfig
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.permissions.PermissionsUtil
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ComposingMark
import helium314.keyboard.latin.utils.JniUtils
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.SuggestionCount
import helium314.keyboard.latin.utils.SuggestionDisplayMode
import helium314.keyboard.latin.utils.ToolbarMode
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.NextScreenIcon
import helium314.keyboard.settings.SearchSettingsScreen
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.preferences.DeleteLearnedWordsPreference
import helium314.keyboard.settings.preferences.ListPreference
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.settings.preferences.SwitchPreferenceWithEmojiDictWarning
import helium314.keyboard.latin.utils.previewDark
import androidx.core.content.edit
import helium314.keyboard.keyboard.internal.PopupKeySpec
import helium314.keyboard.settings.preferences.SliderPreference
import helium314.keyboard.settings.preferences.TextInputPreference

@Composable
fun TextCorrectionScreen(
    onClickBack: () -> Unit,
) {
    val prefs = LocalContext.current.prefs()
    val b = (LocalContext.current.getActivity() as? SettingsActivity)?.prefChanged?.collectAsState()
    if ((b?.value ?: 0) < 0)
        Log.v("irrelevant", "stupid way to trigger recomposition on preference change")
    val autocorrectEnabled = prefs.getBoolean(Settings.PREF_AUTO_CORRECTION, Defaults.PREF_AUTO_CORRECTION)
    val suggestionsVisible = Settings.readToolbarMode(prefs).let { it == ToolbarMode.SUGGESTION_STRIP || it == ToolbarMode.EXPANDABLE }
    val suggestionsEnabled = suggestionsVisible && currentSuggestionDisplayMode(prefs) != SuggestionDisplayMode.NEVER
    val gestureEnabled = JniUtils.sHaveGestureLib && prefs.getBoolean(Settings.PREF_GESTURE_INPUT, Defaults.PREF_GESTURE_INPUT)
    val items = listOf(
        R.string.settings_category_vietnamese,
        Settings.PREF_VIETNAMESE_INPUT_TYPE,
        Settings.PREF_VIETNAMESE_TONE_PLACEMENT,
        Settings.PREF_VIETNAMESE_QUICK_TELEX,
        Settings.PREF_VIETNAMESE_AUTO_RESTORE,
        Settings.PREF_VIETNAMESE_QUICK_START_CONSONANT,
        Settings.PREF_VIETNAMESE_QUICK_END_CONSONANT,
        SettingsWithoutKey.VIETNAMESE_MACROS,
        SettingsWithoutKey.EDIT_PERSONAL_DICTIONARY,
        R.string.settings_category_correction,
        Settings.PREF_BLOCK_POTENTIALLY_OFFENSIVE,
        Settings.PREF_AUTO_CORRECTION,
        if (autocorrectEnabled) Settings.PREF_MORE_AUTO_CORRECTION else null,
        if (autocorrectEnabled) Settings.PREF_AUTOCORRECT_SHORTCUTS else null,
        if (autocorrectEnabled) Settings.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION else null,
        if (autocorrectEnabled) Settings.PREF_AUTO_CORRECT_CONFIDENCE else null,
        if (autocorrectEnabled) Settings.PREF_BACKSPACE_REVERTS_AUTOCORRECT else null,
        Settings.PREF_AUTO_CAP,
        Settings.PREF_AUTO_MOVE_CURSOR,
        R.string.settings_category_space,
        Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD,
        Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION,
        Settings.PREF_AUTOSPACE_AFTER_SUGGESTION,
        if (gestureEnabled) Settings.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING else null,
        if (gestureEnabled) Settings.PREF_AUTOSPACE_AFTER_GESTURE_TYPING else null,
        Settings.PREF_SHIFT_REMOVES_AUTOSPACE,
        R.string.settings_category_suggestions,
        if (suggestionsVisible) Settings.PREF_SUGGESTIONS_DISPLAY else null,
        if (suggestionsEnabled) Settings.PREF_SUGGESTION_COUNT else null,
        if (suggestionsEnabled) Settings.PREF_COMPOSING_MARK else null,
        if (suggestionsEnabled) Settings.PREF_ALWAYS_SHOW_SUGGESTIONS else null,
        if (suggestionsEnabled && prefs.getBoolean(Settings.PREF_ALWAYS_SHOW_SUGGESTIONS, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS))
            Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT else null,
        if (suggestionsEnabled) Settings.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER else null,
        if (suggestionsEnabled || autocorrectEnabled) Settings.PREF_SUGGEST_EMOJIS else null,
        if (suggestionsEnabled) Settings.PREF_SUGGEST_PLACE_NAMES else null,
        if (suggestionsEnabled || autocorrectEnabled) Settings.PREF_INLINE_EMOJI_SEARCH else null,
        Settings.PREF_KEY_USE_PERSONALIZED_DICTS,
        SettingsWithoutKey.DELETE_LEARNED_WORDS,
        SYNC_LEARNED_WORDS_SETTING_KEY,
        Settings.PREF_BIGRAM_PREDICTIONS,
        Settings.PREF_SUGGEST_PUNCTUATION,
        if (prefs.getBoolean(Settings.PREF_SUGGEST_PUNCTUATION, Defaults.PREF_SUGGEST_PUNCTUATION))
            Settings.PREF_PUNCTUATION_SUGGESTIONS else null,
        Settings.PREF_SUGGEST_CLIPBOARD_CONTENT,
        Settings.PREF_USE_CONTACTS,
        Settings.PREF_USE_APPS,
        if (prefs.getBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS))
            Settings.PREF_ADD_TO_PERSONAL_DICTIONARY else null,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            Settings.PREF_SPELLCHECK_SUGGEST else null,
    )
    SearchSettingsScreen(
        onClickBack = onClickBack,
        title = stringResource(R.string.settings_screen_correction),
        settings = items
    )
}

fun createCorrectionSettings(context: Context) = listOf(
    Setting(context, Settings.PREF_VIETNAMESE_INPUT_TYPE, R.string.vietnamese_input_type) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.vietnamese_input_telex) to VietnameseConfig.INPUT_TELEX,
                stringResource(R.string.vietnamese_input_vni) to VietnameseConfig.INPUT_VNI,
                stringResource(R.string.vietnamese_input_simple_telex_1) to VietnameseConfig.INPUT_SIMPLE_TELEX_1,
                stringResource(R.string.vietnamese_input_simple_telex_2) to VietnameseConfig.INPUT_SIMPLE_TELEX_2,
            ),
            Defaults.PREF_VIETNAMESE_INPUT_TYPE
        ) { KeyboardSwitcher.getInstance().setThemeNeedsReload() } // VNI marks on the number keys
    },
    Setting(context, Settings.PREF_VIETNAMESE_TONE_PLACEMENT, R.string.vietnamese_tone_placement) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.vietnamese_tone_placement_old) to 0,
                stringResource(R.string.vietnamese_tone_placement_new) to 1,
            ),
            Defaults.PREF_VIETNAMESE_TONE_PLACEMENT
        )
    },
    Setting(context, Settings.PREF_VIETNAMESE_QUICK_TELEX,
        R.string.vietnamese_quick_telex, R.string.vietnamese_quick_telex_summary
    ) {
        SwitchPreference(it, Defaults.PREF_VIETNAMESE_QUICK_TELEX)
    },
    Setting(context, Settings.PREF_VIETNAMESE_AUTO_RESTORE,
        R.string.vietnamese_auto_restore, R.string.vietnamese_auto_restore_summary
    ) {
        SwitchPreference(it, Defaults.PREF_VIETNAMESE_AUTO_RESTORE)
    },
    Setting(context, Settings.PREF_VIETNAMESE_QUICK_START_CONSONANT,
        R.string.vietnamese_quick_start_consonant, R.string.vietnamese_quick_start_consonant_summary
    ) {
        SwitchPreference(it, Defaults.PREF_VIETNAMESE_QUICK_START_CONSONANT)
    },
    Setting(context, Settings.PREF_VIETNAMESE_QUICK_END_CONSONANT,
        R.string.vietnamese_quick_end_consonant, R.string.vietnamese_quick_end_consonant_summary
    ) {
        SwitchPreference(it, Defaults.PREF_VIETNAMESE_QUICK_END_CONSONANT)
    },
    Setting(context, SettingsWithoutKey.VIETNAMESE_MACROS,
        R.string.vietnamese_macro_title, R.string.vietnamese_macro_summary
    ) {
        Preference(
            name = it.title,
            description = it.description,
            onClick = { SettingsDestination.navigateTo(SettingsDestination.VietnameseMacros) },
        ) { NextScreenIcon() }
    },
    Setting(context, SettingsWithoutKey.EDIT_PERSONAL_DICTIONARY, R.string.edit_personal_dictionary) {
        Preference(
            name = stringResource(R.string.edit_personal_dictionary),
            onClick = { SettingsDestination.navigateTo(SettingsDestination.PersonalDictionaries) },
        ) { NextScreenIcon() }
    },
    Setting(context, Settings.PREF_BLOCK_POTENTIALLY_OFFENSIVE,
        R.string.prefs_block_potentially_offensive_title, R.string.prefs_block_potentially_offensive_summary
    ) {
        SwitchPreference(it, Defaults.PREF_BLOCK_POTENTIALLY_OFFENSIVE)
    },
    Setting(context, Settings.PREF_AUTO_CORRECTION,
        R.string.autocorrect, R.string.auto_correction_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTO_CORRECTION)
    },
    Setting(context, Settings.PREF_MORE_AUTO_CORRECTION,
        R.string.more_autocorrect, R.string.more_autocorrect_summary
    ) {
        SwitchPreference(it, Defaults.PREF_MORE_AUTO_CORRECTION)
    },
    Setting(context, Settings.PREF_AUTOCORRECT_SHORTCUTS,
        R.string.auto_correct_shortcuts, R.string.auto_correct_shortcuts_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOCORRECT_SHORTCUTS)
    },
    Setting(context, Settings.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION,
        R.string.auto_correct_capitalized_suggestions, R.string.auto_correct_capitalized_suggestions_description
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOCORRECT_CAPITALIZED_SUGGESTION)
    },
    Setting(context, Settings.PREF_AUTO_CORRECT_CONFIDENCE, R.string.auto_correction_confidence) { setting ->
        SliderPreference(
            name = setting.title,
            key = setting.key,
            default = Defaults.PREF_AUTO_CORRECT_CONFIDENCE,
            range = 0f..1f,
            description = {
                val text = when (it) {
                    in 0f..0.40f -> stringResource(R.string.auto_correction_threshold_mode_modest)
                    in 0f..0.80f -> stringResource(R.string.auto_correction_threshold_mode_aggressive)
                    else -> stringResource(R.string.auto_correction_threshold_mode_very_aggressive)
                }
                "${(it * 1000).toInt().toFloat() / 1000} ($text)"
            }
        )
    },
    Setting(context, Settings.PREF_BACKSPACE_REVERTS_AUTOCORRECT, R.string.backspace_reverts_autocorrect) {
        SwitchPreference(it, Defaults.PREF_BACKSPACE_REVERTS_AUTOCORRECT)
    },
    Setting(context, Settings.PREF_AUTO_CAP,
        R.string.auto_cap, R.string.auto_cap_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTO_CAP)
    },
    Setting(context, Settings.PREF_KEY_USE_DOUBLE_SPACE_PERIOD,
        R.string.use_double_space_period, R.string.use_double_space_period_summary
    ) {
        SwitchPreference(it, Defaults.PREF_KEY_USE_DOUBLE_SPACE_PERIOD)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION,
        R.string.autospace_after_punctuation, R.string.autospace_after_punctuation_summary
    ) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_PUNCTUATION)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_SUGGESTION, R.string.autospace_after_suggestion) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_SUGGESTION)
    },
    Setting(context, Settings.PREF_AUTOSPACE_AFTER_GESTURE_TYPING, R.string.autospace_after_gesture_typing) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_AFTER_GESTURE_TYPING)
    },
    Setting(context, Settings.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING, R.string.autospace_before_gesture_typing) {
        SwitchPreference(it, Defaults.PREF_AUTOSPACE_BEFORE_GESTURE_TYPING)
    },
    Setting(context, Settings.PREF_SHIFT_REMOVES_AUTOSPACE, R.string.shift_removes_autospace, R.string.shift_removes_autospace_summary) {
        SwitchPreference(it, Defaults.PREF_SHIFT_REMOVES_AUTOSPACE)
    },
    // replaces the on/off switch of PREF_SHOW_SUGGESTIONS, which is still read for people who turned suggestions off
    Setting(context, Settings.PREF_SUGGESTIONS_DISPLAY, R.string.suggestions_display) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.suggestions_display_always) to SuggestionDisplayMode.ALWAYS.pref,
                stringResource(R.string.suggestions_display_portrait) to SuggestionDisplayMode.PORTRAIT_ONLY.pref,
                stringResource(R.string.suggestions_display_never) to SuggestionDisplayMode.NEVER.pref,
            ),
            currentSuggestionDisplayMode(LocalContext.current.prefs()).pref // shows the effective value also if only the old setting exists
        )
    },
    Setting(context, Settings.PREF_SUGGESTION_COUNT, R.string.suggestion_count) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.suggestion_count_auto) to SuggestionCount.AUTO.pref,
                "3" to SuggestionCount.THREE.pref,
                "5" to SuggestionCount.FIVE.pref,
            ),
            Defaults.PREF_SUGGESTION_COUNT
        )
    },
    Setting(context, Settings.PREF_COMPOSING_MARK, R.string.composing_mark, R.string.composing_mark_summary) {
        ListPreference(
            it,
            listOf(
                stringResource(R.string.composing_mark_none) to ComposingMark.NONE.pref,
                stringResource(R.string.composing_mark_color) to ComposingMark.COLOR.pref,
                stringResource(R.string.composing_mark_underline) to ComposingMark.UNDERLINE.pref,
            ),
            Defaults.PREF_COMPOSING_MARK
        )
    },
    Setting(context, Settings.PREF_AUTO_MOVE_CURSOR, R.string.auto_move_cursor, R.string.auto_move_cursor_summary) {
        SwitchPreference(it, Defaults.PREF_AUTO_MOVE_CURSOR)
    },
    Setting(context, Settings.PREF_ALWAYS_SHOW_SUGGESTIONS,
        R.string.prefs_always_show_suggestions, R.string.prefs_always_show_suggestions_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS)
    },
    Setting(context, Settings.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT,
        R.string.prefs_always_show_suggestions_except_web_text, R.string.prefs_always_show_suggestions_except_web_text_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ALWAYS_SHOW_SUGGESTIONS_EXCEPT_WEB_TEXT)
    },
    Setting(context, Settings.PREF_KEY_USE_PERSONALIZED_DICTS,
        R.string.use_personalized_dicts, R.string.use_personalized_dicts_summary
    ) { setting ->
        var showConfirmDialog by rememberSaveable { mutableStateOf(false) }
        SwitchPreference(setting, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS,
            allowCheckedChange = {
                showConfirmDialog = !it
                it
            }
        )
        if (showConfirmDialog) {
            val prefs = LocalContext.current.prefs()
            ConfirmationDialog(
                onDismissRequest = { showConfirmDialog = false },
                onConfirmed = {
                    prefs.edit { putBoolean(setting.key, false) }
                },
                content = { Text(stringResource(R.string.disable_personalized_dicts_message)) }
            )
        }

    },
    Setting(context, SettingsWithoutKey.DELETE_LEARNED_WORDS, R.string.delete_learned_words_title) {
        DeleteLearnedWordsPreference()
    },
    Setting(context, SYNC_LEARNED_WORDS_SETTING_KEY, R.string.sync_row_title, R.string.sync_row_summary) {
        Preference(
            name = it.title,
            description = it.description,
            onClick = { SettingsDestination.navigateTo(SettingsDestination.SyncLearnedWords) },
        ) { NextScreenIcon() }
    },
    Setting(context, Settings.PREF_BIGRAM_PREDICTIONS,
        R.string.bigram_prediction, R.string.bigram_prediction_summary
    ) {
        SwitchPreference(it, Defaults.PREF_BIGRAM_PREDICTIONS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_SUGGEST_PUNCTUATION, R.string.suggest_punctuation, R.string.suggest_punctuation_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SUGGEST_PUNCTUATION) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
    },
    Setting(context, Settings.PREF_PUNCTUATION_SUGGESTIONS, R.string.custom_punctuation_suggestions) { setting ->
        val defaultSpecs = PopupKeySpec.splitKeySpecs(stringResource(R.string.suggested_punctuations))
            ?.joinToString(" ") { if (it.length > 1 && it.startsWith('\\')) it.substring(1) else it }
        TextInputPreference(setting, defaultSpecs ?: "")
    },
    Setting(context, Settings.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER,
        R.string.center_suggestion_text_to_enter, R.string.center_suggestion_text_to_enter_summary
    ) {
        SwitchPreference(it, Defaults.PREF_CENTER_SUGGESTION_TEXT_TO_ENTER)
    },
    Setting(context, Settings.PREF_SUGGEST_CLIPBOARD_CONTENT,
        R.string.suggest_clipboard_content, R.string.suggest_clipboard_content_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SUGGEST_CLIPBOARD_CONTENT)
    },
    Setting(context, Settings.PREF_USE_CONTACTS,
        R.string.use_contacts_dict, R.string.use_contacts_dict_summary
    ) { setting ->
        val activity = LocalContext.current.getActivity() ?: return@Setting
        var granted by remember { mutableStateOf(PermissionsUtil.checkAllPermissionsGranted(activity, Manifest.permission.READ_CONTACTS)) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
            if (granted)
                activity.prefs().edit { putBoolean(setting.key, true) }
        }
        SwitchPreference(setting, Defaults.PREF_USE_CONTACTS,
            allowCheckedChange = {
                if (it && !granted) {
                    launcher.launch(Manifest.permission.READ_CONTACTS)
                    false
                } else true
            }
        )
    },
    Setting(context, Settings.PREF_USE_APPS,
        R.string.use_apps_dict, R.string.use_apps_dict_summary
    ) { setting ->
        SwitchPreference(setting, Defaults.PREF_USE_APPS)
    },
    Setting(
        context, Settings.PREF_SUGGEST_EMOJIS, R.string.suggest_emojis, R.string.suggest_emojis_summary
    ) {
        SwitchPreferenceWithEmojiDictWarning(it, Defaults.PREF_SUGGEST_EMOJIS)
    },
    Setting(
        context, Settings.PREF_SUGGEST_PLACE_NAMES, R.string.suggest_place_names, R.string.suggest_place_names_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SUGGEST_PLACE_NAMES)
    },
    Setting(
        context, Settings.PREF_INLINE_EMOJI_SEARCH, R.string.inline_emoji_search, R.string.inline_emoji_search_summary) {
        SwitchPreferenceWithEmojiDictWarning(it, Defaults.PREF_INLINE_EMOJI_SEARCH)
    },
    Setting(context, Settings.PREF_ADD_TO_PERSONAL_DICTIONARY,
        R.string.add_to_personal_dictionary, R.string.add_to_personal_dictionary_summary
    ) {
        SwitchPreference(it, Defaults.PREF_ADD_TO_PERSONAL_DICTIONARY)
    },
    Setting(context, Settings.PREF_SPELLCHECK_SUGGEST,
        R.string.spell_check_suggestions, R.string.spell_check_suggestions_summary
    ) {
        SwitchPreference(it, Defaults.PREF_SPELLCHECK_SUGGEST)
    },
)

/** Suggestion display mode from the preferences, taking the on/off setting of older versions into account. */
private fun currentSuggestionDisplayMode(prefs: android.content.SharedPreferences) = SuggestionDisplayMode.resolve(
    prefs.getString(Settings.PREF_SUGGESTIONS_DISPLAY, null),
    if (prefs.contains(Settings.PREF_SHOW_SUGGESTIONS)) prefs.getBoolean(Settings.PREF_SHOW_SUGGESTIONS, true) else null
)

@Preview
@Composable
private fun PreferencePreview() {
    initPreview(LocalContext.current)
    Theme(previewDark) {
        Surface {
            TextCorrectionScreen {  }
        }
    }
}
