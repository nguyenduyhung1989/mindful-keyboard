// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.edit
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock

/** What a run of the sync (or of deleting the copy in Google Drive) ended with. */
sealed interface SyncResult {
    data object Done : SyncResult
    /** Another run is still going. */
    data object Busy : SyncResult
    data class Failed(val failure: SyncFailure) : SyncResult
}

/** What the settings screen shows, read from the preferences. */
data class SyncStatus(val enabled: Boolean, val lastSuccessMillis: Long, val lastFailure: SyncFailure?)

/**
 * The sync of the learned words through the user's Google Drive: the preferences, the schedule and the runs.
 * The network is only used from here, only when the user turned the sync on (or taps a button on its screen),
 * and only to send or fetch the learned words.
 */
object LearnedWordsSync {
    private const val TAG = "LearnedWordsSync"

    private val runLock = ReentrantLock()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> get() = _running

    private val executor: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "LearnedWordsSync").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    }

    fun isEnabled(context: Context): Boolean = context.prefs().getBoolean(Settings.PREF_SYNC_LEARNED_WORDS, Defaults.PREF_SYNC_LEARNED_WORDS)

    fun setEnabled(context: Context, enabled: Boolean) = context.prefs().edit { putBoolean(Settings.PREF_SYNC_LEARNED_WORDS, enabled) }

    fun status(context: Context): SyncStatus {
        val prefs = context.prefs()
        return SyncStatus(
            enabled = isEnabled(context),
            lastSuccessMillis = prefs.getLong(Settings.PREF_SYNC_LAST_SUCCESS, Defaults.PREF_SYNC_LAST_SUCCESS),
            lastFailure = failureOf(prefs.getString(Settings.PREF_SYNC_LAST_FAILURE, Defaults.PREF_SYNC_LAST_FAILURE)),
        )
    }

    /** The time of the last "delete learned words" this phone did or learned about from Google Drive. 0 = never. */
    fun resetEpoch(context: Context): Long = context.prefs().getLong(Settings.PREF_SYNC_RESET_EPOCH, Defaults.PREF_SYNC_RESET_EPOCH)

    /** Called when the user deletes the learned words: remembers when, so that the delete is not undone by the sync. */
    fun recordReset(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.prefs().edit { putLong(Settings.PREF_SYNC_RESET_EPOCH, maxOf(nowMillis, resetEpoch(context))) }
    }

    /** Remembers what went wrong for the settings screen; null clears it. */
    fun recordFailure(context: Context, failure: SyncFailure?) {
        context.prefs().edit { putString(Settings.PREF_SYNC_LAST_FAILURE, failure?.name ?: Defaults.PREF_SYNC_LAST_FAILURE) }
    }

    /** Called when the keyboard is closed. Starts a sync on a background thread when it is time and everything is in place. */
    @JvmStatic
    fun onKeyboardClosed(context: Context) {
        val appContext = context.applicationContext ?: return
        if (_running.value || !isDueNow(appContext)) return
        // asked again inside the task: two closes in a row must not queue two syncs
        executor.execute { if (isDueNow(appContext)) syncNow(appContext) }
    }

    /** Sync is on, personal suggestions are on, the schedule says it is time, and there is a network. Cheap: only reads preferences. */
    private fun isDueNow(context: Context): Boolean {
        val prefs = context.prefs()
        if (!isEnabled(context)) return false
        if (!prefs.getBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, Defaults.PREF_KEY_USE_PERSONALIZED_DICTS)) return false
        val status = status(context)
        val due = SyncSchedule.isDue(
            enabled = true,
            nowMillis = System.currentTimeMillis(),
            lastSuccessMillis = status.lastSuccessMillis,
            lastAttemptMillis = prefs.getLong(Settings.PREF_SYNC_LAST_ATTEMPT, Defaults.PREF_SYNC_LAST_ATTEMPT),
            lastFailure = status.lastFailure,
        )
        return due && isOnline(context)
    }

    /** Syncs now, on the calling thread, which must not be the main thread. The result is also saved for the settings screen. */
    fun syncNow(context: Context): SyncResult = guarded(context) { appContext ->
        val engine = SyncEngine(UserHistoryLearnedWordsStore(appContext), DriveAppDataStore(GoogleAuthorizer.accessTokenBlocking(appContext)))
        val outcome = engine.sync { resetEpoch(appContext) }
        val now = System.currentTimeMillis()
        appContext.prefs().edit {
            putLong(Settings.PREF_SYNC_RESET_EPOCH, maxOf(outcome.resetEpochMillis, resetEpoch(appContext)))
            putLong(Settings.PREF_SYNC_LAST_SUCCESS, now)
            putString(Settings.PREF_SYNC_LAST_FAILURE, Defaults.PREF_SYNC_LAST_FAILURE)
        }
    }

    /** Deletes the copy in Google Drive, on the calling thread (not the main thread). The words on this phone stay. */
    fun deleteRemoteCopy(context: Context): SyncResult = guarded(context) { appContext ->
        SyncEngine(UserHistoryLearnedWordsStore(appContext), DriveAppDataStore(GoogleAuthorizer.accessTokenBlocking(appContext))).deleteRemote()
    }

    private fun guarded(context: Context, work: (Context) -> Unit): SyncResult {
        val appContext = context.applicationContext ?: context
        if (!runLock.tryLock()) return SyncResult.Busy
        _running.value = true
        try {
            appContext.prefs().edit { putLong(Settings.PREF_SYNC_LAST_ATTEMPT, System.currentTimeMillis()) }
            work(appContext)
            return SyncResult.Done
        } catch (e: SyncException) {
            Log.w(TAG, "sync stopped: ${e.failure} ${e.message}")
            recordFailure(appContext, e.failure)
            return SyncResult.Failed(e.failure)
        } catch (e: Exception) {
            Log.w(TAG, "sync failed: ${e.javaClass.simpleName}")
            recordFailure(appContext, SyncFailure.OTHER)
            return SyncResult.Failed(SyncFailure.OTHER)
        } finally {
            _running.value = false
            runLock.unlock()
        }
    }

    private fun failureOf(name: String?): SyncFailure? = SyncFailure.entries.firstOrNull { it.name == name }

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= 23) {
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            manager.activeNetworkInfo?.isConnected == true
        }
    }
}
