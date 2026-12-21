package com.anisequel.data.notifications

import java.util.concurrent.TimeUnit
import okio.Buffer
import okio.BufferedSource

/** Ceiling for one notification artwork response. */
internal const val MAX_COVER_BYTES = 4L * 1024L * 1024L

/** The per-request timeout the image client already enforced. */
internal const val COVER_CALL_TIMEOUT_MILLIS = 8_000L

/**
 * Total time one delivery pass may spend fetching artwork.
 *
 * A tray check can hold several drafts; eight seconds each made a large group
 * outlast WorkManager's practical execution window before any alert posted.
 */
internal const val COVER_FETCH_BUDGET_MILLIS = 20_000L

/** The test post's id, shared with the owned-notification check. */
internal const val TEST_NOTIFICATION_ID = 2101

/**
 * Time left for one cover request, capped by the image client's own timeout.
 *
 * A non-positive answer means the pass's budget is spent and the alert should
 * post with text only.
 */
internal fun remainingCoverFetchMillis(
    deadlineNanos: Long,
    nowNanos: Long = System.nanoTime()
): Long = minOf(
    COVER_CALL_TIMEOUT_MILLIS,
    TimeUnit.NANOSECONDS.toMillis(deadlineNanos - nowNanos)
).coerceAtLeast(0L)

/**
 * Reads a response body without buffering more than [maxBytes].
 *
 * `ResponseBody.bytes()` reads an arbitrarily large CDN response before the
 * decoder can reject it. The known-length path rejects early; a chunked body is
 * read only one byte past the cap, which is enough to know it is oversized.
 */
internal fun readCappedBytes(
    source: BufferedSource,
    contentLength: Long,
    maxBytes: Long = MAX_COVER_BYTES
): ByteArray? {
    if (maxBytes < 0L || contentLength > maxBytes) return null
    val buffer = Buffer()
    while (buffer.size <= maxBytes) {
        val remaining = maxBytes + 1L - buffer.size
        if (remaining <= 0L) break
        if (source.read(buffer, remaining) == -1L) break
    }
    if (buffer.size > maxBytes) return null
    return buffer.readByteArray()
}

/** Runs one platform post, turning a mid-flight permission revocation into failed delivery. */
internal inline fun postNotificationSafely(block: () -> Unit): Boolean =
    try {
        block()
        true
    } catch (_: SecurityException) {
        false
    }

/** Canonical order for the ids carried by a tray alert and its tap payload. */
internal fun canonicalNotificationIds(ids: List<Int>): IntArray =
    ids.distinct().sorted().toIntArray()

/** Whether the tray's existing ids represent the same event set, in any order. */
internal fun notificationIdsMatch(stored: IntArray?, incoming: List<Int>): Boolean {
    if (stored == null) return false
    return stored.toSet() == incoming.toSet()
}

/**
 * Whether a tray entry belongs to AniSequel's alert/test pipeline.
 *
 * Older builds did not write the owned marker, but real alerts already carried
 * the group ids extra and test posts used a fixed id. Those two are enough to
 * recognise them without cancelling an unrelated notification another feature
 * might post later.
 */
internal fun isOwnedAlertNotification(
    id: Int,
    hasOwnedMarker: Boolean,
    carriesGroupIds: Boolean
): Boolean = hasOwnedMarker || carriesGroupIds || id == TEST_NOTIFICATION_ID
