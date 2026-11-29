// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.latin.App
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.sync.LearnedWordsSync
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "Xoá từ đã học" must leave a mark that the sync of learned words can see, and the mark must survive "Thiết lập lại cài đặt". */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowInputMethodManager2::class])
class SettingsResetSyncTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext<App>()

    private fun clean() = ctx.prefs().edit { clear() }

    @Test fun deletingLearnedWordsRecordsWhen() {
        clean()
        assertEquals(0L, LearnedWordsSync.resetEpoch(ctx))
        val before = System.currentTimeMillis()
        SettingsReset.deleteLearnedWords(ctx)
        val epoch = LearnedWordsSync.resetEpoch(ctx)
        assertTrue(epoch >= before && epoch <= System.currentTimeMillis(), "epoch $epoch")
    }

    @Test fun resetEpochNeverGoesBack() {
        clean()
        LearnedWordsSync.recordReset(ctx, 5_000)
        LearnedWordsSync.recordReset(ctx, 3_000)
        assertEquals(5_000L, LearnedWordsSync.resetEpoch(ctx))
    }

    @Test fun resetAllKeepsTheMarkEvenWhenSettingsGoBackToDefaults() {
        clean()
        LearnedWordsSync.recordReset(ctx, 7_000)
        LearnedWordsSync.setEnabled(ctx, true)
        SettingsReset.resetAll(ctx, deletePersonalData = false)
        assertEquals(7_000L, LearnedWordsSync.resetEpoch(ctx))
        assertEquals(false, LearnedWordsSync.isEnabled(ctx)) // the setting itself goes back to "off"
    }

    @Test fun resetAllWithDeleteStampsTheDeleteAndKeepsIt() {
        clean()
        val before = System.currentTimeMillis()
        SettingsReset.resetAll(ctx, deletePersonalData = true)
        assertTrue(LearnedWordsSync.resetEpoch(ctx) >= before)
        assertTrue(Settings.PREF_SYNC_RESET_EPOCH in SettingsReset.bookkeepingKeys)
    }
}
