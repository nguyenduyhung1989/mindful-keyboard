// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class QuickSearchActivity : ComponentActivity() {
    private var selectedInsertText: String? = null
    private var selectedSendFilePath: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val colors = Settings.getValues().mColors
        KeyboardSwitcher.getInstance().resetKeyboardStateToAlphabet()
        enableEdgeToEdge()

        val engine = MindfulSearchEngine(this)
        setContent {
            LocalContext.current.setTheme(KeyboardTheme.getKeyboardTheme(this).mStyleId)
            val palette = QuickSearchPalette(
                mainBg = Color(colors.get(ColorType.MAIN_BACKGROUND)),
                keyText = Color(colors.get(ColorType.EMOJI_KEY_TEXT)),
                searchBg = Color(colors.get(ColorType.EMOJI_SEARCH_BACKGROUND)),
                searchText = Color(colors.get(ColorType.EMOJI_SEARCH_TEXT)),
                fontFamily = remember { KeyboardTypeface.customFontFamily() },
            )
            QuickSearchActivityBody(
                engine = engine,
                palette = palette,
                onResultClick = ::onResultClicked,
                onSendFile = { path -> selectedSendFilePath = path; finish() },
                onInsertText = { text -> selectedInsertText = text; finish() },
                onFinish = ::finish,
            )
        }
    }

    private fun onResultClicked(item: SearchResultItem) {
        val uriStr = item.uriOrPath
        if (item.source == SearchSource.APPS && !uriStr.isNullOrBlank() && StorageAccess.launchApp(this, uriStr)) {
            finish()
            return
        }
        if (item.source == SearchSource.FILES && !uriStr.isNullOrBlank()) {
            if (StorageAccess.openLocalFile(this, uriStr)) return
            Toast.makeText(this, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val text = item.insertText
        if (!text.isNullOrEmpty()) {
            selectedInsertText = text
        } else {
            val copyValue = uriStr ?: item.title
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.quick_search_title), copyValue))
            Toast.makeText(this, R.string.quick_search_copied, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onStop() {
        if (selectedInsertText != null || selectedSendFilePath != null) {
            val intent = Intent(QUICK_SEARCH_DONE_ACTION).setPackage(packageName)
            selectedInsertText?.let { intent.putExtra(INSERT_TEXT_KEY, it) }
            selectedSendFilePath?.let { intent.putExtra(SEND_FILE_PATH_KEY, it) }
            sendBroadcast(intent)
            selectedInsertText = null
            selectedSendFilePath = null
        }
        super.onStop()
    }

    companion object {
        const val QUICK_SEARCH_DONE_ACTION: String = "QUICK_SEARCH_DONE"
        const val IME_CLOSED_KEY: String = "IME_CLOSED"
        const val INSERT_TEXT_KEY: String = "INSERT_TEXT"
        const val SEND_FILE_PATH_KEY: String = "SEND_FILE_PATH"
        internal const val PRIVATE_IME_OPTIONS_MARKER: String = "helium314.keyboard.latin.search.quick.fullscreen"

        fun isQuickSearchEditor(editorInfo: EditorInfo?): Boolean {
            return editorInfo?.privateImeOptions?.startsWith("helium314.keyboard.latin.search.quick") == true
        }
    }
}

@Composable
private fun rememberQuickSearchPickLauncher(
    context: Context,
    scope: CoroutineScope,
    onStagingChange: (Boolean) -> Unit,
    onSendFile: (String) -> Unit,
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
            if (staged != null) onSendFile(staged.absolutePath)
            else Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun QuickSearchActivityBody(
    engine: MindfulSearchEngine,
    palette: QuickSearchPalette,
    onResultClick: (SearchResultItem) -> Unit,
    onSendFile: (String) -> Unit,
    onInsertText: (String) -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var queryValue by remember { mutableStateOf(TextFieldValue("", TextRange(0))) }
    var selectedSource by remember { mutableStateOf(SearchSource.ALL) }
    var refreshCounter by remember { mutableIntStateOf(0) }
    var isSearching by remember { mutableStateOf(false) }
    var isStagingPick by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf<MindfulSearchResponse?>(null) }
    var previewItem by remember { mutableStateOf<SearchResultItem?>(null) }
    var gnhFilesInstalled by remember { mutableStateOf(GnhFilesBridgeClient.findInstalledGnhFilesPackage(context) != null) }
    var installBannerDismissed by remember { mutableStateOf(false) }
    var showInstallGnhFilesDialog by remember { mutableStateOf(false) }
    val hasStorageAccess = remember(refreshCounter) {
        gnhFilesInstalled = GnhFilesBridgeClient.findInstalledGnhFilesPackage(context) != null
        StorageAccess.hasFullStorageAccess(context)
    }
    val pickLauncher = rememberQuickSearchPickLauncher(context, scope, { isStagingPick = it }, onSendFile)

    LaunchedEffect(queryValue.text, selectedSource, refreshCounter) {
        if (queryValue.text.isNotBlank()) delay(80)
        isSearching = true
        gnhFilesInstalled = GnhFilesBridgeClient.findInstalledGnhFilesPackage(context) != null
        response = engine.search(queryValue.text, selectedSource, limitPerProvider = 25, totalLimit = 80)
        isSearching = false
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus(); keyboardController?.show() }

    QuickSearchActivityScaffold(
        palette = palette, queryValue = queryValue, onQueryChange = { queryValue = it },
        selectedSource = selectedSource, onSourceChange = { selectedSource = it },
        hasStorageAccess = hasStorageAccess,
        showGnhInstallBanner = !gnhFilesInstalled && !installBannerDismissed,
        onInstallGnhFiles = {
            if (!GnhFilesBridgeClient.openGnhFilesInstallPage(context)) {
                Toast.makeText(context, R.string.quick_search_gnh_files_install_open_failed, Toast.LENGTH_SHORT).show()
            }
        },
        onDismissGnhInstallBanner = { installBannerDismissed = true },
        isLoading = isSearching || isStagingPick,
        items = response?.items.orEmpty(), previewItem = previewItem, onPreviewChange = { previewItem = it },
        focusRequester = focusRequester,
        onPickGnhFiles = { launchGnhFilePicker(context, pickLauncher) { showInstallGnhFilesDialog = true } },
        onReindex = {
            scope.launch {
                isSearching = true; engine.reindexLocalFiles(); refreshCounter++
                val msg = context.getString(R.string.quick_search_reindex_done, LocalFileIndexer.indexedCount())
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        },
        onResultClick = onResultClick, onSendFile = onSendFile, onInsertText = onInsertText, onFinish = onFinish,
    )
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
private fun QuickSearchActivityScaffold(
    palette: QuickSearchPalette,
    queryValue: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    selectedSource: SearchSource,
    onSourceChange: (SearchSource) -> Unit,
    hasStorageAccess: Boolean,
    showGnhInstallBanner: Boolean,
    onInstallGnhFiles: () -> Unit,
    onDismissGnhInstallBanner: () -> Unit,
    isLoading: Boolean,
    items: List<SearchResultItem>,
    previewItem: SearchResultItem?,
    onPreviewChange: (SearchResultItem?) -> Unit,
    focusRequester: FocusRequester,
    onPickGnhFiles: () -> Unit,
    onReindex: () -> Unit,
    onResultClick: (SearchResultItem) -> Unit,
    onSendFile: (String) -> Unit,
    onInsertText: (String) -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hideKeyboard = rememberHideKeyboardConnection(focusManager, keyboardController)

    Surface(modifier = Modifier.fillMaxSize(), color = palette.mainBg) {
        Column(modifier = Modifier.fillMaxSize().background(palette.mainBg).windowInsetsPadding(WindowInsets.safeDrawing)) {
            QuickSearchActivityTopBar(palette, hasStorageAccess, onFinish, onPickGnhFiles, onReindex)
            QuickSearchSourceChips(palette, selectedSource, onSourceChange)
            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (showGnhInstallBanner && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
                GnhFilesInstallSuggestionBanner(
                    containerColor = palette.searchBg,
                    contentColor = palette.searchText,
                    borderColor = palette.keyText.copy(alpha = 0.22f),
                    accentColor = palette.keyText,
                    fontFamily = palette.fontFamily,
                    onInstallClick = onInstallGnhFiles,
                    onDismiss = onDismissGnhInstallBanner,
                )
            }
            if (!hasStorageAccess && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
                QuickSearchStorageAccessBanner(palette, onFinish)
            }
            QuickSearchActivityResults(
                items = items, isLoading = isLoading, palette = palette,
                hideKeyboardOnScroll = hideKeyboard, modifier = Modifier.weight(1f),
                onItemClick = { item ->
                    if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                        focusManager.clearFocus(force = true); keyboardController?.hide(); onPreviewChange(item)
                    } else onResultClick(item)
                },
                onSendFile = onSendFile, onInsertText = onInsertText,
            )
            HorizontalDivider(color = palette.keyText.copy(alpha = 0.14f))
            QuickSearchBottomInputBar(
                queryValue, onQueryChange, palette, focusRequester, focusManager,
                keyboardController, QuickSearchActivity.PRIVATE_IME_OPTIONS_MARKER,
            )
            previewItem?.let { item ->
                QuickSearchFilePreview(item, { onPreviewChange(null) }) {
                    val path = item.uriOrPath
                    if (path != null && StorageAccess.openLocalFile(context, path)) onPreviewChange(null)
                    else Toast.makeText(context, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun rememberHideKeyboardConnection(
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
): NestedScrollConnection = remember(keyboardController, focusManager) {
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && abs(available.y) > 2f) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
            return Offset.Zero
        }
    }
}
