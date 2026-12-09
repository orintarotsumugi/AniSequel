package com.anisequel

import com.anisequel.data.diagnostics.JankStats
import com.anisequel.data.diagnostics.WarningLog
import com.anisequel.data.diagnostics.buildSessionReport
import com.anisequel.data.diagnostics.buildSessionSections
import com.anisequel.data.diagnostics.jankHeadline
import com.anisequel.data.diagnostics.sessionHeadline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The frame-health arithmetic behind the session diagnostics.
 *
 * The Android driver (Choreographer, StrictMode) cannot run here, but every
 * number a report prints is decided in [JankStats] - and the mistakes worth
 * catching are arithmetic ones: a background return counted as the worst
 * stall of the session, drops counted per frame instead of per missed beat,
 * a warning log that grows until it OOMs the app it was watching.
 */
class JankStatsTest {

    private fun frame(stats: JankStats, millis: Long, at: Long = 1_700_000_000_000L): Boolean =
        stats.recordFrame(millis * 1_000_000, at)

    @Test
    fun `steady frames average their real rate with no drops`() {
        val stats = JankStats()
        repeat(60) { frame(stats, 8) }

        val snapshot = stats.snapshot()
        assertEquals(60, snapshot.frames)
        assertEquals(0, snapshot.droppedFrames)
        assertEquals(0, snapshot.severeFrames)
        assertEquals(0, snapshot.stalls)
        // 60 frames in 480ms is 125 fps of counted frame time.
        assertEquals(125.0, snapshot.averageFps, 0.001)
    }

    @Test
    fun `a hitch counts every missed beat, not one drop`() {
        val stats = JankStats()
        frame(stats, 100)

        val snapshot = stats.snapshot()
        // 100ms at a 16.7ms budget is six beats: first shown, the rest dropped.
        assertEquals(4, snapshot.droppedFrames)
        assertEquals(1, snapshot.severeFrames)
        assertEquals(100, snapshot.worstFrameMillis)
    }

    @Test
    fun `a quarter-second frame is a stall and says when`() {
        val stats = JankStats()
        assertFalse(frame(stats, 50))
        assertTrue(frame(stats, 300, at = 42_000L))

        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.stalls)
        assertEquals(42_000L, snapshot.worstStallAtMillis)
    }

    @Test
    fun `returning from the background is not the session's worst stall`() {
        val stats = JankStats()
        frame(stats, 16)
        // Six seconds with no frames is the app in the background, where
        // Choreographer produces nothing - counting it would make every
        // home-press return the headline event of the session.
        assertFalse(frame(stats, 6_000))

        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.frames)
        assertEquals(0, snapshot.stalls)
        assertEquals(1, snapshot.resumeGaps)
        assertEquals(16, snapshot.worstFrameMillis)
    }

    @Test
    fun `jank streaks measure the longest run, not the last one`() {
        val stats = JankStats()
        repeat(3) { frame(stats, 20) }
        frame(stats, 8)
        repeat(2) { frame(stats, 20) }
        frame(stats, 8)

        assertEquals(3, stats.snapshot().longestStreak)
    }

    @Test
    fun `an empty session headlines as nothing, not zeroes`() {
        assertEquals("", jankHeadline(JankStats().snapshot()))
    }

    @Test
    fun `the headline carries the numbers a lag report is opened for`() {
        val stats = JankStats()
        repeat(120) { frame(stats, 8) }
        frame(stats, 300, at = 1_700_000_000_000L)

        val headline = jankHeadline(stats.snapshot())
        assertTrue("fps missing from: $headline", headline.contains("fps"))
        assertTrue("stall count missing from: $headline", headline.contains("1 stall"))
        assertTrue("worst frame missing from: $headline", headline.contains("300ms"))
    }

    @Test
    fun `the session report carries header, frame health and warnings`() {
        val stats = JankStats()
        repeat(10) { frame(stats, 8) }
        frame(stats, 300, at = 1_700_000_000_000L)
        val warnings = listOf(
            com.anisequel.data.diagnostics.WarningEntry(1_700_000_000_000L, "Memory pressure: COMPLETE")
        )

        val report = buildSessionReport("AniSequel 2.9.9 (733) release", stats.snapshot(), warnings)
        assertTrue(report.startsWith("AniSequel 2.9.9 (733) release"))
        assertTrue("Session frame health" in report)
        assertTrue("Frames measured: 11" in report)
        assertTrue("Memory pressure: COMPLETE" in report)

        // The stored file's headline is its frames line, so the card can
        // summarise last session before this one measures anything.
        assertTrue(sessionHeadline(report).startsWith("Frames measured:"))
    }

    @Test
    fun `an unmeasured session renders no sections`() {
        assertEquals(
            "",
            buildSessionSections(JankStats().snapshot(), emptyList())
        )
        assertEquals(
            "header only",
            buildSessionReport("header only", JankStats().snapshot(), emptyList())
        )
    }

    @Test
    fun `the warning log is bounded and keeps the newest`() {
        val log = WarningLog(capacity = 3)
        repeat(5) { index -> log.add(index.toLong(), "warning $index") }

        val entries = log.entries()
        assertEquals(3, entries.size)
        assertEquals(listOf("warning 2", "warning 3", "warning 4"), entries.map { it.message })
    }

    @Test
    fun `reset returns the accumulator to an unmeasured session`() {
        val stats = JankStats()
        frame(stats, 300)
        stats.reset()

        val snapshot = stats.snapshot()
        assertEquals(0, snapshot.frames)
        assertEquals(0, snapshot.stalls)
        assertEquals(0.0, snapshot.averageFps, 0.001)
    }
}
