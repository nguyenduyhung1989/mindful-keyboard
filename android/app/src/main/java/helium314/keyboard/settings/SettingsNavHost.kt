// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import helium314.keyboard.latin.common.LocaleUtils.constructLocale
import helium314.keyboard.latin.settings.SettingsSubtype.Companion.toSettingsSubtype
import helium314.keyboard.latin.settings.getTransitionAnimationScale
import helium314.keyboard.settings.screens.AboutScreen
import helium314.keyboard.settings.screens.AdvancedSettingsScreen
import helium314.keyboard.settings.screens.AppearanceScreen
import helium314.keyboard.settings.screens.ColorsScreen
import helium314.keyboard.settings.screens.DebugScreen
import helium314.keyboard.settings.screens.DictionaryScreen
import helium314.keyboard.settings.screens.GestureTypingScreen
import helium314.keyboard.settings.screens.LanguageScreen
import helium314.keyboard.settings.screens.MainSettingsScreen
import helium314.keyboard.settings.screens.MindfulnessScreen
import helium314.keyboard.settings.screens.MoodJournalScreen
import helium314.keyboard.settings.screens.MyThemesScreen
import helium314.keyboard.settings.screens.NotesScreen
import helium314.keyboard.settings.screens.ThemeCreatorScreen
import helium314.keyboard.settings.screens.PersonalDictionariesScreen
import helium314.keyboard.settings.screens.PersonalDictionaryScreen
import helium314.keyboard.settings.screens.PreferencesScreen
import helium314.keyboard.settings.screens.QuickSearchScreen
import helium314.keyboard.settings.screens.SecondaryLayoutScreen
import helium314.keyboard.settings.screens.SyncScreen
import helium314.keyboard.settings.screens.SubtypeScreen
import helium314.keyboard.settings.screens.TextCorrectionScreen
import helium314.keyboard.settings.screens.ToolbarScreen
import helium314.keyboard.settings.screens.TryKeyboardScreen
import helium314.keyboard.settings.screens.VietnameseMacrosScreen
import helium314.keyboard.settings.screens.gesturedata.GestureDataScreen
import helium314.keyboard.settings.screens.gesturedata.ReviewScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@Composable
fun SettingsNavHost(
    onClickBack: () -> Unit,
    startDestination: String? = null,
) {
    val navController = rememberNavController()
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val target = SettingsDestination.navTarget.collectAsState()

    // duration does not change when system setting changes, but that's rare enough to not care
    val duration = (250 * getTransitionAnimationScale(LocalContext.current)).toInt()
    val animation = tween<IntOffset>(durationMillis = duration)

    fun goBack() {
        if (!navController.popBackStack()) onClickBack()
    }

    // MindfulKey: switching between the three tabs fades; a tab replaces the one before it, so back on a tab leaves the app
    fun isTabSwitch(initial: String?, target: String?) = SettingsTabs.isTab(initial) && SettingsTabs.isTab(target)
    val fade = tween<Float>(durationMillis = duration)

    fun switchTab(route: String) {
        val current = navController.currentDestination?.route
        if (current == route) return
        navController.navigate(route) {
            if (current != null) popUpTo(current) { inclusive = true; saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // a screen asked for another screen (see SettingsDestination.navigateTo)
    LaunchedEffect(target.value) {
        val route = target.value
        if (route == SettingsDestination.Settings) return@LaunchedEffect
        if (SettingsTabs.isTab(route)) switchTab(route)
        else navController.navigate(route)
    }

    Scaffold(
        bottomBar = { SettingsBottomBar(navController, onSelect = ::switchTab) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { barPadding ->
    NavHost(
        navController = navController,
        modifier = Modifier.padding(barPadding).consumeWindowInsets(barPadding),
        startDestination = startDestination ?: SettingsDestination.MyThemes,
        enterTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeIn(fade)
            else slideInHorizontally(initialOffsetX = { +it * dir }, animationSpec = animation)
        },
        exitTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeOut(fade)
            else slideOutHorizontally(targetOffsetX = { -it * dir }, animationSpec = animation)
        },
        popEnterTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeIn(fade)
            else slideInHorizontally(initialOffsetX = { -it * dir }, animationSpec = animation)
        },
        popExitTransition = {
            if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeOut(fade)
            else slideOutHorizontally(targetOffsetX = { +it * dir }, animationSpec = animation)
        }
    ) {
        composable(SettingsDestination.Settings) {
            MainSettingsScreen(
                onClickAbout = { navController.navigate(SettingsDestination.About) },
                onClickTextCorrection = { navController.navigate(SettingsDestination.TextCorrection) },
                onClickPreferences = { navController.navigate(SettingsDestination.Preferences) },
                onClickToolbar = { navController.navigate(SettingsDestination.Toolbar) },
                onClickGestureTyping = { navController.navigate(SettingsDestination.GestureTyping) },
                onClickDataGathering = { navController.navigate(SettingsDestination.DataGathering) },
                onClickAdvanced = { navController.navigate(SettingsDestination.Advanced) },
                onClickAppearance = { navController.navigate(SettingsDestination.Appearance) },
                onClickLanguage = { navController.navigate(SettingsDestination.Languages) },
                onClickLayouts = { navController.navigate(SettingsDestination.Layouts) },
                onClickDictionaries = { navController.navigate(SettingsDestination.Dictionaries) },
                onClickNotes = { navController.navigate(SettingsDestination.Notes) },
                onClickQuickSearch = { navController.navigate(SettingsDestination.QuickSearch) },
                onClickTryKeyboard = { navController.navigate(SettingsDestination.TryKeyboard) },
                onClickBack = onClickBack,
            )
        }
        composable(SettingsDestination.TryKeyboard) {
            TryKeyboardScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.About) {
            AboutScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.TextCorrection) {
            TextCorrectionScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.VietnameseMacros) {
            VietnameseMacrosScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.SyncLearnedWords) {
            SyncScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Mindfulness) {
            MindfulnessScreen(
                onClickBack = onClickBack,
                onClickJournal = { navController.navigate(SettingsDestination.MoodJournal) },
            )
        }
        composable(SettingsDestination.MoodJournal) {
            MoodJournalScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Notes) {
            NotesScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.QuickSearch) {
            QuickSearchScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.MyThemes) {
            MyThemesScreen(
                onClickBack = onClickBack,
                onCreate = { navController.navigate(SettingsDestination.ThemeCreator) },
                onEdit = { navController.navigate(SettingsDestination.ThemeCreatorEdit + it) },
            )
        }
        composable(SettingsDestination.ThemeCreator) {
            ThemeCreatorScreen(editId = null, onClickBack = ::goBack)
        }
        composable(SettingsDestination.ThemeCreatorEdit + "{id}") {
            ThemeCreatorScreen(editId = it.arguments?.getString("id"), onClickBack = ::goBack)
        }
        composable(SettingsDestination.NotesAdd) {
            NotesScreen(onClickBack = ::goBack, startAdding = true)
        }
        composable(SettingsDestination.Preferences) {
            PreferencesScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Toolbar) {
            ToolbarScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.GestureTyping) {
            GestureTypingScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.DataGathering) {
            GestureDataScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.DataReview) {
            ReviewScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Advanced) {
            AdvancedSettingsScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Debug) {
            DebugScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Appearance) {
            AppearanceScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.PersonalDictionary + "{locale}") {
            val locale = it.arguments?.getString("locale")?.takeIf { loc -> loc.isNotBlank() }?.constructLocale()
            PersonalDictionaryScreen(
                onClickBack = ::goBack,
                locale = locale
            )
        }
        composable(SettingsDestination.PersonalDictionaries) {
            PersonalDictionariesScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Languages) {
            LanguageScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Dictionaries) {
            DictionaryScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Layouts) {
            SecondaryLayoutScreen(onClickBack = ::goBack)
        }
        composable(SettingsDestination.Colors + "{theme}") {
            ColorsScreen(isNight = false, theme = it.arguments?.getString("theme"), onClickBack = ::goBack)
        }
        composable(SettingsDestination.ColorsNight + "{theme}") {
            ColorsScreen(isNight = true, theme = it.arguments?.getString("theme"), onClickBack = ::goBack)
        }
        composable(SettingsDestination.Subtype + "{subtype}") {
            SubtypeScreen(initialSubtype = it.arguments?.getString("subtype")!!.toSettingsSubtype(), onClickBack = ::goBack)
        }
    }
    }
}

object SettingsDestination {
    const val Settings = "settings"
    const val About = "about"
    const val TryKeyboard = "try_keyboard" // "Gõ thử bàn phím", opened from the keyboard icon of the settings
    const val TextCorrection = "text_correction"
    const val Preferences = "preferences"
    const val VietnameseMacros = "vietnamese_macros"
    const val SyncLearnedWords = "sync_learned_words" // "Đồng bộ gợi ý từ"
    const val Mindfulness = "mindfulness" // "Chánh niệm"
    const val MoodJournal = "mood_journal" // "Nhật ký cảm xúc", opened from the Chánh niệm screen
    const val Notes = "notes"
    const val QuickSearch = "quick_search"
    const val MyThemes = "my_themes" // the built-in themes, also opened from the theme grid on the keyboard
    const val ThemeCreator = "theme_creator" // the "Tạo chủ đề" screen, also opened from the theme grid on the keyboard
    const val ThemeCreatorEdit = "theme_creator_edit/" // followed by the id of the theme to change
    const val NotesAdd = "notes_add" // opens the notes screen with the "new note" dialog, used by the keyboard panel
    const val Toolbar = "toolbar"
    const val GestureTyping = "gesture_typing"
    const val DataGathering = "data_gathering" // remove when data gathering phase is done (end of 2026 latest)
    const val DataReview = "data_review" // remove when data gathering phase is done (end of 2026 latest)
    const val Advanced = "advanced"
    const val Debug = "debug"
    const val Appearance = "appearance"
    const val Colors = "colors/"
    const val ColorsNight = "colors_night/"
    const val PersonalDictionaries = "personal_dictionaries"
    const val PersonalDictionary = "personal_dictionary/"
    const val Languages = "languages"
    const val Subtype = "subtype/"
    const val Layouts = "layouts"
    const val Dictionaries = "dictionaries"
    val navTarget = MutableStateFlow(Settings)

    private val navScope = CoroutineScope(Dispatchers.Default)
    fun navigateTo(target: String) {
        if (navTarget.value == target) {
            // triggers recompose twice, but that's ok as it's a rare event
            navTarget.value = Settings
            navScope.launch { delay(10); navTarget.value = target }
        } else
            navTarget.value = target
        navScope.launch { delay(50); navTarget.value = Settings }
    }
}
