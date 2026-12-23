package com.anisequel

import com.anisequel.domain.notices.RateLimitCooldown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure half of the rate-limit countdown.
 *
 * The toast's countdown is the one place the reader is told how long retrying
 * will fail, so the arithmetic behind what it shows is pinned without a device:
 * the fallback wait, the clock format, ceiling seconds and the tick boundary.
 */
class RateLimitCooldownTest {

    @Test
    fun `missing or non-positive waits use the shared fallback`() {
        assertEquals(60, RateLimitCooldown.waitSeconds(null))
        assertEquals(60, RateLimitCooldown.waitSeconds(0))
        assertEquals(60, RateLimitCooldown.waitSeconds(-5))
        assertEquals(42, RateLimitCooldown.waitSeconds(42))
    }

    @Test
    fun `seconds round up so zero never shows while time remains`() {
        assertEquals(0, RateLimitCooldown.remainingSeconds(0))
        assertEquals(1, RateLimitCooldown.remainingSeconds(1))
        assertEquals(1, RateLimitCooldown.remainingSeconds(999))
        assertEquals(1, RateLimitCooldown.remainingSeconds(1_000))
        assertEquals(2, RateLimitCooldown.remainingSeconds(1_001))
    }

    @Test
    fun `clock formats minutes and pads seconds`() {
        assertEquals("0:00", RateLimitCooldown.formatClock(0))
        assertEquals("0:07", RateLimitCooldown.formatClock(7))
        assertEquals("0:47", RateLimitCooldown.formatClock(47))
        assertEquals("1:00", RateLimitCooldown.formatClock(60))
        assertEquals("2:05", RateLimitCooldown.formatClock(125))
        assertEquals("0:00", RateLimitCooldown.formatClock(-3))
    }

    @Test
    fun `progress is remaining over total and stays in range`() {
        assertEquals(1f, RateLimitCooldown.progress(60_000, 60_000), 0.0001f)
        assertEquals(0.5f, RateLimitCooldown.progress(30_000, 60_000), 0.0001f)
        assertEquals(0f, RateLimitCooldown.progress(0, 60_000), 0.0001f)
        assertEquals(0f, RateLimitCooldown.progress(10_000, 0), 0.0001f)
        assertEquals(1f, RateLimitCooldown.progress(90_000, 60_000), 0.0001f)
    }

    @Test
    fun `tick delay lands on the next second boundary`() {
        assertEquals(
            "a report 300ms into a second waits 700ms for the boundary",
            700L,
            RateLimitCooldown.nextTickDelayMillis(
                deadlineMillis = 60_000L,
                nowMillis = 300L
            )
        )
        assertEquals(
            "landing exactly on a boundary waits the full second rather than spinning",
            1_000L,
            RateLimitCooldown.nextTickDelayMillis(
                deadlineMillis = 60_000L,
                nowMillis = 1_000L
            )
        )
        assertEquals(
            0L,
            RateLimitCooldown.nextTickDelayMillis(
                deadlineMillis = 1_000L,
                nowMillis = 1_000L
            )
        )
    }

    @Test
    fun `a later report extends an active cooldown but never shortens it`() {
        val active = 61_000L
        assertEquals(
            "a longer wait extends the deadline",
            100_500L,
            RateLimitCooldown.mergedDeadline(
                activeDeadlineMillis = active,
                nowMillis = 40_500L,
                retryAfterSeconds = 60
            )
        )
        assertEquals(
            "a shorter wait leaves the active countdown alone",
            active,
            RateLimitCooldown.mergedDeadline(
                activeDeadlineMillis = active,
                nowMillis = 40_500L,
                retryAfterSeconds = 10
            )
        )
    }

    @Test
    fun `a report after the episode ended starts a fresh deadline`() {
        val now = 70_000L
        val merged = RateLimitCooldown.mergedDeadline(
            activeDeadlineMillis = 61_000L,
            nowMillis = now,
            retryAfterSeconds = 15
        )
        assertEquals(now + 15_000L, merged)
        assertTrue(merged > now)
    }
}
