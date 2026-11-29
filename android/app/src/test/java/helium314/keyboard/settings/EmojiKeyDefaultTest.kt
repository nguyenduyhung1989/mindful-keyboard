// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On a fresh install the emoji button is always visible at the edge of the suggestion strip, and also in the toolbar. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class EmojiKeyDefaultTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()

    @Test fun emojiIsPinnedAndInTheToolbarByDefault() {
        ctx.prefs().edit { remove(Settings.PREF_PINNED_TOOLBAR_KEYS); remove(Settings.PREF_TOOLBAR_KEYS) }
        assertEquals(listOf(ToolbarKey.EMOJI), getPinnedToolbarKeys(ctx.prefs()))
        assertTrue(ToolbarKey.EMOJI in getEnabledToolbarKeys(ctx.prefs()))
    }
}
