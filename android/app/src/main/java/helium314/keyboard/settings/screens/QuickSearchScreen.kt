// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import helium314.keyboard.latin.R
import helium314.keyboard.latin.search.android.CompactActionPill
import helium314.keyboard.latin.search.android.GnhFilesBridgeClient
import helium314.keyboard.latin.search.android.GnhFilesInstallPromptDialog
import helium314.keyboard.latin.search.android.GnhFilesInstallSuggestionBanner
import helium314.keyboard.latin.search.android.LocalFileIndexer
import helium314.keyboard.latin.search.android.MindfulSearchEngine
import helium314.keyboard.latin.search.android.MindfulSearchResponse
import helium314.keyboard.latin.search.android.QuickSearchFilePreview
import helium314.keyboard.latin.search.android.StorageAccess
import helium314.keyboard.latin.search.android.launchGnhFilePicker
import helium314.keyboard.latin.search.android.launchSystemDocumentPicker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.latin.utils.BackButton
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QuickSearchScreen(
    onClickBack: (() -> Unit)? = null,
    bottomSearchBar: Boolean = false,
    autoFocusSearch: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) { MindfulSearchEngine(context) }
    val searchFocusRequester = remember { FocusRequester() }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedSource by rememberSaveable { mutableStateOf(SearchSource.ALL) }
    var refreshCounter by remember { mutableIntStateOf(0) }
    var isSearching by remember { mutableStateOf(false) }
    var isStagingPick by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf<MindfulSearchResponse?>(null) }
    var showPcConfigDialog by rememberSaveable { mutableStateOf(false) }
    var showInstallGnhFilesDialog by rememberSaveable { mutableStateOf(false) }
    var installBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var gnhFilesInstalled by remember { mutableStateOf(GnhFilesBridgeClient.findInstalledGnhFilesPackage(context) != null) }
    var previewItem by remember { mutableStateOf<SearchResultItem?>(null) }
    var hasStorageAccess by remember { mutableStateOf(StorageAccess.hasFullStorageAccess(context)) }
    var hasContactsAccess by remember { mutableStateOf(StorageAccess.hasContactsPermission(context)) }
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasStorageAccess = granted || StorageAccess.hasFullStorageAccess(context)
        if (hasStorageAccess) scope.launch { engine.reindexLocalFiles(); refreshCounter++ }
    }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasContactsAccess = granted || StorageAccess.hasContactsPermission(context); refreshCounter++
    }
    val pickLauncher = rememberScreenPickLauncher(context, scope) { isStagingPick = it }

    QuickSearchEffects(
        context, autoFocusSearch, query, selectedSource, refreshCounter, engine, searchFocusRequester,
        hasStorageAccess, hasContactsAccess,
        onPermissionChange = { s, c -> hasStorageAccess = s; hasContactsAccess = c; refreshCounter++ },
        onResumeRefresh = { gnhFilesInstalled = GnhFilesBridgeClient.findInstalledGnhFilesPackage(context) != null },
        onSearchingChange = { isSearching = it }, onResponse = { response = it },
    )
    QuickSearchScreenScaffold(
        onClickBack, bottomSearchBar, query, { query = it }, selectedSource, { selectedSource = it },
        hasStorageAccess, hasContactsAccess,
        showGnhInstallBanner = !gnhFilesInstalled && !installBannerDismissed,
        onInstallGnhFiles = {
            if (!GnhFilesBridgeClient.openGnhFilesInstallPage(context)) {
                Toast.makeText(context, R.string.quick_search_gnh_files_install_open_failed, Toast.LENGTH_SHORT).show()
            }
        },
        onDismissGnhInstallBanner = { installBannerDismissed = true },
        isSearching || isStagingPick, response, searchFocusRequester,
        onReindex = {
            scope.launch {
                isSearching = true; engine.reindexLocalFiles(); refreshCounter++
                val msg = context.getString(R.string.quick_search_reindex_done, LocalFileIndexer.indexedCount())
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        },
        onOpenPcConfig = { showPcConfigDialog = true },
        onPickGnhFiles = { launchGnhFilePicker(context, pickLauncher) { showInstallGnhFilesDialog = true } },
        onRequestStoragePerm = { storageLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE) },
        onRequestContactsPerm = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
        onPreviewFile = { previewItem = it },
    )
    QuickSearchScreenDialogs(context, engine, previewItem, showPcConfigDialog, { previewItem = null }, { showPcConfigDialog = false }) {
        refreshCounter++
    }
    if (showInstallGnhFilesDialog) {
        GnhFilesInstallPromptDialog(
            onInstallClick = {
                showInstallGnhFilesDialog = false
                if (!GnhFilesBridgeClient.openGnhFilesInstallPage(context)) {
                    Toast.makeText(context, R.string.quick_search_gnh_files_install_open_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onUseSystemPicker = {
                showInstallGnhFilesDialog = false
                launchSystemDocumentPicker(context, pickLauncher)
            },
            onDismiss = { showInstallGnhFilesDialog = false },
        )
    }
}

@Composable
private fun QuickSearchScreenDialogs(
    context: Context,
    engine: MindfulSearchEngine,
    previewItem: SearchResultItem?,
    showPcConfigDialog: Boolean,
    onDismissPreview: () -> Unit,
    onDismissPcConfig: () -> Unit,
    onPcSaved: () -> Unit,
) {
    previewItem?.let { item ->
        QuickSearchFilePreview(item, onDismissPreview) {
            val path = item.uriOrPath
            if (path != null && StorageAccess.openLocalFile(context, path)) onDismissPreview()
            else Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
        }
    }
    if (showPcConfigDialog) {
        EverythingBridgeConfigDialog(engine, onDismissPcConfig, onPcSaved)
    }
}

@Composable
private fun rememberScreenPickLauncher(
    context: Context,
    scope: CoroutineScope,
    onStagingChange: (Boolean) -> Unit,
): ActivityResultLauncher<Intent> = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
) { result ->
    val uri = result.data?.data
    if (result.resultCode == Activity.RESULT_OK && uri != null) {
        val nameHint = result.data?.getStringExtra(GnhFilesBridgeClient.EXTRA_DISPLAY_NAME)
        scope.launch {
            onStagingChange(true)
            val staged = withContext(Dispatchers.IO) {
                GnhFilesBridgeClient.stagePickedUriToCache(context, uri, displayNameHint = nameHint)
            }
            onStagingChange(false)
            if (staged == null || !StorageAccess.shareLocalFile(context, staged.absolutePath)) {
                Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun QuickSearchEffects(
    context: Context,
    autoFocusSearch: Boolean,
    query: String,
    selectedSource: SearchSource,
    refreshCounter: Int,
    engine: MindfulSearchEngine,
    focusRequester: FocusRequester,
    hasStorageAccess: Boolean,
    hasContactsAccess: Boolean,
    onPermissionChange: (Boolean, Boolean) -> Unit,
    onResumeRefresh: () -> Unit,
    onSearchingChange: (Boolean) -> Unit,
    onResponse: (MindfulSearchResponse) -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentStorage by rememberUpdatedState(hasStorageAccess)
    val currentContacts by rememberUpdatedState(hasContactsAccess)
    val currentOnChange by rememberUpdatedState(onPermissionChange)
    val currentOnResumeRefresh by rememberUpdatedState(onResumeRefresh)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentOnResumeRefresh()
                val nowStorage = StorageAccess.hasFullStorageAccess(context)
                val nowContacts = StorageAccess.hasContactsPermission(context)
                if (nowStorage != currentStorage || nowContacts != currentContacts) {
                    currentOnChange(nowStorage, nowContacts)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) { delay(120); focusRequester.requestFocus(); keyboardController?.show() }
    }
    LaunchedEffect(query, selectedSource, refreshCounter) {
        if (query.isNotBlank()) delay(120)
        onSearchingChange(true)
        onResponse(engine.search(query, selectedSource))
        onSearchingChange(false)
    }
}

@Composable
private fun QuickSearchScreenScaffold(
    onClickBack: (() -> Unit)?,
    bottomSearchBar: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedSource: SearchSource,
    onSourceChange: (SearchSource) -> Unit,
    hasStorageAccess: Boolean,
    hasContactsAccess: Boolean,
    showGnhInstallBanner: Boolean,
    onInstallGnhFiles: () -> Unit,
    onDismissGnhInstallBanner: () -> Unit,
    isLoading: Boolean,
    response: MindfulSearchResponse?,
    searchFocusRequester: FocusRequester,
    onReindex: () -> Unit,
    onOpenPcConfig: () -> Unit,
    onPickGnhFiles: () -> Unit,
    onRequestStoragePerm: () -> Unit,
    onRequestContactsPerm: () -> Unit,
    onPreviewFile: (SearchResultItem) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hideKeyboard = remember(keyboardController, focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 2f) {
                    focusManager.clearFocus(force = true); keyboardController?.hide()
                }
                return Offset.Zero
            }
        }
    }
    Scaffold(
        topBar = { QuickSearchScreenTopBar(onClickBack, hasStorageAccess, onReindex, onOpenPcConfig) },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (!bottomSearchBar) {
                QuickSearchQueryField(query, onQueryChange, searchFocusRequester, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            QuickSearchFilterRow(selectedSource, onSourceChange, onPickGnhFiles)
            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (showGnhInstallBanner && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
                GnhFilesInstallSuggestionBanner(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onInstallClick = onInstallGnhFiles,
                    onDismiss = onDismissGnhInstallBanner,
                )
            }
            QuickSearchPermissionBanners(selectedSource, hasStorageAccess, hasContactsAccess, onRequestStoragePerm, onRequestContactsPerm)
            QuickSearchStatusBanners(response, hasStorageAccess, onOpenPcConfig)
            QuickSearchResultsArea(response?.items.orEmpty(), isLoading, hideKeyboard, Modifier.weight(1f)) { item ->
                focusManager.clearFocus(force = true); keyboardController?.hide(); onPreviewFile(item)
            }
            if (bottomSearchBar) Surface(tonalElevation = 3.dp) {
                QuickSearchQueryField(query, onQueryChange, searchFocusRequester, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSearchScreenTopBar(
    onClickBack: (() -> Unit)?,
    hasStorageAccess: Boolean,
    onReindex: () -> Unit,
    onOpenPcConfig: () -> Unit,
) {
    TopAppBar(
        title = { Text(stringResource(R.string.quick_search_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (onClickBack != null) BackButton(onClickBack) },
        actions = {
            if (hasStorageAccess) {
                IconButton(onClick = onReindex) {
                    Icon(
                        painter = painterResource(R.drawable.ic_rotate_right),
                        contentDescription = stringResource(R.string.quick_search_reindex),
                    )
                }
            }
            IconButton(onClick = onOpenPcConfig) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings_preferences),
                    contentDescription = stringResource(R.string.quick_search_pc_config_title),
                )
            }
        },
    )
}

@Composable
private fun QuickSearchQueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth().focusRequester(focusRequester),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.quick_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { SearchIcon() },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) { CloseIcon(android.R.string.cancel) } },
        shape = RoundedCornerShape(24.dp),
    )
}

@Composable
private fun QuickSearchFilterRow(
    selectedSource: SearchSource,
    onSourceChange: (SearchSource) -> Unit,
    onPickGnhFiles: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactActionPill(
            label = stringResource(R.string.quick_search_gnh_files_pick),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            onClick = onPickGnhFiles,
        )
        Spacer(Modifier.width(8.dp))
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchSource.entries.forEach { source ->
                FilterChip(
                    selected = selectedSource == source,
                    onClick = { onSourceChange(source) },
                    label = { Text(stringResource(sourceLabelRes(source))) },
                )
            }
        }
    }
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
