// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import helium314.keyboard.latin.R
import helium314.keyboard.latin.sync.GoogleAuthorizer
import helium314.keyboard.latin.sync.LearnedWordsSync
import helium314.keyboard.latin.sync.SyncFailure
import helium314.keyboard.latin.sync.SyncResult
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ConfirmationDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Key of the row in the typing settings that opens this screen. */
const val SYNC_LEARNED_WORDS_SETTING_KEY = "sync_learned_words_screen"

/** "Đồng bộ gợi ý từ": keeps the words the keyboard learned the same on all phones of the user, through their Google Drive. */
@Composable
fun SyncScreen(onClickBack: () -> Unit) {
    SearchScreen(
        onClickBack = onClickBack,
        title = { Text(stringResource(R.string.sync_row_title)) },
        filteredItems = { emptyList<Unit>() },
        itemContent = { },
        icon = { }, // nothing to search here
        content = { SyncContent(Modifier.verticalScroll(rememberScrollState())) },
    )
}

@Composable
private fun SyncContent(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val running by LearnedWordsSync.running.collectAsState()
    var version by remember { mutableIntStateOf(0) } // changed after every action, to read the saved status again
    var signingIn by remember { mutableStateOf(false) }
    var afterSignIn by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    val status = remember(version, running) { LearnedWordsSync.status(ctx) }
    val busy = running || signingIn

    fun fail(failure: SyncFailure) {
        LearnedWordsSync.recordFailure(ctx, failure)
        version++
    }

    fun syncNow() {
        scope.launch {
            withContext(Dispatchers.IO) { LearnedWordsSync.syncNow(ctx) }
            version++
        }
    }

    fun signedIn() {
        signingIn = false
        val next = afterSignIn
        afterSignIn = null
        LearnedWordsSync.recordFailure(ctx, null)
        version++
        next?.invoke()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            signingIn = false
            afterSignIn = null
            fail(SyncFailure.NEEDS_SIGN_IN)
            return@rememberLauncherForActivityResult
        }
        try {
            Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(result.data)
            signedIn()
        } catch (e: ApiException) {
            signingIn = false
            afterSignIn = null
            fail(GoogleAuthorizer.failureOf(e))
        }
    }

    /** Google's own dialog, only here on the screen and never over the keyboard. */
    fun signIn(then: () -> Unit) {
        val activity = ctx.findActivity()
        if (activity == null) {
            fail(SyncFailure.OTHER)
            return
        }
        signingIn = true
        afterSignIn = then
        Identity.getAuthorizationClient(activity).authorize(GoogleAuthorizer.request())
            .addOnSuccessListener { result ->
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    signedIn()
                }
            }
            .addOnFailureListener { e ->
                signingIn = false
                afterSignIn = null
                fail(GoogleAuthorizer.failureOf(e))
            }
    }

    fun turnOnAndSync() = signIn {
        LearnedWordsSync.setEnabled(ctx, true)
        syncNow()
    }

    fun deleteRemote(askToSignIn: Boolean = true) {
        scope.launch {
            val result = withContext(Dispatchers.IO) { LearnedWordsSync.deleteRemoteCopy(ctx) }
            when {
                result is SyncResult.Done -> Toast.makeText(ctx, R.string.sync_delete_remote_done, Toast.LENGTH_LONG).show()
                result is SyncResult.Failed && result.failure == SyncFailure.NEEDS_SIGN_IN && askToSignIn -> signIn { deleteRemote(askToSignIn = false) }
            }
            version++
        }
    }

    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.sync_explain), style = MaterialTheme.typography.bodyLarge)

        Text(statusText(status.enabled, status.lastSuccessMillis, status.lastFailure, running), style = MaterialTheme.typography.titleMedium)

        val failure = status.lastFailure
        if (failure != null && !running) {
            Text(stringResource(failureMessage(failure)), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
            // when sync is off, the big button below is the way to try again
            if (status.enabled) {
                val signInAgain = failure == SyncFailure.NEEDS_SIGN_IN
                Button(
                    onClick = { if (signInAgain) turnOnAndSync() else syncNow() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(if (signInAgain) R.string.sync_button_sign_in_again else R.string.sync_button_retry)) }
            }
        }

        if (!status.enabled) {
            Button(onClick = { turnOnAndSync() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sync_button_sign_in))
            }
        } else {
            Button(onClick = { syncNow() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sync_button_sync_now))
            }
            OutlinedButton(
                onClick = {
                    LearnedWordsSync.setEnabled(ctx, false)
                    LearnedWordsSync.recordFailure(ctx, null)
                    version++
                    Toast.makeText(ctx, R.string.sync_turned_off_done, Toast.LENGTH_LONG).show()
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.sync_button_turn_off)) }
            Text(stringResource(R.string.sync_turn_off_note), style = MaterialTheme.typography.bodyMedium)
        }

        if (status.enabled || status.lastSuccessMillis > 0) {
            OutlinedButton(
                onClick = { showDeleteDialog = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.sync_button_delete_remote), color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showDeleteDialog) {
        ConfirmationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onConfirmed = { deleteRemote() },
            title = { Text(stringResource(R.string.sync_delete_remote_question)) },
            confirmButtonText = stringResource(R.string.sync_delete_remote_yes),
            cancelButtonText = stringResource(R.string.sync_delete_remote_no),
            content = { Text(stringResource(R.string.sync_delete_remote_message)) },
        )
    }
}

@Composable
private fun statusText(enabled: Boolean, lastSuccess: Long, failure: SyncFailure?, running: Boolean): String = when {
    running -> stringResource(R.string.sync_status_running)
    enabled && failure == SyncFailure.NEEDS_SIGN_IN -> stringResource(R.string.sync_status_needs_sign_in)
    !enabled && lastSuccess > 0 -> stringResource(R.string.sync_status_off)
    enabled && lastSuccess > 0 -> lastSyncText(lastSuccess)
    else -> stringResource(R.string.sync_status_never)
}

/** "Đã đồng bộ lúc 10:30 hôm nay" / "hôm qua" / "ngày 03/11/2026". */
@Composable
private fun lastSyncText(millis: Long): String {
    val time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(millis)) // 24 hours like "10:30", whatever language the phone uses
    return when {
        DateUtils.isToday(millis) -> stringResource(R.string.sync_status_done_today, time)
        isYesterday(millis) -> stringResource(R.string.sync_status_done_yesterday, time)
        else -> stringResource(R.string.sync_status_done_date, time, SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date(millis)))
    }
}

private fun isYesterday(millis: Long): Boolean {
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val day = Calendar.getInstance().apply { timeInMillis = millis }
    return day.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) && day.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
}

private fun failureMessage(failure: SyncFailure): Int = when (failure) {
    SyncFailure.NO_NETWORK -> R.string.sync_error_no_network
    SyncFailure.NEEDS_SIGN_IN -> R.string.sync_error_needs_sign_in
    SyncFailure.NOT_ALLOWED -> R.string.sync_error_not_allowed
    SyncFailure.SERVER -> R.string.sync_error_server
    SyncFailure.BAD_REMOTE_DATA -> R.string.sync_error_bad_data
    SyncFailure.LOCAL_NOT_READY -> R.string.sync_error_not_ready
    SyncFailure.CHANGED_DURING_SYNC -> R.string.sync_error_changed
    SyncFailure.LOCAL_WORDS_CHANGED -> R.string.sync_error_local_changed
    SyncFailure.NOT_AVAILABLE -> R.string.sync_error_not_available
    SyncFailure.OTHER -> R.string.sync_error_other
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
