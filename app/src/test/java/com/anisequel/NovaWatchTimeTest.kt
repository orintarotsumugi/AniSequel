package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.clampedProgress
import com.anisequel.data.model.estimatedTotalWatchTimeLabel
import com.anisequel.data.model.estimatedTotalWatchTimeMinutes
import com.anisequel.data.model.estimatedWatchTimeFraction
import com.anisequel.data.model.estimatedWatchTimeLabel
import com.anisequel.data.model.estimatedWatchTimeMinutes
import com.anisequel.data.model.formatWatchTime
import com.anisequel.data.model.missingProgressTotalMessage
import com.anisequel.data.model.quickProgressLabel
import com.anisequel.data.model.steppedProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two pure answers the Info page's new controls rest on.
 *
 * The estimator is a multiplication, which is exactly why it is worth pinning:
 * the number a reader sees is derived from a field AniList calls duration and
 * one it calls progress, and every wrong version of this - total episodes
 * instead of watched, runtime times the episode total, a manga given a runtime -
 * still produces a plausible string. The stepper's ceiling is the same class of
 * failure: an unbounded increment writes an episode count past the series and
 * AniList may accept it.
 */
class NovaWatchTimeTest {

    private fun anime(
        id: Int = 1,
        episodes: Int? = null,
        duration: Int? = null,
        status: String? = "FINISHED",
        isManga: Boolean = false
    ) = MediaNode(
        id = id,
        type = if (isManga) "MANGA" else "ANIME",
        status = status,
        episodes = episodes,
        duration = duration,
        chapters = if (isManga) episodes else null
    )

    private fun entry(progress: Int?, volumes: Int? = null) = SimpleMediaListEntry(
        id = 10,
        mediaId = 1,
        status = "CURRENT",
        progress = progress,
        progressVolumes = volumes
    )

    @Test
    fun `a watched anime is runtime times progress`() {
        val title = anime(episodes = 12, duration = 23)

        assertEquals(161L, title.estimatedWatchTimeMinutes(entry(progress = 7)))
        assertEquals("2h 41m", title.estimatedWatchTimeLabel(entry(progress = 7)))
    }

    @Test
    fun `an unknown episode total does not stop the estimate`() {
        // The show is airing and AniList has no episode count, but the runtime
        // and the progress are both real, so the estimate is too.
        val title = anime(episodes = null, duration = 24)

        assertEquals(216L, title.estimatedWatchTimeMinutes(entry(progress = 9)))
        assertEquals("3h 36m", title.estimatedWatchTimeLabel(entry(progress = 9)))
    }

    @Test
    fun `nothing to estimate is null rather than zero`() {
        assertNull(anime(duration = 24).estimatedWatchTimeLabel(entry(progress = 0)))
        assertNull(anime(duration = 24).estimatedWatchTimeLabel(entry(progress = null)))
        assertNull(anime(duration = null).estimatedWatchTimeLabel(entry(progress = 7)))
        assertNull(anime(duration = 0).estimatedWatchTimeMinutes(entry(progress = 7)))
        assertNull(anime(episodes = 12).estimatedWatchTimeMinutes(entry(progress = 7)))
    }

    @Test
    fun `an over-total progress is capped before the estimate multiplies it`() {
        val title = anime(episodes = 12, duration = 24)

        assertEquals(288L, title.estimatedWatchTimeMinutes(entry(progress = 13)))
        assertEquals("4h 48m", title.estimatedWatchTimeLabel(entry(progress = 13)))
    }

    @Test
    fun `a manga has no watch time even with a runtime in the payload`() {
        val title = anime(episodes = 30, duration = 5, isManga = true)

        assertNull(title.estimatedWatchTimeMinutes(entry(progress = 15, volumes = 3)))
        assertNull(title.estimatedWatchTimeLabel(entry(progress = 15, volumes = 3)))
    }

    @Test
    fun `a very long rewatch does not overflow the minute count`() {
        val title = anime(episodes = Int.MAX_VALUE, duration = 24)

        val minutes = title.estimatedWatchTimeMinutes(entry(progress = Int.MAX_VALUE))

        assertEquals(Int.MAX_VALUE.toLong() * 24L, minutes)
        assertTrue(title.estimatedWatchTimeLabel(entry(progress = Int.MAX_VALUE))!!.endsWith("m"))
    }

    @Test
    fun `the whole series is the episode total times the runtime`() {
        val title = anime(episodes = 12, duration = 24)

        assertEquals(288L, title.estimatedTotalWatchTimeMinutes())
        assertEquals("4h 48m", title.estimatedTotalWatchTimeLabel())
    }

    @Test
    fun `a series without an announced length has no total and no bar`() {
        val airing = anime(episodes = null, duration = 24)

        assertNull(airing.estimatedTotalWatchTimeMinutes())
        assertNull(airing.estimatedTotalWatchTimeLabel())
        assertNull(airing.estimatedWatchTimeFraction(entry(progress = 7)))
        assertNull(anime(episodes = 12, duration = null).estimatedTotalWatchTimeMinutes())
        assertNull(anime(episodes = 0, duration = 24).estimatedWatchTimeFraction(entry(progress = 0)))
    }

