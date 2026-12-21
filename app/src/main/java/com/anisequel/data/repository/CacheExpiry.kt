package com.anisequel.data.repository

/**
 * Whether a cache entry stamped [storedAtMillis] is outside [ttlMillis] at [nowMillis].
 *
 * A stamp in the future is expired, not fresh. The old check was
 * `nowMillis - storedAtMillis > ttlMillis`: on a device whose clock moved back
 * between the write and the read - or with a snapshot edited or restored with a
 * later timestamp - that difference is negative and the entry stays "fresh"
 * forever, which is the one failure a cache exists to prevent. Treating a future
 * stamp as expired also closes the overflow case where subtracting a huge
 * negative stamp wraps around to a small positive age.
 *
 * The boundary is closed at exactly [ttlMillis], matching the repository's
 * long-standing caches: an entry written `ttlMillis` ago is still valid, one
 * millisecond past it is not.
 */
internal fun isCacheEntryExpired(
    nowMillis: Long,
    storedAtMillis: Long,
    ttlMillis: Long
): Boolean {
    if (storedAtMillis > nowMillis) return true
    val age = nowMillis - storedAtMillis
    return age < 0L || age > ttlMillis
}
