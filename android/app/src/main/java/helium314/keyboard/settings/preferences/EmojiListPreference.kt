// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import helium314.keyboard.latin.utils.NumberRowEmojis
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog

/** Emoji offered in the dialog; any other emoji can be typed or pasted into the text field. */
private val suggestedEmojis = listOf(
    "😂", "🤣", "😊", "😍", "🥰", "😘", "😁", "😄", "😆", "😉", "😎", "🤩",
    "🥳", "😏", "😌", "🤔", "🤗", "😴", "😫", "😩", "😢", "😭", "😞", "😔",
    "😨", "😱", "😡", "🤬", "😳", "🙄", "😅", "🙃", "🤭", "😇", "🥺", "😋",
    "👌", "👍", "👎", "👏", "🙏", "🙌", "💪", "✌️", "🤝", "👋", "🤞", "👀",
    "❤️", "💔", "💕", "🔥", "✨", "🎉", "🌹", "☕", "🍀", "💯", "⭐", "🎂",
)

/** "Danh sách biểu cảm": 10 slots, one per key 1 to 0 of the number row, each set from the emoji list or by typing an emoji. */
@Composable
fun EmojiListPreference(setting: Setting) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    val prefs = LocalContext.current.prefs()
    val current = NumberRowEmojis.parse(prefs.getString(setting.key, Defaults.PREF_NUMBER_ROW_EMOJIS))
    Preference(
        name = setting.title,
        description = current.joinToString(" "),
        onClick = { showDialog = true }
    )
    if (!showDialog) return

    val slots = remember { mutableStateListOf<String>().apply { addAll(current) } }
    var selected by rememberSaveable { mutableStateOf(0) }
    var typed by remember { mutableStateOf("") }
    ThreeButtonAlertDialog(
        onDismissRequest = { showDialog = false },
        onConfirmed = {
            prefs.edit { putString(setting.key, NumberRowEmojis.serialize(slots.toList())) }
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
        },
        neutralButtonText = stringResource(R.string.button_default),
        onNeutral = {
            prefs.edit { remove(setting.key) }
            KeyboardSwitcher.getInstance().setThemeNeedsReload()
            showDialog = false
        },
        title = { Text(setting.title) },
        scrollContent = true,
        content = {
            Column {
                Text(stringResource(R.string.number_row_emoji_list_dialog_info))
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    slots.forEachIndexed { index, emoji ->
                        val color = if (index == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 56.dp)
                                .border(BorderStroke(if (index == selected) 2.dp else 1.dp, color), RoundedCornerShape(8.dp))
                                .clickable { selected = index },
                            contentAlignment = Alignment.Center
                        ) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { value ->
                        NumberRowEmojis.firstGrapheme(value)?.let { slots[selected] = it }
                        typed = ""
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.number_row_emoji_list_type_hint)) },
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    suggestedEmojis.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clickable { slots[selected] = emoji },
                            contentAlignment = Alignment.Center
                        ) { Text(emoji, modifier = Modifier.padding(2.dp), style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }
        }
    )
}
