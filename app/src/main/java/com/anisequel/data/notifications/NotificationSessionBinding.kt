package com.anisequel.data.notifications

import java.security.MessageDigest

/**
 * Binds the remembered active account to the token it was recorded with.
 *
 * The worker used to trust `active_account_id` on its own. After a token was
 * replaced (a different account signed in, or storage was rekeyed) the worker
 * could read the previous account's cursor and save the new session's delivery
 * under that old account. A digest is enough for that check and never writes
 * the bearer token into the alert DataStore.
 */
internal object NotificationSessionBinding {

    fun fingerprint(token: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte ->
                (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
            }

    fun accountIdForFingerprint(
        storedAccountId: Int?,
        storedFingerprint: String?,
        currentFingerprint: String
    ): Int? {
        if (storedAccountId == null || storedFingerprint.isNullOrBlank()) return null
        return storedAccountId.takeIf { storedFingerprint == currentFingerprint }
    }

    /**
     * Whether the tray must be cleared before [currentAccountId] becomes the
     * active account.
     *
     * [lastAccountInProcess] catches a switch while the app stayed alive;
     * [storedAccountId] catches one that happened while the process was dead,
     * where the composition-only value starts null and used to leave the old
     * account's notifications in the tray. A tap on one of those would mark its
     * ids read on the new account. When nothing has been recorded yet any owned
     * tray entry is untrustworthy for the same reason, so it is cleared too.
     */
    fun shouldClearPostedAlerts(
        lastAccountInProcess: Int?,
        storedAccountId: Int?,
        currentAccountId: Int
    ): Boolean {
        if (lastAccountInProcess != null && lastAccountInProcess != currentAccountId) {
            return true
        }
        return storedAccountId == null || storedAccountId != currentAccountId
    }
}
