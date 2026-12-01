// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.android.EverythingBridgeConfig
import helium314.keyboard.latin.search.android.LocalFileIndexer
import helium314.keyboard.latin.search.android.MindfulSearchEngine
import helium314.keyboard.latin.search.android.MindfulSearchResponse
import helium314.keyboard.latin.search.android.QuickSearchFilePreview
import helium314.keyboard.latin.search.android.StorageAccess
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.latin.utils.BackButton
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSearchScreen(
    onClickBack: (() -> Unit)? = null,
    bottomSearchBar: Boolean = false,
    autoFocusSearch: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val engine = remember(context) { MindfulSearchEngine(context) }

    val hideKeyboardOnScroll = remember(keyboardController, focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 2f) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                }
                return Offset.Zero
            }
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedSource by rememberSaveable { mutableStateOf(SearchSource.ALL) }
    var refreshCounter by remember { mutableIntStateOf(0) }
    var isSearching by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf<MindfulSearchResponse?>(null) }
    var showPcConfigDialog by rememberSaveable { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<SearchResultItem?>(null) }
    var hasStorageAccess by remember { mutableStateOf(StorageAccess.hasFullStorageAccess(context)) }
    var hasContactsAccess by remember { mutableStateOf(StorageAccess.hasContactsPermission(context)) }

    val storagePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasStorageAccess = granted || StorageAccess.hasFullStorageAccess(context)
        if (hasStorageAccess) {
            scope.launch {
                engine.reindexLocalFiles()
                refreshCounter++
            }
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasContactsAccess = granted || StorageAccess.hasContactsPermission(context)
        refreshCounter++
    }

    // Re-check permissions when returning from Android Settings (Android 11+ All Files Access)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowStorage = StorageAccess.hasFullStorageAccess(context)
                val nowContacts = StorageAccess.hasContactsPermission(context)
                if (nowStorage != hasStorageAccess || nowContacts != hasContactsAccess) {
                    hasStorageAccess = nowStorage
                    hasContactsAccess = nowContacts
                    refreshCounter++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            delay(120)
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(query, selectedSource, refreshCounter) {
        if (query.isNotBlank()) delay(120)
        isSearching = true
        response = engine.search(query, selectedSource)
        isSearching = false
    }

    @Composable
    fun SearchQueryBar(modifier: Modifier = Modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.quick_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { SearchIcon() },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        CloseIcon(android.R.string.cancel)
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.quick_search_title)) },
                navigationIcon = {
                    if (onClickBack != null) BackButton(onClickBack)
                },
                actions = {
                    if (hasStorageAccess) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    isSearching = true
                                    engine.reindexLocalFiles()
                                    refreshCounter++
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.quick_search_reindex_done, LocalFileIndexer.indexedCount()),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_rotate_right),
                                contentDescription = stringResource(R.string.quick_search_reindex),
                            )
                        }
                    }
                    IconButton(onClick = { showPcConfigDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings_preferences),
                            contentDescription = stringResource(R.string.quick_search_pc_config_title),
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!bottomSearchBar) {
                SearchQueryBar(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchSource.entries.forEach { source ->
                    FilterChip(
                        selected = selectedSource == source,
                        onClick = { selectedSource = source },
                        label = { Text(stringResource(sourceLabelRes(source))) },
                    )
                }
            }

            if (isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!hasStorageAccess && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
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
                            text = stringResource(R.string.quick_search_storage_banner_title),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    context.startActivity(StorageAccess.createAllFilesAccessIntent(context))
                                } else {
                                    storagePermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.quick_search_storage_grant_button))
                        }
                    }
                }
            }

            if (!hasContactsAccess && selectedSource == SearchSource.CONTACTS) {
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
                            text = stringResource(R.string.quick_search_contacts_permission_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.quick_search_contacts_grant_button))
                        }
                    }
                }
            }

            val currentResponse = response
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
                        .clickable(enabled = status.source == SearchSource.PC_EVERYTHING) {
                            showPcConfigDialog = true
                        },
                ) {
                    Text(
                        text = status.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            val items = currentResponse?.items.orEmpty()
            if (!isSearching && items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        text = stringResource(R.string.quick_search_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(hideKeyboardOnScroll),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        QuickSearchResultCard(
                            item = item,
                            onTap = {
                                if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    previewItem = item
                                } else {
                                    handleResultTap(context, item)
                                }
                            },
                            onCopy = {
                                val text = item.insertText ?: item.uriOrPath ?: item.title
                                copyToClipboard(context, text)
                            },
                            onShare = {
                                if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                                    if (!StorageAccess.shareLocalFile(context, item.uriOrPath)) {
                                        Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
                                    }
                                } else if (item.source == SearchSource.CONTACTS && !item.uriOrPath.isNullOrBlank()) {
                                    StorageAccess.dialPhone(context, item.uriOrPath)
                                } else {
                                    val text = item.insertText ?: item.uriOrPath ?: item.title
                                    shareText(context, text)
                                }
                            },
                        )
                    }
                }
            }

            if (bottomSearchBar) {
                Surface(tonalElevation = 3.dp) {
                    SearchQueryBar(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        }
    }

    previewItem?.let { item ->
        QuickSearchFilePreview(
            item = item,
            onDismiss = { previewItem = null },
            onOpen = {
                val path = item.uriOrPath
                if (path != null && StorageAccess.openLocalFile(context, path)) {
                    previewItem = null
                } else {
                    Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    if (showPcConfigDialog) {
        EverythingBridgeConfigDialog(
            engine = engine,
            onDismiss = { showPcConfigDialog = false },
            onSaved = { refreshCounter++ },
        )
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = stringResource(sourceLabelRes(item.source)),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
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
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onCopy) {
                Icon(
                    painter = painterResource(R.drawable.sym_keyboard_copy),
                    contentDescription = stringResource(R.string.note_menu_copy),
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = stringResource(R.string.note_menu_share),
                )
            }
        }
    }
}

@Composable
private fun EverythingBridgeConfigDialog(
    engine: MindfulSearchEngine,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { EverythingBridgeConfig.load(context) }

    var enabled by remember { mutableStateOf(initial.enabled) }
    var url by remember { mutableStateOf(initial.url) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    ThreeButtonAlertDialog(
        onDismissRequest = onDismiss,
        onConfirmed = {
            EverythingBridgeConfig.save(
                context,
                EverythingBridgeConfig(
                    enabled = enabled,
                    url = url.trim(),
                    username = username.trim(),
                    password = password,
                ),
            )
            onSaved()
        },
        scrollContent = true,
        confirmButtonText = stringResource(R.string.save),
        title = { Text(stringResource(R.string.quick_search_pc_config_title)) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.quick_search_pc_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.quick_search_pc_enable),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; testResult = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.quick_search_pc_url_label)) },
                    placeholder = { Text(stringResource(R.string.quick_search_pc_url_hint)) },
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; testResult = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.quick_search_pc_user_label)) },
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; testResult = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.quick_search_pc_pass_label)) },
                )
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        testing = true
                        testResult = null
                        val draft = EverythingBridgeConfig(
                            enabled = true,
                            url = url.trim(),
                            username = username.trim(),
                            password = password,
                        )
                        scope.launch {
                            testResult = engine.testEverythingConnection(draft)
                            testing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(
                            if (testing) R.string.quick_search_pc_testing else R.string.quick_search_pc_test
                        )
                    )
                }
                testResult?.let { (ok, message) ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

internal fun sourceLabelRes(source: SearchSource): Int = when (source) {
    SearchSource.ALL -> R.string.quick_search_filter_all
    SearchSource.FILES -> R.string.quick_search_filter_files
    SearchSource.APPS -> R.string.quick_search_filter_apps
    SearchSource.CONTACTS -> R.string.quick_search_filter_contacts
    SearchSource.NOTES -> R.string.quick_search_filter_notes
    SearchSource.MACROS -> R.string.quick_search_filter_macros
    SearchSource.CLIPBOARD -> R.string.quick_search_filter_clipboard
    SearchSource.MOOD -> R.string.quick_search_filter_mood
    SearchSource.PC_EVERYTHING -> R.string.quick_search_filter_pc
}

private fun handleResultTap(context: Context, item: SearchResultItem) {
    val uriStr = item.uriOrPath
    if (item.source == SearchSource.APPS && !uriStr.isNullOrBlank()) {
        if (StorageAccess.launchApp(context, uriStr)) return
    }
    if (item.source == SearchSource.FILES && !uriStr.isNullOrBlank()) {
        if (StorageAccess.openLocalFile(context, uriStr)) return
        Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
    }
    val text = item.insertText ?: uriStr ?: item.title
    copyToClipboard(context, text)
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
