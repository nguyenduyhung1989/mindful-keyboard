// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardTypeface
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import java.security.SecureRandom

/**
 * Reads and writes the chosen theme, the favourite themes and the themes the user made, all in the app's own
 * preferences and private files. Nothing is sent anywhere.
 */
object ThemeStore {
    /** The themes of the user as one JSON list (see [UserThemes.encode]). */
    const val PREF_USER_THEMES = "mk_user_themes"
    /** What the last applied user theme wrote into the one background, font and font scale of the keyboard (see [ThemeOwnership]). */
    const val PREF_THEME_OWNED = "mk_theme_owned"

    private val random = SecureRandom()

    fun selectedId(context: Context): String? {
        val prefs = context.prefs()
        val userIds = userThemes(prefs).map { it.id }
        return ThemeSelection.selectedId(
            prefs.getString(Settings.PREF_THEME_COLORS, Defaults.PREF_THEME_COLORS)!!,
            prefs.getString(Settings.PREF_THEME_COLORS_NIGHT, Defaults.PREF_THEME_COLORS_NIGHT)!!,
            prefs.getBoolean(Settings.PREF_THEME_DAY_NIGHT, Defaults.PREF_THEME_DAY_NIGHT),
        ) { it in userIds }
    }

    fun favorites(context: Context): List<String> =
        ThemeSelection.decodeFavorites(context.prefs().getString(Settings.PREF_FAVORITE_THEMES, Defaults.PREF_FAVORITE_THEMES))

    /** Toggles the star of [id] and returns the new favourites. */
    fun toggleFavorite(context: Context, id: String): List<String> {
        val new = ThemeSelection.toggleFavorite(favorites(context), id)
        context.prefs().edit { putString(Settings.PREF_FAVORITE_THEMES, ThemeSelection.encodeFavorites(new)) }
        return new
    }

    // ---- the themes the user made ----

    /** Called while the keyboard colours are read, so it only reads the preferences. */
    @JvmStatic
    fun userThemes(prefs: SharedPreferences): List<UserTheme> = UserThemes.decode(prefs.getString(PREF_USER_THEMES, null))

    fun userThemes(context: Context): List<UserTheme> = userThemes(context.prefs())

    @JvmStatic
    fun userTheme(prefs: SharedPreferences, id: String): UserTheme? =
        if (UserThemes.isUserId(id)) userThemes(prefs).firstOrNull { it.id == id } else null

    fun newThemeId(context: Context): String =
        UserThemes.newId(userThemes(context).map { it.id }) { random.nextInt() }

    fun randomInt(): Int = random.nextInt()

    /**
     * Saves [theme] as a new or changed theme. [rendered] is the finished background of a photo theme, which is written
     * to the theme's file. If the theme is the one in use, it is applied again so the keyboard shows the change.
     */
    fun saveUserTheme(context: Context, theme: UserTheme, rendered: Bitmap?) {
        val old = userThemes(context).firstOrNull { it.id == theme.id }
        if (rendered != null) ThemeBitmaps.saveRendered(context, theme.id, rendered)
        else if (theme.background !is ThemeBackground.Photo) ThemeBitmaps.renderedFile(context, theme.id).delete()
        val oldSource = (old?.background as? ThemeBackground.Photo)?.source
        if (oldSource != null && oldSource != (theme.background as? ThemeBackground.Photo)?.source) ThemeBitmaps.sourceFile(context, oldSource).delete()
        val wasSelected = selectedId(context) == theme.id
        val updated = UserThemes.upsert(userThemes(context), theme)
        context.prefs().edit { putString(PREF_USER_THEMES, UserThemes.encode(updated)) }
        ThemeBitmaps.deleteUnusedSources(context, updated)
        if (wasSelected) apply(context, UserThemes.choice(theme))
    }

