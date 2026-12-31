package com.anisequel

import com.anisequel.data.notifications.COVER_CALL_TIMEOUT_MILLIS
import com.anisequel.data.notifications.MAX_COVER_BYTES
import com.anisequel.data.notifications.NotificationSessionBinding
import com.anisequel.data.notifications.TEST_NOTIFICATION_ID
import com.anisequel.data.notifications.canonicalNotificationIds
import com.anisequel.data.notifications.isOwnedAlertNotification
import com.anisequel.data.notifications.notificationIdsMatch
import com.anisequel.data.notifications.postNotificationSafely
import com.anisequel.data.notifications.readCappedBytes
import com.anisequel.data.notifications.remainingCoverFetchMillis
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure guards for the notification failures that used to show up only on a device. */
class NotificationAlertGuardsTest {

    @Test
    fun `a revoked permission during a post becomes a failed delivery`() {
        assertTrue(postNotificationSafely { })
        assertFalse(postNotificationSafely { throw SecurityException("revoked") })
    }

    @Test
    fun `a non-permission failure from a post is not swallowed`() {
        val thrown = try {
            postNotificationSafely { throw IllegalStateException("bug") }
            null
        } catch (failure: Throwable) {
            failure
        }
        assertTrue(thrown is IllegalStateException)
    }

    @Test
    fun `cover bytes stop at the memory ceiling`() {
        assertEquals(4L * 1024L * 1024L, MAX_COVER_BYTES)
        val exact = ByteArray(16) { it.toByte() }
        assertArrayEquals(exact, readCappedBytes(Buffer().write(exact), exact.size.toLong(), 16))
        assertNull(readCappedBytes(Buffer().write(exact), -1L, 15))
        assertNull(readCappedBytes(Buffer().write(exact), exact.size.toLong() + 1, 16))
    }

    @Test
    fun `a chunked oversized cover is rejected without reading it all`() {
        val oversized = ByteArray(32) { 7 }
        val source = Buffer().write(oversized)
        assertNull(readCappedBytes(source, contentLength = -1L, maxBytes = 16))
    }

    @Test
    fun `cover fetch time is capped per call and by the pass deadline`() {
        assertEquals(
            COVER_CALL_TIMEOUT_MILLIS,
            remainingCoverFetchMillis(deadlineNanos = 60_000_000_000L, nowNanos = 0L)
        )
        assertEquals(
            3_000L,
            remainingCoverFetchMillis(deadlineNanos = 3_000_000_000L, nowNanos = 0L)
        )
        assertEquals(
            0L,
            remainingCoverFetchMillis(deadlineNanos = 1_000L, nowNanos = 2_000L)
        )
    }

    @Test
    fun `notification ids are canonical and compared as a set`() {
        assertArrayEquals(intArrayOf(1, 2, 3), canonicalNotificationIds(listOf(3, 1, 3, 2)))
        assertTrue(notificationIdsMatch(intArrayOf(2, 1), listOf(1, 2)))
        assertFalse(notificationIdsMatch(intArrayOf(2, 1), listOf(1, 3)))
        assertFalse(notificationIdsMatch(null, listOf(1)))
    }

    @Test
    fun `only owned notifications are selected for cancellation`() {
        assertTrue(isOwnedAlertNotification(TEST_NOTIFICATION_ID, false, false))
        assertTrue(isOwnedAlertNotification(42, true, false))
        assertTrue(isOwnedAlertNotification(42, false, true))
        assertFalse(isOwnedAlertNotification(42, false, false))
    }

    @Test
    fun `a tray from another or unknown account is cleared before the new session starts`() {
        // First sign-in with nothing recorded: any owned tray entry is stale.
        assertTrue(NotificationSessionBinding.shouldClearPostedAlerts(null, null, 7))

        // Cold start on the same account keeps its alerts.
        assertFalse(NotificationSessionBinding.shouldClearPostedAlerts(null, 7, 7))

        // Cold start after an account switch clears the old account's alerts.
        assertTrue(NotificationSessionBinding.shouldClearPostedAlerts(null, 7, 8))

        // Same-account token refresh is not an account switch.
        assertFalse(NotificationSessionBinding.shouldClearPostedAlerts(7, 7, 7))

        // In-process switch is still caught even if the store has not caught up.
        assertTrue(NotificationSessionBinding.shouldClearPostedAlerts(7, null, 8))
    }

    @Test
    fun `the active account is accepted only for the token it was recorded with`() {
        val first = NotificationSessionBinding.fingerprint("token-one")
        val second = NotificationSessionBinding.fingerprint("token-two")
        assertEquals(64, first.length)
        assertTrue(first.all { it in '0'..'9' || it in 'a'..'f' })
        assertFalse(first == second)

        assertEquals(
            7,
            NotificationSessionBinding.accountIdForFingerprint(7, first, first)
        )
        assertNull(NotificationSessionBinding.accountIdForFingerprint(7, first, second))
        assertNull(NotificationSessionBinding.accountIdForFingerprint(null, first, first))
        assertNull(NotificationSessionBinding.accountIdForFingerprint(7, null, first))
    }
}
