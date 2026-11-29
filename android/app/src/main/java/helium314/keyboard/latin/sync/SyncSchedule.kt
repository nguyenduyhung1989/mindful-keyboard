// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.sync

import java.util.concurrent.TimeUnit

/** When the keyboard may sync by itself (after it was closed). The "Đồng bộ ngay" button ignores this. */
object SyncSchedule {
    val SUCCESS_INTERVAL_MILLIS = TimeUnit.HOURS.toMillis(6)
    val RETRY_INTERVAL_MILLIS = TimeUnit.MINUTES.toMillis(15)

    /** Problems only the user can fix on the settings screen: the keyboard does not try again by itself. */
    private val NEEDS_THE_USER = setOf(SyncFailure.NEEDS_SIGN_IN, SyncFailure.NOT_ALLOWED, SyncFailure.NOT_AVAILABLE, SyncFailure.BAD_REMOTE_DATA)

    /**
     * @param lastFailure what went wrong the last time, null if it worked
     * Times are milliseconds since 1970; 0 means "never". A clock that went back counts as "due".
     */
    fun isDue(enabled: Boolean, nowMillis: Long, lastSuccessMillis: Long, lastAttemptMillis: Long, lastFailure: SyncFailure?): Boolean {
        if (!enabled) return false
        if (lastFailure != null) {
            if (lastFailure in NEEDS_THE_USER) return false
            return elapsed(nowMillis, lastAttemptMillis) >= RETRY_INTERVAL_MILLIS
        }
        return elapsed(nowMillis, lastSuccessMillis) >= SUCCESS_INTERVAL_MILLIS
    }

    private fun elapsed(now: Long, since: Long): Long = if (since <= 0 || since > now) Long.MAX_VALUE else now - since
}

/** What the Google sign-in and Drive report, as a [SyncFailure]. The numbers are the status codes of Google Play services. */
object GoogleStatus {
    private const val SERVICE_MISSING = 1
    private const val SERVICE_VERSION_UPDATE_REQUIRED = 2
    private const val SERVICE_DISABLED = 3
    private const val SIGN_IN_REQUIRED = 4
    private const val INVALID_ACCOUNT = 5
    private const val RESOLUTION_REQUIRED = 6
    private const val NETWORK_ERROR = 7
    private const val SERVICE_INVALID = 9
    private const val DEVELOPER_ERROR = 10
    private const val INTERRUPTED = 14
    private const val TIMEOUT = 15
    private const val CANCELED = 16
    private const val API_NOT_CONNECTED = 17
    private const val SIGN_IN_FAILED = 12500
    private const val SIGN_IN_CANCELLED = 12501

    fun failureOf(statusCode: Int): SyncFailure = when (statusCode) {
        DEVELOPER_ERROR, SIGN_IN_FAILED -> SyncFailure.NOT_ALLOWED
        NETWORK_ERROR, TIMEOUT, INTERRUPTED -> SyncFailure.NO_NETWORK
        SIGN_IN_REQUIRED, RESOLUTION_REQUIRED, INVALID_ACCOUNT, CANCELED, SIGN_IN_CANCELLED -> SyncFailure.NEEDS_SIGN_IN
        SERVICE_MISSING, SERVICE_VERSION_UPDATE_REQUIRED, SERVICE_DISABLED, SERVICE_INVALID, API_NOT_CONNECTED -> SyncFailure.NOT_AVAILABLE
        else -> SyncFailure.OTHER
    }
}
