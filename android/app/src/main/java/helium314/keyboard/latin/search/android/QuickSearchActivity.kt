// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.AppLanguage
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsActivity2
import helium314.keyboard.settings.SettingsDestination
import helium314.keyboard.settings.screens.sourceLabelRes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen Quick Search launched from the keyboard toolbar (`>` -> search icon).
 * - Results fill the entire screen above the bottom-pinned search bar.
 * - Scrolling the results list hides the keyboard while keeping the bottom search bar visible.
 * - Tapping the bottom search bar re-opens the keyboard.
 * - Files have direct Open + Send File (`ACTION_SEND`) + Insert Filename actions.
 */
class QuickSearchActivity : ComponentActivity() {
    private var selectedInsertText: String? = null
    private var selectedSendFilePath: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val colors = Settings.getValues().mColors
        KeyboardSwitcher.getInstance().resetKeyboardStateToAlphabet()
        enableEdgeToEdge()

        val engine = MindfulSearchEngine(this)

        setContent {
            LocalContext.current.setTheme(KeyboardTheme.getKeyboardTheme(this).mStyleId)
            val mainBg = Color(colors.get(ColorType.MAIN_BACKGROUND))
            val keyText = Color(colors.get(ColorType.EMOJI_KEY_TEXT))
            val searchBg = Color(colors.get(ColorType.EMOJI_SEARCH_BACKGROUND))
            val searchText = Color(colors.get(ColorType.EMOJI_SEARCH_TEXT))

            val scope = rememberCoroutineScope()
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusRequester = remember { FocusRequester() }

            var queryValue by remember { mutableStateOf(TextFieldValue("", TextRange(0))) }
            var selectedSource by remember { mutableStateOf(SearchSource.ALL) }
            var refreshCounter by remember { mutableIntStateOf(0) }
            var isSearching by remember { mutableStateOf(false) }
            var response by remember { mutableStateOf<MindfulSearchResponse?>(null) }
            var previewItem by remember { mutableStateOf<SearchResultItem?>(null) }
            val hasStorageAccess = remember(refreshCounter) { StorageAccess.hasFullStorageAccess(this@QuickSearchActivity) }

            val hideKeyboardOnScroll = remember(keyboardController, focusManager) {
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

            LaunchedEffect(queryValue.text, selectedSource, refreshCounter) {
                if (queryValue.text.isNotBlank()) delay(80)
                isSearching = true
                response = engine.search(queryValue.text, selectedSource, limitPerProvider = 25, totalLimit = 80)
                isSearching = false
            }

            Surface(modifier = Modifier.fillMaxSize(), color = mainBg) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(mainBg)
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    val fontFamily = remember { KeyboardTypeface.customFontFamily() }

                    // Top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.spoken_description_action_previous),
                                tint = keyText,
                            )
                        }
                        Text(
                            text = stringResource(R.string.quick_search_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = fontFamily,
                            color = keyText,
                            modifier = Modifier.weight(1f),
                        )
                        if (hasStorageAccess) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        isSearching = true
                                        engine.reindexLocalFiles()
                                        refreshCounter++
                                        Toast.makeText(
                                            this@QuickSearchActivity,
                                            getString(R.string.quick_search_reindex_done, LocalFileIndexer.indexedCount()),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_rotate_right),
                                    contentDescription = stringResource(R.string.quick_search_reindex),
                                    tint = keyText,
                                )
                            }
                        }
                    }

                    // Source filter chips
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
                                onClick = { selectedSource = source },
                                label = {
                                    Text(
                                        text = stringResource(sourceLabelRes(source)),
                                        fontSize = 12.sp,
                                        fontFamily = fontFamily,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = keyText,
                                    selectedLabelColor = searchText,
                                    selectedContainerColor = searchBg,
                                ),
                            )
                        }
                    }

                    if (isSearching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (!hasStorageAccess && (selectedSource == SearchSource.ALL || selectedSource == SearchSource.FILES)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(searchBg.copy(alpha = 0.55f))
                                .clickable {
                                    val intent = Intent(this@QuickSearchActivity, SettingsActivity2::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        .putExtra(SettingsActivity.EXTRA_DESTINATION, SettingsDestination.QuickSearch)
                                    startActivity(intent)
                                    finish()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.quick_search_storage_grant_button) + " → " +
                                    stringResource(R.string.quick_search_storage_banner_title),
                                color = keyText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = fontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Full-height results list; scrolling hides the keyboard
                    val items = response?.items.orEmpty()
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .nestedScroll(hideKeyboardOnScroll),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!isSearching && items.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.quick_search_empty),
                                        color = keyText.copy(alpha = 0.7f),
                                        fontSize = 14.sp,
                                        fontFamily = fontFamily,
                                    )
                                }
                            }
                        } else {
                            items(items, key = { it.id }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(searchBg.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                                                focusManager.clearFocus(force = true)
                                                keyboardController?.hide()
                                                previewItem = item
                                            } else {
                                                onResultClicked(item)
                                            }
                                        }
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = keyText,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = fontFamily,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val metaLine = buildString {
                                            append(stringResource(sourceLabelRes(item.source)))
                                            if (item.subtitle.isNotBlank()) {
                                                append(" • ")
                                                append(item.subtitle)
                                            }
                                        }
                                        Text(
                                            text = metaLine,
                                            color = keyText.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            fontFamily = fontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    if (item.source == SearchSource.FILES && !item.isFolder && !item.uriOrPath.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                selectedSendFilePath = item.uriOrPath
                                                finish()
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_share),
                                                contentDescription = stringResource(R.string.quick_search_send_file),
                                                tint = keyText,
                                            )
                                        }
                                    }

                                    if ((item.source == SearchSource.FILES || item.source == SearchSource.APPS) && !item.insertText.isNullOrEmpty()) {
                                        IconButton(
                                            onClick = {
                                                selectedInsertText = item.insertText
                                                finish()
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.sym_keyboard_copy),
                                                contentDescription = stringResource(R.string.note_menu_copy),
                                                tint = keyText.copy(alpha = 0.85f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = keyText.copy(alpha = 0.14f))

                    // Bottom-pinned search bar: stays at bottom when keyboard hides; tapping re-opens keyboard
                    val textFieldColors = TextFieldDefaults.colors().copy(
                        unfocusedContainerColor = searchBg,
                        focusedContainerColor = searchBg,
                        unfocusedTextColor = searchText,
                        focusedTextColor = searchText,
                        cursorColor = searchText,
                        unfocusedLeadingIconColor = searchText,
                        focusedLeadingIconColor = searchText,
                        unfocusedTrailingIconColor = searchText,
                        focusedTrailingIconColor = searchText,
                        unfocusedPlaceholderColor = lerp(searchBg, searchText, 0.5f),
                        focusedPlaceholderColor = lerp(searchBg, searchText, 0.5f),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(mainBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        CompositionLocalProvider(
                            LocalTextSelectionColors provides textFieldColors.textSelectionColors,
                            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = fontFamily),
                        ) {
                            BasicTextField(
                                value = queryValue,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .background(searchBg, RoundedCornerShape(22.dp))
                                    .focusRequester(focusRequester),
                                textStyle = TextStyle(
                                    fontFamily = fontFamily,
                                    textDirection = TextDirection.Content,
                                    color = searchText,
                                    fontSize = 15.sp,
                                ),
                                onValueChange = { queryValue = it },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Done,
                                    platformImeOptions = PlatformImeOptions(PRIVATE_IME_OPTIONS_MARKER),
                                ),
                                keyboardActions = KeyboardActions(onDone = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                }),
                                cursorBrush = SolidColor(searchText),
                            ) { innerTextField ->
                                TextFieldDefaults.DecorationBox(
                                    value = queryValue.text,
                                    colors = textFieldColors,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    visualTransformation = VisualTransformation.None,
                                    innerTextField = innerTextField,
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.quick_search_hint),
                                            fontFamily = fontFamily,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    leadingIcon = { SearchIcon() },
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            if (queryValue.text.isEmpty()) {
                                                focusManager.clearFocus(force = true)
                                                keyboardController?.hide()
                                            } else {
                                                queryValue = TextFieldValue()
                                            }
                                        }) { CloseIcon(android.R.string.cancel) }
                                    },
                                    singleLine = true,
                                    enabled = true,
                                    shape = RoundedCornerShape(22.dp),
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                            }
                        }
                    }

                    previewItem?.let { item ->
                        QuickSearchFilePreview(
                            item = item,
                            onDismiss = { previewItem = null },
                            onOpen = {
                                val path = item.uriOrPath
                                if (path != null && StorageAccess.openLocalFile(this@QuickSearchActivity, path)) {
                                    previewItem = null
                                } else {
                                    Toast.makeText(this@QuickSearchActivity, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }

                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }
            }
        }
    }

    private fun onResultClicked(item: SearchResultItem) {
        val uriStr = item.uriOrPath
        if (item.source == SearchSource.APPS && !uriStr.isNullOrBlank()) {
            if (StorageAccess.launchApp(this, uriStr)) {
                finish()
                return
            }
        }
        if (item.source == SearchSource.FILES && !uriStr.isNullOrBlank()) {
            if (StorageAccess.openLocalFile(this, uriStr)) return
            Toast.makeText(this, R.string.quick_search_open_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val text = item.insertText
        if (!text.isNullOrEmpty()) {
            selectedInsertText = text
            finish()
        } else {
            val copyValue = uriStr ?: item.title
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.quick_search_title), copyValue))
            Toast.makeText(this, R.string.quick_search_copied, Toast.LENGTH_SHORT).show()
            finish()
        }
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
        private const val PRIVATE_IME_OPTIONS_MARKER: String = "helium314.keyboard.latin.search.quick.fullscreen"

        fun isQuickSearchEditor(editorInfo: EditorInfo?): Boolean {
            return editorInfo?.privateImeOptions?.startsWith("helium314.keyboard.latin.search.quick") == true
        }
    }
}