    /** Deletes a theme of the user with its pictures. If it is in use, the automatic theme takes its place first. */
    fun deleteUserTheme(context: Context, id: String) {
        val theme = userThemes(context).firstOrNull { it.id == id } ?: return
        if (selectedId(context) == id) apply(context, MindfulThemes.all.first())
        val remaining = UserThemes.remove(userThemes(context), id)
        context.prefs().edit {
            putString(PREF_USER_THEMES, UserThemes.encode(remaining))
            putString(Settings.PREF_FAVORITE_THEMES, ThemeSelection.encodeFavorites(favorites(context) - id))
        }
        ThemeBitmaps.deleteFilesOf(context, theme)
    }

    /** All themes: the ones the user made (newest first), then the built-in ones. */
    fun allChoices(context: Context): List<ThemeChoice> = userThemes(context).map(UserThemes::choice) + MindfulThemes.all

    /** All themes, favourites first. */
    fun sortedChoices(context: Context): List<ThemeChoice> = ThemeSelection.sorted(allChoices(context), favorites(context))

    /** The shorter list shown on the keyboard itself (see [ThemeSections.forKeyboard]). */
    fun keyboardChoices(context: Context): List<ThemeChoice> = ThemeSections.forKeyboard(allChoices(context), favorites(context))

    /**
     * Writes the preferences of [choice] and redraws the keyboard. A user theme also sets the background, font and font size it made.
     * Goes through [ThemeAccess]; returns false and changes nothing if the theme may not be applied ([owned]: the user has bought it).
     */
    @JvmOverloads
    fun apply(context: Context, choice: ThemeChoice, owned: Boolean = false): Boolean {
        if (!ThemeAccess.canApply(choice, owned)) return false // MindfulKey: the one paywall switch
        val prefs = context.prefs()
        val plan = AssetPlan.forApplying(ThemeOwnership.decode(prefs.getString(PREF_THEME_OWNED, null)), choice.userTheme)
        applyAssets(context, plan, choice.userTheme)
        val changes = ThemeSelection.changesFor(choice)
        prefs.edit {
            putString(Settings.PREF_THEME_COLORS, changes.colors)
            putString(Settings.PREF_THEME_COLORS_NIGHT, changes.colorsNight)
            changes.dayNight?.let { putBoolean(Settings.PREF_THEME_DAY_NIGHT, it) }
            changes.style?.let { putString(Settings.PREF_THEME_STYLE, it) }
            changes.borders?.let { putBoolean(Settings.PREF_THEME_KEY_BORDERS, it) }
            changes.sound?.let { putString(Settings.PREF_KEYPRESS_SOUND, it) }
            changes.effect?.let { putString(Settings.PREF_TOUCH_EFFECT, it) }
            plan.scale?.let { putFloat(Settings.PREF_FONT_SCALE, it) }
            putString(PREF_THEME_OWNED, plan.owned.encode())
        }
        KeyboardSwitcher.getInstance().setThemeNeedsReload()
        return true
    }

    private fun applyAssets(context: Context, plan: AssetPlan, theme: UserTheme?) {
        if (plan.background != SlotAction.KEEP) {
            // MindfulKey: drawn or decoded once for both files (a painting is a big picture)
            val bitmap = if (plan.background == SlotAction.WRITE && theme != null) ThemeBitmaps.backgroundFor(context, theme) else null
            for (night in listOf(false, true)) {
                Settings.getCustomBackgroundFile(context, night, true).delete() // an image for landscape would win over ours
                val file = Settings.getCustomBackgroundFile(context, night, false)
                file.delete()
                if (bitmap != null) file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            }
            Settings.clearCachedBackgroundImages()
        }
        if (plan.font != SlotAction.KEEP) {
            val file = Settings.getCustomFontFile(context)
            file.delete()
            val font = theme?.let { ThemeFonts.byId(it.fontId) }
            if (plan.font == SlotAction.WRITE && font != null && font.resId != 0) {
                context.resources.openRawResource(font.resId).use { input -> file.outputStream().use { input.copyTo(it) } }
            }
            KeyboardTypeface.clearCache()
        }
    }
}
