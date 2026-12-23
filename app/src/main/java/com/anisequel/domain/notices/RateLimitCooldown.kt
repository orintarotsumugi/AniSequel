package com.anisequel.domain.notices

/**
 * The arithmetic behind the in-app rate-limit countdown.
 *
 * Kept as a pure object rather than inside the toast's ViewModel so the parts
 * that can be wrong without a device - the fallback wait, the ceiling that keeps
 * "0:00" from showing while a second is still left, the `m:ss` clock and the
 * progress fraction - are a JVM test. The ViewModel then only owns the clock and
 * the compose state, not the rules.
 *
 * [FALLBACK_SECONDS] matches the fallback `AniListException` uses when a 429
 * arrives without a usable `Retry-After` header, so the notice and the retry
 * state never quote two different waits.
 */
object RateLimitCooldown {

    const val FALLBACK_SECONDS: Int = 60

    /** How long the notice stays up for a report, or the fallback when unknown. */
    fun waitSeconds(retryAfterSeconds: Int?): Int =
        retryAfterSeconds?.takeIf { it > 0 } ?: FALLBACK_SECONDS

    /** When the cooldown ends, given the moment the report arrived. */
    fun deadlineMillis(nowMillis: Long, retryAfterSeconds: Int?): Long =
        nowMillis + waitSeconds(retryAfterSeconds) * 1_000L

    /** Non-negative time left before the cooldown ends. */
    fun remainingMillis(deadlineMillis: Long, nowMillis: Long): Long =
        (deadlineMillis - nowMillis).coerceAtLeast(0L)

    /**
     * Whole seconds left, rounded up.
     *
     * Ceiling, not floor: at 0.4s left the reader should see `0:01`, not `0:00`
     * sitting there for another tick. The toast leaves at the same moment the
     * remaining time reaches zero, so `0:00` has no state to describe.
     */
    fun remainingSeconds(remainingMillis: Long): Int {
        if (remainingMillis <= 0L) return 0
        return ((remainingMillis + 999L) / 1_000L).toInt()
    }

    /** `m:ss`, independent of the device locale's digit grouping. */
    fun formatClock(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val minutes = safe / 60
        val remainder = safe % 60
        return "$minutes:${remainder.toString().padStart(2, '0')}"
    }

    /** Fraction of the episode still remaining, clamped to `0..1`. */
    fun progress(remainingMillis: Long, totalMillis: Long): Float {
        if (totalMillis <= 0L) return 0f
        return (remainingMillis.toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Delay until the displayed second actually changes.
     *
     * A fixed one-second delay drifts: the report lands 300ms after a second
     * boundary, so every tick is 300ms late and the countdown visibly falls a
     * whole second behind. Waiting only the fraction left in the current second
     * keeps the change on the boundary without spinning when it lands exactly
     * on one.
     */
    fun nextTickDelayMillis(deadlineMillis: Long, nowMillis: Long): Long {
        val remaining = remainingMillis(deadlineMillis, nowMillis)
        if (remaining <= 0L) return 0L
        val intoSecond = remaining % 1_000L
        return if (intoSecond == 0L) 1_000L else intoSecond
    }

    /**
     * The next deadline for an episode, and the deadline when none is running.
     *
     * A later accepted report may ask for a *longer* wait than the one already
     * on screen; it extends the episode rather than restarting it. A shorter
     * one is ignored, because the earlier promise to the reader is the one the
     * notice is already counting down and cutting it short would make the
     * countdown jump backwards. A report outside an active episode starts a new
     * one even when its wait is shorter than the old episode's wait.
     */
    fun mergedDeadline(
        activeDeadlineMillis: Long?,
        nowMillis: Long,
        retryAfterSeconds: Int?
    ): Long {
        val candidate = deadlineMillis(nowMillis, retryAfterSeconds)
        if (activeDeadlineMillis == null || activeDeadlineMillis <= nowMillis) {
            return candidate
        }
        return maxOf(activeDeadlineMillis, candidate)
    }
}
