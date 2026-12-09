package com.anisequel

import com.anisequel.data.diagnostics.AnimeThemesStats
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme-loading counters behind the session report.
 *
 * Two promises are pinned here. Measurement is consent-gated: with the
 * diagnostics switch off nothing is retained, because the report exists
 * only under the switch that arms it. And the section carries numbers
 * only - no title id, no title, no content - so a shared report describes
 * how the feature ran without saying what was opened.
 */
class AnimeThemesStatsTest {

    @After
    fun disarm() {
        AnimeThemesStats.setRecording(false)
    }

    @Test
    fun `nothing is recorded while diagnostics are off`() {
        AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.MEMORY)
        AnimeThemesStats.recordFetch(
            outcome = AnimeThemesStats.Outcome.COMPLETE,
            attempts = 1,
            httpCode = 200,
            responseBytes = 1024,
            durationMillis = 900L
        )

        assertFalse(AnimeThemesStats.isRecording())
        assertEquals("", AnimeThemesStats.section())
    }

    @Test
    fun `an armed session reports sources outcomes and costs`() {
        AnimeThemesStats.setRecording(true)
        AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.MEMORY)
        AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.DISK)
        AnimeThemesStats.recordDiskRead(12L)
        AnimeThemesStats.recordFetch(
            outcome = AnimeThemesStats.Outcome.COMPLETE,
            attempts = 3,
            httpCode = 200,
            responseBytes = 2_851,
            durationMillis = 1_343L
        )
        AnimeThemesStats.recordFetch(
            outcome = AnimeThemesStats.Outcome.PARTIAL,
            attempts = 1,
            httpCode = 200,
            responseBytes = 900,
            durationMillis = 400L
        )
        AnimeThemesStats.recordFetch(
            outcome = AnimeThemesStats.Outcome.FAILED_PERMANENT,
            attempts = 1,
            httpCode = 400,
            responseBytes = 0,
            durationMillis = 120L
        )
        AnimeThemesStats.recordCacheWrite(success = true, durationMillis = 30L)
        AnimeThemesStats.recordCacheWrite(success = false, durationMillis = 0L)

        val section = AnimeThemesStats.section()
        assertTrue(section.contains("Served from memory: 1 · disk: 1 · network fetches: 3"))
        assertTrue(section.contains("partial: 1"))
        assertTrue(section.contains("failed permanent: 1"))
        assertTrue(section.contains("Retries spent: 2"))
        assertTrue(section.contains("slowest: 1343ms"))
        assertTrue(section.contains("Response bytes received: 3751"))
        assertTrue(section.contains("Cache writes: 1 (1 failed)"))
    }

    @Test
    fun `disarming clears what was measured`() {
        AnimeThemesStats.setRecording(true)
        AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.MEMORY)
        assertTrue(AnimeThemesStats.section().isNotBlank())

        AnimeThemesStats.setRecording(false)
        assertEquals("", AnimeThemesStats.section())
    }
}
