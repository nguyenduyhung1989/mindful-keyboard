// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsActivity2
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.screens.sourceLabelRes

internal data class QuickSearchPalette(
    val mainBg: Color,
    val keyText: Color,
    val searchBg: Color,
    val searchText: Color,
    val fontFamily: FontFamily?,
)

@Composable
internal fun QuickSearchActivityTopBar(
    palette: QuickSearchPalette,
    hasStorageAccess: Boolean,
    onBack: () -> Unit,
    onPickGnhFiles: () -> Unit,
    onReindex: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.spoken_description_action_previous),
                tint = palette.keyText,
            )
        }
        Text(
            text = stringResource(R.string.quick_search_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = palette.fontFamily,
            color = palette.keyText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        CompactActionPill(
            label = stringResource(R.string.quick_search_gnh_files_pick),
            containerColor = palette.searchBg,
            contentColor = palette.searchText,
            borderColor = palette.keyText.copy(alpha = 0.24f),
            fontFamily = palette.fontFamily,
            modifier = Modifier.padding(end = 4.dp),
            onClick = onPickGnhFiles,
        )
        if (hasStorageAccess) {
            IconButton(onClick = onReindex) {
                Icon(
                    painter = painterResource(R.drawable.ic_rotate_right),
                    contentDescription = stringResource(R.string.quick_search_reindex),
                    tint = palette.keyText,
                )
            }
        }
    }
}

@Composable
internal fun QuickSearchSourceChips(
    palette: QuickSearchPalette,
    selectedSource: SearchSource,
    onSelect: (SearchSource) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SearchSource.entries.forEach { source ->
            FilterChip(
                selected = selectedSource == source,
                onClick = { onSelect(source) },
                label = {
                    Text(
                        text = stringResource(sourceLabelRes(source)),
                        fontSize = 12.sp,
                        fontFamily = palette.fontFamily,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = palette.keyText,
                    selectedLabelColor = palette.searchText,
                    selectedContainerColor = palette.searchBg,
                ),
            )
        }
    }
}

@Composable
internal fun QuickSearchStorageAccessBanner(
    palette: QuickSearchPalette,
    onFinishParent: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.searchBg.copy(alpha = 0.55f))
            .clickable {
                val intent = Intent(context, SettingsActivity2::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(SettingsActivity.EXTRA_DESTINATION, SettingsDestination.QuickSearch)
                context.startActivity(intent)
                onFinishParent()
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.quick_search_storage_grant_button) + " → " +
                stringResource(R.string.quick_search_storage_banner_title),
            color = palette.keyText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = palette.fontFamily,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun QuickSearchActivityResults(
    items: List<SearchResultItem>,
    isLoading: Boolean,
    palette: QuickSearchPalette,
    hideKeyboardOnScroll: NestedScrollConnection,
    modifier: Modifier = Modifier,
    onItemClick: (SearchResultItem) -> Unit,
    onSendFile: (String) -> Unit,
    onInsertText: (String) -> Unit,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .nestedScroll(hideKeyboardOnScroll),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!isLoading && items.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.quick_search_empty),
                        color = palette.keyText.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        fontFamily = palette.fontFamily,
                    )
                }
            }
        } else {
            items(items, key = { it.id }) { item ->
                QuickSearchActivityRow(
                    item = item,
                    palette = palette,
                    onClick = { onItemClick(item) },
                    onSendFile = onSendFile,
                    onInsertText = onInsertText,
                )
            }
        }
    }
}

@Composable
private fun QuickSearchActivityRow(
    item: SearchResultItem,
    palette: QuickSearchPalette,
    onClick: () -> Unit,
    onSendFile: (String) -> Unit,
    onInsertText: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.searchBg.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = palette.keyText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = palette.fontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = buildString {
                append(stringResource(sourceLabelRes(item.source)))
                if (item.subtitle.isNotBlank()) append(" • ").append(item.subtitle)
            }
            Text(
                text = metaLine,
                color = palette.keyText.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontFamily = palette.fontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.source == SearchSource.CONTACTS && !item.uriOrPath.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                ContactActionPills(
                    uriOrPath = item.uriOrPath,
                    containerColor = palette.mainBg,
                    contentColor = palette.keyText,
                    borderColor = palette.keyText.copy(alpha = 0.28f),
                    fontFamily = palette.fontFamily,
                )
            }
        }
        QuickSearchRowTrailingActions(item, palette.keyText, onSendFile, onInsertText)
    }
}

@Composable
private fun QuickSearchRowTrailingActions(
    item: SearchResultItem,
    keyText: Color,
    onSendFile: (String) -> Unit,
    onInsertText: (String) -> Unit,
) {
    if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
        IconButton(onClick = { onSendFile(item.uriOrPath) }) {
            Icon(
                painter = painterResource(R.drawable.ic_share),
                contentDescription = stringResource(R.string.quick_search_send_file),
                tint = keyText,
            )
        }
    }
    if ((item.source == SearchSource.FILES || item.source == SearchSource.APPS) && !item.insertText.isNullOrEmpty()) {
        IconButton(onClick = { onInsertText(item.insertText) }) {
            Icon(
                painter = painterResource(R.drawable.sym_keyboard_copy),
                contentDescription = stringResource(R.string.note_menu_copy),
                tint = keyText.copy(alpha = 0.85f),
            )
        }
    }
}
