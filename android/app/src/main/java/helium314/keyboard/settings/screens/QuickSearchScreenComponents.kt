// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.android.ContactActionPills
import helium314.keyboard.latin.search.android.MindfulSearchResponse
import helium314.keyboard.latin.search.android.StorageAccess
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource

@Composable
internal fun QuickSearchPermissionBanners(
    selectedSource: SearchSource,
    hasStorageAccess: Boolean,
    hasContactsAccess: Boolean,
    onRequestStoragePerm: () -> Unit,
    onRequestContactsPerm: () -> Unit,
) {
    val context = LocalContext.current
    if (!hasStorageAccess && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
        QuickSearchBannerRow(
            text = stringResource(R.string.quick_search_storage_banner_title),
            buttonText = stringResource(R.string.quick_search_storage_grant_button),
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.startActivity(StorageAccess.createAllFilesAccessIntent(context))
                } else {
                    onRequestStoragePerm()
                }
            },
        )
    }
    if (!hasContactsAccess && selectedSource == SearchSource.CONTACTS) {
        QuickSearchBannerRow(
            text = stringResource(R.string.quick_search_contacts_permission_hint),
            buttonText = stringResource(R.string.quick_search_contacts_grant_button),
            onClick = onRequestContactsPerm,
        )
    }
}

@Composable
private fun QuickSearchBannerRow(
    text: String,
    buttonText: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text(buttonText)
            }
        }
    }
}

@Composable
internal fun QuickSearchStatusBanners(
    currentResponse: MindfulSearchResponse?,
    hasStorageAccess: Boolean,
    onOpenPcConfig: () -> Unit,
) {
    val activeStatuses = currentResponse?.providerResults
        ?.filter { !it.statusMessage.isNullOrBlank() }
        ?.filter {
            (currentResponse.effectiveSource == it.source && it.source != SearchSource.CONTACTS &&
                !(it.source == SearchSource.FILES && !hasStorageAccess)) ||
                (it.isError && currentResponse.effectiveSource == SearchSource.ALL)
        }
        .orEmpty()

    activeStatuses.forEach { status ->
        Surface(
            color = if (status.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable(enabled = status.source == SearchSource.PC_EVERYTHING, onClick = onOpenPcConfig),
        ) {
            Text(
                text = status.statusMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = if (status.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
internal fun QuickSearchResultsArea(
    items: List<SearchResultItem>,
    isLoading: Boolean,
    hideKeyboardOnScroll: NestedScrollConnection,
    modifier: Modifier = Modifier,
    onPreviewFile: (SearchResultItem) -> Unit,
) {
    val context = LocalContext.current
    if (!isLoading && items.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                text = stringResource(R.string.quick_search_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth().nestedScroll(hideKeyboardOnScroll),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.id }) { item ->
                QuickSearchResultCard(
                    item = item,
                    onTap = {
                        if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                            onPreviewFile(item)
                        } else {
                            handleResultTap(context, item)
                        }
                    },
                    onCopy = { copyToClipboard(context, item.insertText ?: item.uriOrPath ?: item.title) },
                    onShare = { handleResultShare(context, item) },
                )
            }
        }
    }
}

@Composable
private fun QuickSearchResultCard(
    item: SearchResultItem,
    onTap: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickSearchCardBody(item = item, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onCopy) {
                Icon(painter = painterResource(R.drawable.sym_keyboard_copy), contentDescription = stringResource(R.string.note_menu_copy))
            }
            IconButton(onClick = onShare) {
                Icon(painter = painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.note_menu_share))
            }
        }
    }
}

@Composable
private fun QuickSearchCardBody(item: SearchResultItem, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
            Text(
                text = stringResource(sourceLabelRes(item.source)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(text = item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.source == SearchSource.CONTACTS && !item.uriOrPath.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            ContactActionPills(
                uriOrPath = item.uriOrPath,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

private fun handleResultTap(context: Context, item: SearchResultItem) {
    val uriStr = item.uriOrPath
    if (item.source == SearchSource.APPS && !uriStr.isNullOrBlank() && StorageAccess.launchApp(context, uriStr)) return
    if (item.source == SearchSource.FILES && !uriStr.isNullOrBlank()) {
        if (StorageAccess.openLocalFile(context, uriStr)) return
        Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
    }
    copyToClipboard(context, item.insertText ?: uriStr ?: item.title)
}

private fun handleResultShare(context: Context, item: SearchResultItem) {
    if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
        if (!StorageAccess.shareLocalFile(context, item.uriOrPath)) {
            Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
        }
        return
    }
    shareText(context, item.insertText ?: item.uriOrPath ?: item.title)
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.quick_search_title), text))
    Toast.makeText(context, R.string.quick_search_copied, Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.quick_search_title)))
}
