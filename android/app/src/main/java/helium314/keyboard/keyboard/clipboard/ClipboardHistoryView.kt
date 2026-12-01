// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.clipboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.AttributeSet
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import helium314.keyboard.event.VietnameseMacros
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.keyboard.PointerTracker
import helium314.keyboard.keyboard.internal.KeyDrawParams
import helium314.keyboard.keyboard.internal.KeyVisualAttributes
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.keyboard.theme.ThemeChoice
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.latin.ClipboardHistoryManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.ColorType
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.Colors
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.notes.NotesStore
import helium314.keyboard.latin.notes.cardColor
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.createToolbarKey
import helium314.keyboard.latin.utils.getEnabledClipboardToolbarKeys
import helium314.keyboard.latin.utils.onClickToolbarKey
import helium314.keyboard.latin.utils.onLongClickToolbarKey
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.setToolbarButtonsActivatedStateOnPrefChange
import helium314.keyboard.settings.SettingsDestination

@SuppressLint("CustomViewStyleable")
class ClipboardHistoryView @JvmOverloads constructor(
        context: Context,
        attrs: AttributeSet?,
        defStyle: Int = R.attr.clipboardHistoryViewStyle
) : LinearLayout(context, attrs, defStyle), View.OnClickListener,
    ClipboardDao.Listener, OnKeyEventListener,
    View.OnLongClickListener, SharedPreferences.OnSharedPreferenceChangeListener {

    private val clipboardLayoutParams = ClipboardLayoutParams(context)
    private val pinIconId: Int
    private val keyBackgroundId: Int

    private lateinit var clipboardRecyclerView: ClipboardHistoryRecyclerView
    private lateinit var placeholderView: TextView
    private val toolbarKeys = mutableListOf<ImageButton>()
    private lateinit var clipboardAdapter: ClipboardAdapter

    // the notes and text shortcut tabs, which share this view with the clipboard history
    private lateinit var clipboardContainer: View
    private lateinit var panelTextContainer: View
    private lateinit var panelTextList: RecyclerView
    private lateinit var panelTextEmptyView: TextView
    private lateinit var panelTextAdapter: PanelTextAdapter
    private lateinit var addNoteButton: ImageButton
    private lateinit var openManagerButton: ImageButton
    private lateinit var quickSearchButton: ImageButton
    private val tabViews = mutableMapOf<PanelTab, TextView>()

    // the theme grid, which shares this view as well
    private lateinit var panelTabRow: View
    private lateinit var themeContainer: View
    private lateinit var themeButtonRow: View
    private lateinit var themeList: RecyclerView
    private lateinit var themeAdapter: ThemeGridAdapter
    private lateinit var themeCreateButton: TextView
    private lateinit var themeMoreButton: TextView
    private var keyDrawParams: KeyDrawParams? = null

    lateinit var keyboardActionListener: KeyboardActionListener
    private lateinit var clipboardHistoryManager: ClipboardHistoryManager

    init {
        val clipboardViewAttr = context.obtainStyledAttributes(attrs,
                R.styleable.ClipboardHistoryView, defStyle, R.style.ClipboardHistoryView)
        pinIconId = clipboardViewAttr.getResourceId(R.styleable.ClipboardHistoryView_iconPinnedClip, 0)
        clipboardViewAttr.recycle()
        @SuppressLint("UseKtx") // suggestion does not work
        val keyboardViewAttr = context.obtainStyledAttributes(attrs, R.styleable.KeyboardView, defStyle, R.style.KeyboardView)
        keyBackgroundId = keyboardViewAttr.getResourceId(R.styleable.KeyboardView_keyBackground, 0)
        keyboardViewAttr.recycle()
        getEnabledClipboardToolbarKeys(context.prefs())
            .forEach { toolbarKeys.add(createToolbarKey(context, it)) }
        fitsSystemWindows = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val res = context.resources
        // The main keyboard expands to the entire this {@link KeyboardView}.
        val width = ResourceUtils.getKeyboardWidth(context, Settings.getValues()) + paddingLeft + paddingRight
        val height = ResourceUtils.getSecondaryKeyboardHeight(res, Settings.getValues()) + paddingTop + paddingBottom
        setMeasuredDimension(width, height)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun initialize() { // needs to be delayed for access to ClipboardStrip, which is not a child of this view
        if (this::clipboardAdapter.isInitialized) return
        val colors = Settings.getValues().mColors
        clipboardAdapter = ClipboardAdapter(clipboardLayoutParams, this).apply {
            itemBackgroundId = keyBackgroundId
            pinnedIconResId = pinIconId
        }
        placeholderView = findViewById(R.id.clipboard_empty_view)
        clipboardRecyclerView = findViewById<ClipboardHistoryRecyclerView>(R.id.clipboard_list).apply {
            val colCount = resources.getInteger(R.integer.config_clipboard_keyboard_col_count)
            layoutManager = StaggeredGridLayoutManager(colCount, StaggeredGridLayoutManager.VERTICAL)
            @Suppress("deprecation") // "no cache" should be fine according to warning in https://developer.android.com/reference/android/view/ViewGroup#setPersistentDrawingCache(int)
            persistentDrawingCache = PERSISTENT_NO_CACHE
            clipboardLayoutParams.setListProperties(this)
            placeholderView = this@ClipboardHistoryView.placeholderView
        }
        initializePanelTabs(colors)
        val clipboardStrip = KeyboardSwitcher.getInstance().clipboardStrip
        toolbarKeys.forEach {
            clipboardStrip.addView(it)
            it.setOnClickListener(this@ClipboardHistoryView)
            it.setOnLongClickListener(this@ClipboardHistoryView)
            colors.setColor(it, ColorType.TOOL_BAR_KEY)
            colors.setBackground(it, ColorType.STRIP_BACKGROUND)
        }
    }

    private fun initializePanelTabs(colors: Colors) {
        clipboardContainer = findViewById(R.id.clipboard_container)
        panelTextContainer = findViewById(R.id.panel_text_container)
        panelTextEmptyView = findViewById(R.id.panel_text_empty_view)
        panelTextAdapter = PanelTextAdapter(clipboardLayoutParams,
            onPress = { keyboardActionListener.onPressKey(KeyCode.NOT_SPECIFIED, 0, 1, HapticEvent.KEY_PRESS) },
            onInsert = ::insertPanelText
        ).apply { itemBackgroundId = keyBackgroundId }
        panelTextList = findViewById<RecyclerView>(R.id.panel_text_list).apply {
            layoutManager = LinearLayoutManager(context)
            clipboardLayoutParams.setListProperties(this)
            adapter = panelTextAdapter
        }
        tabViews[PanelTab.NOTES] = findViewById(R.id.panel_tab_notes)
        tabViews[PanelTab.CLIPBOARD] = findViewById(R.id.panel_tab_clipboard)
        tabViews[PanelTab.SHORTCUTS] = findViewById(R.id.panel_tab_shortcuts)
        tabViews.forEach { (tab, view) -> view.setOnClickListener { selectTab(tab) } }
        addNoteButton = findViewById(R.id.panel_add_note)
        openManagerButton = findViewById(R.id.panel_open_manager)
        quickSearchButton = findViewById(R.id.panel_quick_search)
        quickSearchButton.setOnClickListener { KeyboardSwitcher.getInstance().launchQuickSearch() }
        colors.setColor(quickSearchButton, ColorType.TOOL_BAR_KEY)
        addNoteButton.setOnClickListener { KeyboardSwitcher.getInstance().launchSettings(SettingsDestination.NotesAdd) }
        openManagerButton.setOnClickListener {
            KeyboardSwitcher.getInstance().launchSettings(
                if (PanelState.tab == PanelTab.SHORTCUTS) SettingsDestination.VietnameseMacros else SettingsDestination.Notes)
        }
        listOf(addNoteButton, openManagerButton).forEach {
            it.setBackgroundResource(keyBackgroundId)
            colors.setBackground(it, ColorType.KEY_BACKGROUND)
            colors.setColor(it, ColorType.TOOL_BAR_KEY)
        }
        initializeThemeGrid(colors)
    }

    private fun initializeThemeGrid(colors: Colors) {
        panelTabRow = findViewById(R.id.panel_tab_row)
        themeContainer = findViewById(R.id.theme_container)
        themeButtonRow = findViewById(R.id.theme_button_row)
        themeAdapter = ThemeGridAdapter(::applyTheme, ::toggleThemeFavorite)
        themeList = findViewById<RecyclerView>(R.id.theme_list).apply { adapter = themeAdapter }
        themeCreateButton = findViewById(R.id.theme_create_button)
        themeMoreButton = findViewById(R.id.theme_more_button)
        // "create" opens the colour and appearance settings for now, "more" opens the list of themes in the app
        themeCreateButton.setOnClickListener { KeyboardSwitcher.getInstance().launchSettings(SettingsDestination.ThemeCreator) }
        themeMoreButton.setOnClickListener { KeyboardSwitcher.getInstance().launchSettings(SettingsDestination.MyThemes) }
        themeCreateButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.sym_keyboard_theme, 0, 0, 0)
        themeMoreButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_plus, 0, 0, 0)
        listOf(themeCreateButton, themeMoreButton).forEach {
            it.setBackgroundResource(keyBackgroundId)
            colors.setBackground(it, ColorType.KEY_BACKGROUND)
        }
    }

    /** Sizes the theme grid like the other tabs, and fills it. Needs the key text size and colours of the current theme. */
    private fun setupThemeGrid(params: KeyDrawParams, keyboardWidth: Int) {
        val colors = Settings.getValues().mColors
        val density = resources.displayMetrics.density
        val columns = maxOf(2, (keyboardWidth / (120 * density)).toInt())
        val sidePadding = panelTextList.paddingLeft + panelTextList.paddingRight
        val tileWidth = (keyboardWidth - sidePadding) / columns - 8 * density
        themeButtonRow.apply {
            layoutParams.height = clipboardLayoutParams.tabRowHeight
            setPadding(panelTextList.paddingLeft, 0, panelTextList.paddingRight, 0)
        }
        themeList.apply {
            layoutManager = GridLayoutManager(context, columns)
            layoutParams.height = clipboardLayoutParams.listHeight
            setPadding(panelTextList.paddingLeft, paddingTop, panelTextList.paddingRight, paddingBottom)
        }
        themeAdapter.apply {
            tileHeight = (tileWidth * 0.62f).toInt()
            nameColor = params.mTextColor
            nameSize = params.mLabelSize * 0.75f
            nameTypeface = params.mTypeface
            ringColor = colors.get(ColorType.ACTION_KEY_BACKGROUND)
        }
        listOf(themeCreateButton, themeMoreButton).forEach {
            it.apply {
                KeyboardTypeface.applyToTextView(this)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, params.mLabelSize * 0.8f)
                setTextColor(params.mTextColor)
                compoundDrawableTintList = android.content.res.ColorStateList.valueOf(params.mTextColor)
            }
        }
    }

    private fun refreshThemeGrid() =
        themeAdapter.submit(ThemeStore.keyboardChoices(context), ThemeStore.favorites(context), ThemeStore.selectedId(context))

    /** Picks a theme on the keyboard; the word being typed is finished first, then the keyboard is redrawn in the new theme. */
    private fun applyTheme(choice: ThemeChoice) = KeyboardSwitcher.getInstance().applyTheme(choice)

    private fun toggleThemeFavorite(choice: ThemeChoice) {
        ThemeStore.toggleFavorite(context, choice.id)
        refreshThemeGrid()
    }

    /** Shows the given tab. Notes and text shortcuts are read again each time, so changes made in the settings show up. */
    fun selectTab(tab: PanelTab) {
        if (!this::panelTextAdapter.isInitialized) return
        PanelState.tab = tab
        updateTabViews()
        val isClipboard = tab == PanelTab.CLIPBOARD
        val isThemes = tab == PanelTab.THEMES
        panelTabRow.visibility = if (isThemes) GONE else VISIBLE
        clipboardContainer.visibility = if (isClipboard) VISIBLE else GONE
        panelTextContainer.visibility = if (isClipboard || isThemes) GONE else VISIBLE
        themeContainer.visibility = if (isThemes) VISIBLE else GONE
        if (isThemes) {
            refreshThemeGrid()
            themeList.scrollToPosition(0)
            return
        }
        if (isClipboard) return
        val items = if (tab == PanelTab.NOTES)
            NotesStore.load(context).map { PanelItem(it.text, color = it.color.cardColor) }
        else
            VietnameseMacros.decode(context.prefs().getString(Settings.PREF_VIETNAMESE_MACROS, Defaults.PREF_VIETNAMESE_MACROS))
                .map { PanelItem(it.phrase, label = it.shortcut) }
        panelTextAdapter.items = items
        panelTextEmptyView.setText(if (tab == PanelTab.NOTES) R.string.panel_notes_empty else R.string.panel_shortcuts_empty)
        panelTextEmptyView.visibility = if (items.isEmpty()) VISIBLE else INVISIBLE
        panelTextList.visibility = if (items.isEmpty()) INVISIBLE else VISIBLE
        panelTextList.scrollToPosition(0)
        addNoteButton.visibility = if (tab == PanelTab.NOTES) VISIBLE else GONE
        openManagerButton.contentDescription = context.getString(
            if (tab == PanelTab.NOTES) R.string.panel_open_notes else R.string.panel_open_shortcuts)
    }

    private fun updateTabViews() {
        val params = keyDrawParams ?: return
        val colors = Settings.getValues().mColors
        tabViews.forEach { (tab, view) ->
            val selected = tab == PanelState.tab
            view.apply {
                KeyboardTypeface.applyToTextView(this)
                setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, params.mLabelSize.toFloat())
                setTextColor(params.mTextColor)
                alpha = if (selected) 1f else 0.7f
                if (selected) {
                    setBackgroundResource(keyBackgroundId)
                    colors.setBackground(this, ColorType.KEY_BACKGROUND)
                } else background = null
            }
        }
        if (this::quickSearchButton.isInitialized) {
            quickSearchButton.setColorFilter(params.mTextColor)
        }
    }

    private fun insertPanelText(text: String) {
        keyboardActionListener.onTextInput(text)
        keyboardActionListener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
        if (Settings.getValues().mAlphaAfterClipHistoryEntry)
            keyboardActionListener.onCodeInput(KeyCode.ALPHA, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
    }

    private fun setupClipKey(params: KeyDrawParams) {
        clipboardAdapter.apply {
            itemBackgroundId = keyBackgroundId
            itemTypeFace = params.mTypeface
            itemTextColor = params.mTextColor
            itemTextSize = params.mLabelSize.toFloat()
        }
        panelTextAdapter.apply {
            itemBackgroundId = keyBackgroundId
            itemTypeFace = params.mTypeface
            itemTextColor = params.mTextColor
            itemTextSize = params.mLabelSize.toFloat()
        }
    }

    private fun setupToolbarKeys() {
        // set layout params
        val toolbarKeyLayoutParams = LayoutParams(resources.getDimensionPixelSize(R.dimen.config_suggestions_strip_edge_key_width), LayoutParams.MATCH_PARENT)
        toolbarKeys.forEach { it.layoutParams = toolbarKeyLayoutParams }
    }

    private fun setupBottomRowKeyboard(editorInfo: EditorInfo, listener: KeyboardActionListener) {
        val keyboardView = findViewById<MainKeyboardView>(R.id.bottom_row_keyboard)
        keyboardView.setKeyboardActionListener(listener)
        PointerTracker.switchTo(keyboardView)
        val kls = KeyboardLayoutSet.Builder.buildEmojiClipBottomRow(context, editorInfo)
        val keyboard = kls.getKeyboard(KeyboardElement.CLIPBOARD_BOTTOM_ROW)
        keyboardView.setKeyboard(keyboard)
    }

    fun setHardwareAcceleratedDrawingEnabled(enabled: Boolean) {
        if (!enabled) return
        // TODO: Should use LAYER_TYPE_SOFTWARE when hardware acceleration is off?
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun startClipboardHistory(
            historyManager: ClipboardHistoryManager,
            keyVisualAttr: KeyVisualAttributes?,
            editorInfo: EditorInfo,
            keyboardActionListener: KeyboardActionListener
    ) {
        clipboardHistoryManager = historyManager
        initialize()
        setupToolbarKeys()
        historyManager.prepareClipboardHistory()
        historyManager.setHistoryChangeListener(this)
        clipboardAdapter.clipboardHistoryManager = historyManager

        val params = KeyDrawParams()
        params.updateParams(clipboardLayoutParams.bottomRowKeyboardHeight, keyVisualAttr)
        val settings = Settings.getInstance()
        KeyboardTypeface.customTypeface()?.let { params.mTypeface = it }
        setupClipKey(params)
        setupBottomRowKeyboard(editorInfo, keyboardActionListener)

        keyDrawParams = params
        panelTabRow.apply { layoutParams.height = clipboardLayoutParams.tabRowHeight }
        listOf(placeholderView, panelTextEmptyView).forEach {
            it.apply {
                KeyboardTypeface.applyToTextView(this)
                setTextColor(params.mTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, params.mLabelSize.toFloat())
            }
        }
        placeholderView.setText(
            if (Settings.getValues().mClipboardHistoryEnabled) R.string.panel_clipboard_empty else R.string.panel_clipboard_off)
        clipboardRecyclerView.adapter = clipboardAdapter
        listOf(clipboardRecyclerView, panelTextList).forEach { it.apply {
            val keyboardWidth = ResourceUtils.getKeyboardWidth(context, settings.current)
            layoutParams.width = keyboardWidth
            // new ClipboardLayoutParams means ClipboardAdapter has wrong gaps, but that's ok (only relevant when resizing floating keyboard)
            ClipboardLayoutParams(context).setListProperties(this)

            // set side padding
            val keyboardAttr = context.obtainStyledAttributes(
                null, R.styleable.Keyboard, R.attr.keyboardStyle, R.style.Keyboard)
            val leftPadding = (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardLeftPadding,
                keyboardWidth, keyboardWidth, 0f)
                    * settings.current.mSidePaddingScale).toInt()
            val rightPadding =  (keyboardAttr.getFraction(R.styleable.Keyboard_keyboardRightPadding,
                keyboardWidth, keyboardWidth, 0f)
                    * settings.current.mSidePaddingScale).toInt()
            keyboardAttr.recycle()
            setPadding(leftPadding, paddingTop, rightPadding, paddingBottom)
        } }
        setupThemeGrid(params, ResourceUtils.getKeyboardWidth(context, settings.current))
        selectTab(PanelState.tab)

        // absurd workaround so Android sets the correct color from stateList (depending on "activated")
        toolbarKeys.forEach { it.isEnabled = false; it.isEnabled = true }
    }

    fun stopClipboardHistory() {
        if (!this::clipboardAdapter.isInitialized) return
        clipboardRecyclerView.adapter = null
        clipboardHistoryManager.setHistoryChangeListener(null)
        clipboardAdapter.clipboardHistoryManager = null
    }

    override fun onClick(view: View) {
        if (view.tag is ToolbarKey) {
            onClickToolbarKey(view) {
                keyboardActionListener.onCodeInput(it, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
            }
        }
    }

    override fun onLongClick(view: View): Boolean {
        if (view.tag is ToolbarKey) {
            onLongClickToolbarKey(view) { code, isRepeat ->
                keyboardActionListener.onCodeInput(code, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, isRepeat)
            }
            return true
        }
        return false
    }

    override fun onKeyDown(clipId: Long) {
        keyboardActionListener.onPressKey(KeyCode.NOT_SPECIFIED, 0, 1, HapticEvent.KEY_PRESS)
    }

    override fun onKeyUp(clipId: Long) {
        val clipContent = clipboardHistoryManager.getHistoryEntryContent(clipId)
        if (clipContent?.filename != null) keyboardActionListener.onContent(clipContent.getContentInfo(context))
        else keyboardActionListener.onTextInput(clipContent?.text)
        keyboardActionListener.onReleaseKey(KeyCode.NOT_SPECIFIED, false)
        if (Settings.getValues().mAlphaAfterClipHistoryEntry)
            keyboardActionListener.onCodeInput(KeyCode.ALPHA, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
    }

    override fun onClipInserted(position: Int) {
        clipboardAdapter.notifyItemInserted(position)
        clipboardRecyclerView.smoothScrollToPosition(position)
    }

    override fun onClipsRemoved(position: Int, count: Int) {
        clipboardAdapter.notifyItemRangeRemoved(position, count)
    }

    override fun onClipMoved(oldPosition: Int, newPosition: Int) {
        clipboardAdapter.notifyItemMoved(oldPosition, newPosition)
        clipboardAdapter.notifyItemChanged(newPosition)
        if (newPosition < oldPosition) clipboardRecyclerView.smoothScrollToPosition(newPosition)
    }

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) {
        setToolbarButtonsActivatedStateOnPrefChange(KeyboardSwitcher.getInstance().clipboardStrip, key)

        // The setting can only be changed from a settings screen, but adding it to this listener seems necessary: https://github.com/HeliBorg/HeliBoard/pull/1903#issuecomment-3478424606
        if (::clipboardHistoryManager.isInitialized && key == Settings.PREF_CLIPBOARD_HISTORY_PINNED_FIRST) {
            // Ensure settings are reloaded first
            Settings.getInstance().onSharedPreferenceChanged(prefs, key)
            clipboardHistoryManager.sortHistoryEntries()
            clipboardAdapter.notifyDataSetChanged()
        }
    }
}
