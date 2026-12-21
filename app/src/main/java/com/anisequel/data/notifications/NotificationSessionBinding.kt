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
}
