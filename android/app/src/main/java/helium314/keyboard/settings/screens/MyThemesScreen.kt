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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import helium314.keyboard.keyboard.theme.MindfulThemes
import helium314.keyboard.keyboard.theme.ThemeChoice
import helium314.keyboard.keyboard.theme.ThemePreviewDrawable
import helium314.keyboard.keyboard.theme.ThemeSelection
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.latin.R
import helium314.keyboard.settings.SearchScreen

private const val COLUMNS = 2

/** "Chủ đề của tôi": the built-in themes as preview tiles. Tap applies a theme, the star marks a favourite (favourites come first). */
@Composable
fun MyThemesScreen(onClickBack: () -> Unit) {
    val context = LocalContext.current
    var favorites by remember { mutableStateOf(ThemeStore.favorites(context)) }
    var selectedId by remember { mutableStateOf(ThemeStore.selectedId(context)) }
    val choices = ThemeSelection.sorted(MindfulThemes.all, favorites)

    SearchScreen<ThemeChoice>(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.my_themes_title)) },
        filteredItems = { emptyList() },
        itemContent = { },
        icon = { }, // no search: there are only a few themes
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
                choices.chunked(COLUMNS).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { choice ->
                            Box(Modifier.weight(1f)) {
                                ThemeTile(
                                    choice = choice,
                                    selected = choice.id == selectedId,
                                    favorite = choice.id in favorites,
                                    onClick = {
                                        ThemeStore.apply(context, choice)
                                        selectedId = ThemeStore.selectedId(context)
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.theme_applied, context.getString(choice.nameRes)),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onToggleFavorite = { favorites = ThemeStore.toggleFavorite(context, choice.id) },
                                )
                            }
                        }
                        repeat(COLUMNS - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    )
}

@Composable
private fun ThemeTile(
    choice: ThemeChoice,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val name = stringResource(choice.nameRes)
    val drawable = remember(choice) { ThemePreviewDrawable(choice) }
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
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 1,
        )
    }
}
