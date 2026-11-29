// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.mindful

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.R
import helium314.keyboard.latin.mindful.ui.BreathingPanelView
import helium314.keyboard.latin.mindful.ui.MindfulStripUi
import helium314.keyboard.latin.suggestions.SuggestionStripView
import helium314.keyboard.latin.utils.prefs
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Builds the [MindfulCoordinator] for the keyboard service from the real clock, preferences, journal, scorer and views. */
object MindfulWiring {
    /** One policy for the whole process: its counters (nudges per hour, ...) must survive a restart of the keyboard service. */
    private val policy by lazy { MindfulPolicy() }

    @JvmStatic
    fun create(
        context: Context,
        stripSource: () -> SuggestionStripView?,
        inputViewSource: () -> View?,
        readText: () -> String?,
    ): MindfulCoordinator {
        val app = context.applicationContext
        val prefs = context.prefs()
        val handler = Handler(Looper.getMainLooper())
        val ui = MindfulStripUi(
            stripSource,
            { inputViewSource()?.findViewById<BreathingPanelView>(R.id.mindful_breathing_panel) },
            { KeyboardSwitcher.getInstance().mainKeyboardView?.let { if (it.isShown) it.height else 0 } ?: 0 },
        )
        return MindfulCoordinator(
            clock = System::currentTimeMillis,
            settings = { MindfulSettings.from(prefs) },
            lastCheckIn = { MindfulSettings.lastCheckInMillis(prefs) },
            markCheckIn = { MindfulSettings.markCheckIn(prefs, it) },
            readText = readText,
            timer = HandlerTimer(handler),
            background = backgroundExecutor(),
            mainThread = Executor { handler.post(it) },
            ui = ui,
            journal = { MoodJournal.getInstance(app).record(it) },
            loadScorer = { LexiconMoodScorer.fromAssets(app) },
            policy = policy,
        )
    }

    /** One low-priority thread that ends by itself when idle. */
    private fun backgroundExecutor(): Executor = ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, LinkedBlockingQueue()) { task ->
        Thread(task, "mindful").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }.apply { allowCoreThreadTimeOut(true) }

    private class HandlerTimer(private val handler: Handler) : MindfulTimer {
        private val tokens = HashMap<Int, Any>() // main thread only

        override fun postDelayed(key: Int, delayMillis: Long, action: Runnable) {
            val token = tokens.getOrPut(key) { Any() }
            handler.removeCallbacksAndMessages(token)
            handler.postAtTime(action, token, SystemClock.uptimeMillis() + delayMillis)
        }

        override fun cancel(key: Int) {
            tokens[key]?.let { handler.removeCallbacksAndMessages(it) }
        }
    }
}
