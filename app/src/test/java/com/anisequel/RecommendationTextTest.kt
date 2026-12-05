package com.anisequel

import com.anisequel.domain.recommend.RecommendationText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The string conventions every recommendation comparison shares.
 *
 * AniList and the reader's own chips can disagree about case and surrounding
 * whitespace, so both sides are normalised before scoring. The sequel heuristic
 * splits titles on bare whitespace, which is a behaviour the engine's numbers
 * depend on and is pinned here.
 */
class RecommendationTextTest {

    @Test
    fun `normalisation trims and lowercases`() {
        assertEquals("slice of life", RecommendationText.normalize("  Slice of Life "))
    }

    @Test
    fun `normalising a list drops blanks and duplicates`() {
        assertEquals(
            setOf("action", "fantasy"),
            RecommendationText.normalizeAll(listOf("Action", " action ", "", "Fantasy"))
        )
    }

    @Test
    fun `title words split on whitespace and keep punctuation attached`() {
        assertEquals(
            setOf("solo", "leveling,", "season", "2"),
            RecommendationText.titleWords("Solo Leveling, Season 2")
        )
    }

    @Test
    fun `a blank title has no words`() {
        assertTrue(RecommendationText.titleWords("  ").isEmpty())
        assertTrue(RecommendationText.titleWords(null).isEmpty())
    }

    @Test
    fun `percentages round to one decimal place`() {
        assertEquals(75.0, RecommendationText.roundPercentage(75.0), 0.0001)
        assertEquals(87.5, RecommendationText.roundPercentage(87.46), 0.0001)
        assertEquals(30.1, RecommendationText.roundPercentage(30.06), 0.0001)
    }

    @Test
    fun `percentages print without a trailing zero`() {
        assertEquals("75%", RecommendationText.formatPercentage(75.0))
        assertEquals("87.5%", RecommendationText.formatPercentage(87.5))
        assertEquals("33.3%", RecommendationText.formatPercentage(100.0 / 3.0))
    }
}
