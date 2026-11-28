// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.notes.NOTE_TEXT_ON_COLOR
import helium314.keyboard.latin.notes.Note
import helium314.keyboard.latin.notes.NoteColor
import helium314.keyboard.latin.notes.Notes
import helium314.keyboard.latin.notes.NotesStore
import helium314.keyboard.latin.notes.cardColor
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import java.text.DateFormat
import java.util.Date

/** The notes manager: the list of saved phrases, with add (+), edit, copy, send, delete and the four colors. */
@Composable
fun NotesScreen(onClickBack: () -> Unit, startAdding: Boolean = false) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(NotesStore.load(context)) }
    var selected: Note? by remember { mutableStateOf(null) }
    var adding by rememberSaveable { mutableStateOf(startAdding) } // saved: rotating must not reopen the dialog
    fun store(newNotes: List<Note>) {
        notes = newNotes
        NotesStore.save(context, newNotes)
    }

    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.notes)) },
        filteredItems = { term -> notes.filter { it.text.contains(term, true) } },
        itemContent = { NoteCard(it, notes, onClick = { selected = it }, onStore = ::store) },
        content = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (notes.isEmpty()) {
                    Text(
                        stringResource(R.string.notes_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                    )
                } else {
                    notes.forEach { NoteCard(it, notes, onClick = { selected = it }, onStore = ::store) }
                }
                // keep the last card clear of the add button
                Box(Modifier.size(88.dp))
            }
        }
    )
    if (adding || selected != null) {
        EditNoteDialog(
            note = selected,
            onDismissRequest = { adding = false; selected = null },
            onSave = { text ->
                val old = selected
                store(
                    if (old == null) Notes.add(notes, text, NoteColor.WHITE, System.currentTimeMillis())
                    else Notes.edit(notes, old.id, text)
                )
            },
            onDelete = { selected?.let { old -> store(Notes.delete(notes, old.id)) } },
        )
    }
    FloatingActionButton(
        onClick = { selected = null; adding = true },
        modifier = Modifier.wrapContentSize(Alignment.BottomEnd).padding(all = 16.dp).safeDrawingPadding(),
    ) {
        Icon(painterResource(R.drawable.ic_plus), stringResource(R.string.note_add))
    }
}

@Composable
private fun NoteCard(note: Note, notes: List<Note>, onClick: () -> Unit, onStore: (List<Note>) -> Unit) {
    val context = LocalContext.current
    val cardColor = note.color.cardColor?.let { Color(it) }
    val textColor = if (cardColor == null) MaterialTheme.colorScheme.onSurface else Color(NOTE_TEXT_ON_COLOR)
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor ?: MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(note.text, style = MaterialTheme.typography.bodyLarge, color = textColor, maxLines = 4)
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(note.createdAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.7f),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_note_more), stringResource(R.string.note_more_options), tint = textColor)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_menu_copy)) },
                        leadingIcon = { Icon(painterResource(R.drawable.sym_keyboard_copy), null) },
                        onClick = { menuOpen = false; copyNote(context, note.text) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_menu_share)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_share), null) },
                        onClick = { menuOpen = false; shareNote(context, note.text) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_menu_delete)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_note_delete), null) },
                        onClick = { menuOpen = false; onStore(Notes.delete(notes, note.id)) },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        NoteColor.entries.forEach { color ->
                            ColorDot(color, selected = color == note.color) {
                                menuOpen = false
                                onStore(Notes.setColor(notes, note.id, color))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorDot(color: NoteColor, selected: Boolean, onClick: () -> Unit) {
    val fill = color.cardColor?.let { Color(it) } ?: Color.White
    val name = stringResource(
        when (color) {
            NoteColor.WHITE -> R.string.note_color_white
            NoteColor.YELLOW -> R.string.note_color_yellow
            NoteColor.GREEN -> R.string.note_color_green
            NoteColor.RED -> R.string.note_color_red
        }
    )
    val outline = if (color == NoteColor.WHITE) Modifier.border(BorderStroke(1.dp, Color.Gray), CircleShape) else Modifier
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(36.dp).clip(CircleShape).background(fill).then(outline)
            .clickable(onClickLabel = name) { onClick() },
    ) {
        if (selected)
            Icon(painterResource(R.drawable.ic_note_check), name, tint = Color(NOTE_TEXT_ON_COLOR).copy(alpha = 0.7f))
    }
}

/** [note] is null when adding a new note. */
@Composable
private fun EditNoteDialog(
    note: Note?,
    onDismissRequest: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var text by remember { mutableStateOf(note?.text ?: "") }
    ThreeButtonAlertDialog(
        onDismissRequest = onDismissRequest,
        onConfirmed = { onSave(text) },
        checkOk = { Notes.isValidText(text) },
        confirmButtonText = stringResource(R.string.save),
        neutralButtonText = if (note == null) null else stringResource(R.string.delete),
        onNeutral = {
            onDelete()
            onDismissRequest()
        },
        title = { Text(stringResource(if (note == null) R.string.note_add_title else R.string.note_edit_title)) },
        content = {
            LaunchedEffect(note) {
                if (note == null) focusRequester.requestFocus()
            }
            TextField(
                value = text,
                onValueChange = { if (it.length <= Notes.MAX_TEXT_LENGTH) text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                label = { Text(stringResource(R.string.note_text)) },
                supportingText = { Text(stringResource(R.string.note_text_hint)) },
            )
        }
    )
}

private fun copyNote(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.notes), text))
    Toast.makeText(context, R.string.note_copied, Toast.LENGTH_SHORT).show()
}

private fun shareNote(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.note_share_title)))
}
