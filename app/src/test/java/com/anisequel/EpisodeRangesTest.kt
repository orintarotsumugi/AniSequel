package com.anisequel

import com.anisequel.domain.usecase.EpisodeSegment
import com.anisequel.domain.usecase.episodeCoverageFractions
import com.anisequel.domain.usecase.episodeRangesLabel
import com.anisequel.domain.usecase.parseEpisodeRanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Episode-range parsing: the service writes free text (`1-12`, `14-22, 24`,
 * `13-`), and coverage is only honest if the parser refuses to guess.
 * Unknown stays unknown — an unparseable range is no segments, never a
 * full-series claim.
 */
class EpisodeRangesTest {

    @Test
    fun `a plain range parses to one closed segment`() {
        assertEquals(listOf(EpisodeSegment(1, 12)), parseEpisodeRanges("1-12"))
        assertEquals(listOf(EpisodeSegment(1, 12)), parseEpisodeRanges("1 - 12"))
    }

    @Test
    fun `a single episode is a one-episode segment`() {
        val parsed = parseEpisodeRanges("5")
        assertEquals(listOf(EpisodeSegment(5, 5)), parsed)
        assertEquals("5", parsed.episodeRangesLabel())
    }

    @Test
    fun `multiple ranges keep their gaps and order`() {
        val parsed = parseEpisodeRanges("14-22, 24")
        assertEquals(
            listOf(EpisodeSegment(14, 22), EpisodeSegment(24, 24)),
            parsed
        )
        assertEquals("14–22, 24", parsed.episodeRangesLabel())
    }

    @Test
    fun `an open-ended range stays open`() {
        val parsed = parseEpisodeRanges("13-")
        assertEquals(listOf(EpisodeSegment(13, null)), parsed)
        assertTrue(parsed.single().isOpenEnded)
        assertEquals("13–", parsed.episodeRangesLabel())
        assertTrue(13 in parsed.single())
        assertTrue(500 in parsed.single())
    }

    @Test
    fun `overlapping and adjacent ranges merge`() {
        assertEquals(
            listOf(EpisodeSegment(1, 12)),
            parseEpisodeRanges("1-9, 6-12, 12")
        )
        assertEquals(
            listOf(EpisodeSegment(1, 9)),
            parseEpisodeRanges("1-5, 6-9")
        )
        // An open segment absorbs what starts inside it.
        assertEquals(
            listOf(EpisodeSegment(1, null)),
            parseEpisodeRanges("1-12, 13-")
        )
    }

    @Test
    fun `invalid input parses to unknown, never to a guess`() {
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges(null))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges(""))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges("  "))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges("episodes"))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges("12-1"))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges("0"))
        assertEquals(emptyList<EpisodeSegment>(), parseEpisodeRanges("-5"))
        // One bad token does not sink the good ones.
        assertEquals(
            listOf(EpisodeSegment(3, 4)),
            parseEpisodeRanges("soon, 3-4, ?")
        )
    }

    @Test
    fun `coverage fractions end at the known bound, open segments included`() {
        val ranges = parseEpisodeRanges("1-12")
        assertEquals(listOf(0f to 0.5f), ranges.episodeCoverageFractions(24))

        val open = parseEpisodeRanges("13-")
        assertEquals(listOf(0.5f to 1f), open.episodeCoverageFractions(24))
    }

    @Test
    fun `coverage without a total ends at the furthest named episode`() {
        val ranges = parseEpisodeRanges("1-12")
        assertEquals(listOf(0f to 1f), ranges.episodeCoverageFractions(null))

        // All-open-ended with no total: the bar ends at the last named
        // start, so `13-` reads as "from 13 on", not a 13-episode fiction.
        val open = parseEpisodeRanges("13-")
        val fractions = open.episodeCoverageFractions(null)
        assertEquals(1, fractions.size)
        assertEquals(1f, fractions.single().second, 0.0001f)
        assertTrue(fractions.single().first < 1f)
    }

    @Test
    fun `no segments means no coverage and no label`() {
        assertEquals(emptyList<Pair<Float, Float>>(), parseEpisodeRanges(null).episodeCoverageFractions(24))
        assertNull(emptyList<EpisodeSegment>().episodeRangesLabel())
    }
}
