// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Asks Google for permission to use the hidden app folder of the user's Drive (scope drive.appdata, nothing else).
 * The screen shows Google's own dialog when it is needed; the background sync only asks quietly and, if Google wants the
 * user to do something, stops with [SyncFailure.NEEDS_SIGN_IN] instead of showing anything over the keyboard.
 */
object GoogleAuthorizer {
    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DriveAppDataStore.SCOPE))).build()

    /** The failure to tell the user about, for what a Google call threw. */
    fun failureOf(t: Throwable): SyncFailure = when (t) {
        is ApiException -> GoogleStatus.failureOf(t.statusCode)
        is TimeoutException -> SyncFailure.NO_NETWORK
        else -> SyncFailure.OTHER
    }

    /** An access token without showing anything. For a background thread only; throws [SyncException]. */
    fun accessTokenBlocking(context: Context): String {
        try {
            val result = Tasks.await(Identity.getAuthorizationClient(context).authorize(request()), TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (result.hasResolution()) throw SyncException(SyncFailure.NEEDS_SIGN_IN, "Google wants the user to sign in again")
            return result.accessToken ?: throw SyncException(SyncFailure.NEEDS_SIGN_IN, "Google gave no access")
        } catch (e: ExecutionException) {
            val cause = e.cause ?: e
            throw SyncException(failureOf(cause), "Google sign-in failed: ${cause.javaClass.simpleName} ${(cause as? ApiException)?.statusCode ?: ""}", cause)
        } catch (e: TimeoutException) {
            throw SyncException(SyncFailure.NO_NETWORK, "Google sign-in took too long", e)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw SyncException(SyncFailure.OTHER, "Interrupted", e)
        }
    }

    private const val TIMEOUT_SECONDS = 60L
}