    @Test
    fun `a manga never gets a watch-time bar even with episodes in the payload`() {
        val title = anime(episodes = 30, duration = 5, isManga = true)

        assertNull(title.estimatedTotalWatchTimeMinutes())
        assertNull(title.estimatedWatchTimeFraction(entry(progress = 15, volumes = 3)))
    }

    @Test
    fun `the bar is the watched share of the announced episodes`() {
        val title = anime(episodes = 12, duration = 24)

        assertEquals(7f / 12f, title.estimatedWatchTimeFraction(entry(progress = 7))!!, 0.0001f)
        assertEquals(0f, title.estimatedWatchTimeFraction(entry(progress = 0))!!, 0.0001f)
        // An over-total entry is a bad payload; the bar ends at full, not past it.
        assertEquals(1f, title.estimatedWatchTimeFraction(entry(progress = 99))!!, 0.0001f)
        // No tracked entry means no watched share, rather than an empty bar for
        // a title the reader has not added to a list.
        assertNull(title.estimatedWatchTimeFraction(entry = null))
        assertNull(title.estimatedWatchTimeFraction(entry(progress = null)))
    }

    @Test
    fun `the formatter drops a zero unit and keeps the one that is there`() {
        assertEquals("24m", formatWatchTime(24))
        assertEquals("1h", formatWatchTime(60))
        assertEquals("2h 41m", formatWatchTime(161))
        assertEquals("28h 15m", formatWatchTime(28 * 60 + 15))
        assertEquals("0m", formatWatchTime(0))
    }

    @Test
    fun `a known total is a denominator and an unknown one is not`() {
        assertEquals("9 / 12 watched", anime(episodes = 12, duration = 24).quickProgressLabel(9))
        assertEquals("7 watched", anime(episodes = null, duration = 24).quickProgressLabel(7))
        assertEquals("15 / 30 chapters read", anime(episodes = 30, isManga = true).quickProgressLabel(15))
        assertEquals("15 read", anime(episodes = null, isManga = true).quickProgressLabel(15))
        assertEquals("0 / 12 watched", anime(episodes = 12, duration = 24).quickProgressLabel(-3))
        assertEquals("12 / 12 watched", anime(episodes = 12, duration = 24).quickProgressLabel(13))
    }

    @Test
    fun `the missing-total line names the unit AniList did not list`() {
        assertNull(anime(episodes = 12, duration = 24).missingProgressTotalMessage())
        assertEquals(
            "AniList hasn't listed an episode total for this series.",
            anime(episodes = null, duration = 24).missingProgressTotalMessage()
        )
        assertEquals(
            "AniList hasn't listed a chapter total for this series.",
            anime(episodes = null, isManga = true).missingProgressTotalMessage()
        )
    }

    @Test
    fun `an increment stops at a known total and a decrement stops at zero`() {
        val title = anime(episodes = 12, duration = 24)

        assertEquals(8, title.steppedProgress(current = 7, delta = 1))
        assertEquals(12, title.steppedProgress(current = 12, delta = 1))
        assertEquals(0, title.steppedProgress(current = 0, delta = -1))
        assertEquals(6, title.steppedProgress(current = 7, delta = -1))
        // A malformed negative from a cached entry is clamped to zero first,
        // so an increment steps to one rather than to a negative plus one.
        assertEquals(1, title.steppedProgress(current = -4, delta = 1))
        // An over-total value is a bad payload; the step brings it back to the
        // ceiling rather than pushing it further past the series.
        assertEquals(12, title.steppedProgress(current = 13, delta = 1))
        assertEquals(11, title.steppedProgress(current = 13, delta = -1))
        assertEquals(12, title.clampedProgress(13))
        assertEquals(0, title.clampedProgress(-4))
    }

    @Test
    fun `an unknown total still steps, and cannot overflow into the negative`() {
        val title = anime(episodes = null, duration = 24)

        assertEquals(8, title.steppedProgress(current = 7, delta = 1))
        assertEquals(Int.MAX_VALUE, title.steppedProgress(current = Int.MAX_VALUE, delta = 1))
        assertEquals(Int.MAX_VALUE - 1, title.steppedProgress(current = Int.MAX_VALUE, delta = -1))
    }

    @Test
    fun `an unaired title offers no step in either direction`() {
        val upcoming = anime(episodes = 12, duration = 24, status = "NOT_YET_RELEASED")
        val cancelled = anime(episodes = 12, duration = 24, status = "CANCELLED")

        assertNull(upcoming.steppedProgress(current = 0, delta = 1))
        assertNull(upcoming.steppedProgress(current = 0, delta = -1))
        assertNull(cancelled.steppedProgress(current = 5, delta = 1))
    }
}
