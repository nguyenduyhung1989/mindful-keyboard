// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import helium314.keyboard.keyboard.theme.ThemeChoice
import helium314.keyboard.keyboard.theme.ThemePreviewDrawable
import helium314.keyboard.keyboard.theme.ThemeSections
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.latin.R
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ConfirmationDialog

private const val COLUMNS = 2

/**
 * "Chủ đề của tôi": the themes as preview tiles under headings (favourites, the user's own, then one section per
 * category, see [ThemeSections]). Tap applies a theme, the star marks a favourite. A theme the user made can be edited or deleted from the menu on its tile.
 */
@Composable
fun MyThemesScreen(onClickBack: () -> Unit, onCreate: () -> Unit = {}, onEdit: (String) -> Unit = {}) {
    val context = LocalContext.current
    var favorites by remember { mutableStateOf(ThemeStore.favorites(context)) }
    var selectedId by remember { mutableStateOf(ThemeStore.selectedId(context)) }
    var all by remember { mutableStateOf(ThemeStore.allChoices(context)) }
    var toDelete by remember { mutableStateOf<ThemeChoice?>(null) }
    val sections = ThemeSections.build(all, favorites) // MindfulKey: headings for favourites, own themes and each category
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) { // the list changes while the creator is open on top of this screen
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                all = ThemeStore.allChoices(context)
                favorites = ThemeStore.favorites(context)
                selectedId = ThemeStore.selectedId(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SearchScreen<ThemeChoice>(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.my_themes_title)) },
        filteredItems = { emptyList() },
        itemContent = { },
        icon = { }, // no search: the themes are grouped under headings
        content = {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    stringResource(R.string.my_themes_summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.sym_keyboard_theme), null, Modifier.size(20.dp))
                    Text(stringResource(R.string.theme_create), Modifier.padding(start = 8.dp))
                }
                Text(
                    stringResource(R.string.theme_create_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                sections.forEach { section ->
                    Text(
                        stringResource(section.titleRes),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { heading() },
                    )
                    section.choices.chunked(COLUMNS).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            row.forEach { choice ->
                                Box(Modifier.weight(1f)) {
                                    ThemeTile(
                                        choice = choice,
                                        selected = choice.id == selectedId,
                                        favorite = choice.id in favorites,
                                        onClick = {
                                            if (ThemeStore.apply(context, choice)) {
                                                selectedId = ThemeStore.selectedId(context)
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.theme_applied, choice.displayName(context)),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        onToggleFavorite = { favorites = ThemeStore.toggleFavorite(context, choice.id) },
                                        onEdit = { onEdit(choice.id) },
                                        onDelete = { toDelete = choice },
                                    )
                                }
                            }
                            repeat(COLUMNS - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    )
    toDelete?.let { choice ->
        ConfirmationDialog(
            onDismissRequest = { toDelete = null },
            onConfirmed = {
                toDelete = null
                ThemeStore.deleteUserTheme(context, choice.id)
                all = ThemeStore.allChoices(context)
                favorites = ThemeStore.favorites(context)
                selectedId = ThemeStore.selectedId(context)
            },
            content = { Text(stringResource(R.string.theme_delete_confirm, choice.displayName(context))) },
            confirmButtonText = stringResource(R.string.delete),
        )
    }
}

@Composable
private fun ThemeTile(
    choice: ThemeChoice,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val name = choice.displayName(context)
    val drawable = remember(choice) { ThemePreviewDrawable.forChoice(context, choice) }
    val shape = RoundedCornerShape(10.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(shape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = name }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas {
                    drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                    drawable.draw(it.nativeCanvas)
                }
            }
            if (selected) {
                Box(Modifier.fillMaxSize().border(3.dp, MaterialTheme.colorScheme.primary, shape))
                Icon(
                    painterResource(R.drawable.ic_theme_check), stringResource(R.string.theme_selected),
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape)
                        .background(Color(0x99000000)).padding(7.dp)
                )
            }
            Icon(
                painterResource(if (favorite) R.drawable.ic_theme_star_on else R.drawable.ic_theme_star_off),
                stringResource(if (favorite) R.string.theme_favorite_remove else R.string.theme_favorite_add, name),
                tint = Color.Unspecified,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(34.dp).clip(CircleShape)
                    .background(Color(0x99000000)).clickable(onClick = onToggleFavorite).padding(6.dp)
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
            if (choice.userTheme != null) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    Icon(
                        painterResource(R.drawable.ic_arrow_left), stringResource(R.string.theme_options_desc, name),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(32.dp).clip(CircleShape).clickable { menu = true }.padding(4.dp).rotate(-90f),
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.theme_edit)) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}
