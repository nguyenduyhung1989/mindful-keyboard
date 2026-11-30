// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
private val CARD_CORNER = 20.dp

/**
 * "Chủ đề bàn phím", the first tab: a big card with the theme in use, then the themes as preview cards under headings
 * (favourites, the user's own, then one section per category, see [ThemeSections]) in a lazy grid. Tap applies a theme, the
 * star marks a favourite. A theme the user made can be edited or deleted from the menu on its card. The pill button at the
 * bottom opens the theme creator.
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
        title = { Text(stringResource(R.string.themes_tab_title)) },
        filteredItems = { emptyList() },
        itemContent = { },
        icon = { }, // no search: the themes are grouped under headings
        topLevel = true,
        content = {
            Box(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(COLUMNS),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    all.firstOrNull { it.id == selectedId }?.let { current ->
                        item(key = "current", span = { GridItemSpan(maxLineSpan) }) { CurrentThemeCard(current) }
                    }
                    sections.forEach { section ->
                        item(key = "heading_${section.titleRes}", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                stringResource(section.titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
                            )
                        }
                        items(section.choices, key = { it.id }) { choice ->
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
                }
                // the soft fade keeps the last row readable behind the button
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(104.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background)))
                )
                Button(
                    onClick = onCreate,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)
                        .heightIn(min = 56.dp),
                    shape = CircleShape,
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 2.dp),
                ) {
                    Icon(painterResource(R.drawable.sym_keyboard_theme), null, Modifier.size(22.dp))
                    Text(
                        stringResource(R.string.themes_create_big),
                        modifier = Modifier.padding(start = 10.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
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

/** The keyboard preview of a theme, drawn with the same drawable as the tiles; it fills its space. */
@Composable
private fun ThemePreview(drawable: Drawable, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawIntoCanvas {
            drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            drawable.draw(it.nativeCanvas)
        }
    }
}

/** The big card at the top: the theme in use, larger than a tile, with its name. */
@Composable
private fun CurrentThemeCard(choice: ThemeChoice) {
    val context = LocalContext.current
    val name = choice.displayName(context)
    val drawable = remember(choice) { ThemePreviewDrawable.forChoice(context, choice) }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            ThemePreview(drawable, Modifier.fillMaxWidth().aspectRatio(2f).semantics { contentDescription = name })
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(
                    stringResource(R.string.theme_selected),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
    Surface(
        shape = RoundedCornerShape(CARD_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(4.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f)
                    .clickable(onClick = onClick)
                    .semantics { contentDescription = name }
            ) {
                ThemePreview(drawable, Modifier.fillMaxSize())
                if (selected)
                    Icon(
                        painterResource(R.drawable.ic_theme_check), stringResource(R.string.theme_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(32.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary).padding(6.dp)
                    )
                Icon(
                    painterResource(if (favorite) R.drawable.ic_theme_star_on else R.drawable.ic_theme_star_off),
                    stringResource(if (favorite) R.string.theme_favorite_remove else R.string.theme_favorite_add, name),
                    tint = Color.Unspecified,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp).clip(CircleShape)
                        .background(Color(0x99000000)).clickable(onClick = onToggleFavorite).padding(6.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp).heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (choice.isUserMade) { // MindfulKey: built-in picture themes have no edit / delete
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Icon(
                            painterResource(R.drawable.ic_arrow_left), stringResource(R.string.theme_options_desc, name),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(36.dp).clip(CircleShape).clickable { menu = true }.padding(4.dp).rotate(-90f),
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
}
