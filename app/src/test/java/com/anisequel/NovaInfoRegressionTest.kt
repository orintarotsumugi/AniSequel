package com.anisequel

import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaNode
import com.anisequel.data.repository.themeSongsEligible
import com.anisequel.ui.components.detail.info.infoSpecFacts
import com.anisequel.ui.components.detail.info.novaHasStats
import com.anisequel.ui.components.detail.info.novaLengthLabel
import com.anisequel.ui.components.detail.info.novaStatsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressions for the Info page's manga/anime split and its loading path.
 *
 * Each assertion names a difference a reader could see: a manga labelled with a
 * studio, an episode row frozen on "TBA" after the detail arrived, a popularity
 * count printed twice, or a cover cache key that treated `anime` and `ANIME` as
 * two titles.
 */
class NovaInfoRegressionTest {

    private fun anime(
        id: Int = 1,
        episodes: Int? = null,
        duration: Int? = null,
        popularity: Int? = null
    ) = MediaNode(
        id = id,
        type = "ANIME",
        episodes = episodes,
        duration = duration,
        popularity = popularity
    )

    private fun manga(
        id: Int = 2,
        chapters: Int? = null,
        volumes: Int? = null,
        popularity: Int? = null
    ) = MediaNode(
        id = id,
        type = "MANGA",
        chapters = chapters,
        volumes = volumes,
        popularity = popularity
    )

    @Test
    fun `an unknown episode count is pending while loading and TBA after`() {
        val title = anime()
        assertEquals(
            "…",
            infoSpecFacts(title, airingSpecValue = null, isDetailLoading = true, showPopularity = true)
                .toMap()["Episodes"]
        )
        assertEquals(
            "TBA",
            infoSpecFacts(title, airingSpecValue = null, isDetailLoading = false, showPopularity = true)
                .toMap()["Episodes"]
        )
    }

    @Test
    fun `a detail response's episode count replaces the pending row`() {
        val facts = infoSpecFacts(
            anime(episodes = 24),
            airingSpecValue = null,
            isDetailLoading = false,
            showPopularity = true
        )
        assertEquals("24", facts.toMap()["Episodes"])
    }

    @Test
    fun `a volumes-only manga does not claim its chapter count is TBA`() {
        val facts = infoSpecFacts(
            manga(chapters = null, volumes = 12),
            airingSpecValue = null,
            isDetailLoading = false,
            showPopularity = true
        )
        assertFalse("Chapters" in facts.toMap())
        assertEquals("12", facts.toMap()["Volumes"])
    }

    @Test
    fun `a manga never prints an episode schedule from a stray field`() {
        val facts = infoSpecFacts(
            manga(chapters = 10),
            airingSpecValue = "Episode 4 in 2 days",
            isDetailLoading = false,
            showPopularity = true
        )
        assertFalse("Next episode" in facts.toMap())
    }

    @Test
    fun `Nova hides the length its strip already states`() {
        val facts = infoSpecFacts(
            anime(episodes = 12, duration = 24),
            airingSpecValue = null,
            isDetailLoading = false,
            showPopularity = true,
            showLength = false
        )
        assertFalse("Episodes" in facts.toMap())
        assertFalse("Episode length" in facts.toMap())
    }

    @Test
    fun `Nova hides popularity when the details card is told the strip has it`() {
        val facts = infoSpecFacts(
            anime(popularity = 150_000),
            airingSpecValue = null,
            isDetailLoading = false,
            showPopularity = false
        )
        assertFalse("Popularity" in facts.toMap())
    }

    @Test
    fun `an anime with no per-episode duration still shows its episode total`() {
        val stats = novaStatsFor(anime(episodes = 12, duration = null))
        assertEquals("Episodes", stats.last().label)
        assertEquals("12", stats.last().value)
        assertTrue(novaHasStats(anime(episodes = 12)))
        assertEquals("Episodes", novaLengthLabel(anime(episodes = 12)))
    }

    @Test
    fun `a manga with only volumes shows volumes, not an imaginary chapter count`() {
        val stats = novaStatsFor(manga(chapters = null, volumes = 5))
        assertEquals("Volumes", stats.last().label)
        assertEquals("5", stats.last().value)
        assertEquals("Volumes", novaLengthLabel(manga(chapters = null, volumes = 5)))
    }

    @Test
    fun `duration is preferred over the episode total when both exist`() {
        val stats = novaStatsFor(anime(episodes = 12, duration = 24))
        assertEquals("Duration", stats.last().label)
        assertEquals("24m", stats.last().value)
    }

    @Test
    fun `a zero from AniList is unknown, not a length`() {
        assertTrue(novaStatsFor(anime(episodes = 0, duration = 0)).isEmpty())
        assertFalse(novaHasStats(anime(episodes = 0, duration = 0)))
    }

    @Test
    fun `a cover key normalizes the type it was given`() {
        assertEquals(MediaCoverKey("ANIME", 1), MediaCoverKey("anime", 1))
        assertEquals(MediaCoverKey("ANIME", 1).hashCode(), MediaCoverKey("anime", 1).hashCode())
        assertNotEquals(MediaCoverKey("ANIME", 1), MediaCoverKey("MANGA", 1))
        assertEquals(MediaCoverKey("UNSPECIFIED", 1), MediaCoverKey("  ", 1))
        assertEquals("ANIME", MediaCoverKey(" anime ", 1).type)
        assertEquals("ANIME", MediaCoverKey(" anime ", 1).graphqlType)
    }

    @Test
    fun `AnimeThemes is never asked for a manga namespace`() {
        assertFalse(themeSongsEligible("MANGA"))
        assertFalse(themeSongsEligible("manga"))
        assertTrue(themeSongsEligible("ANIME"))
        assertTrue(themeSongsEligible(null))
    }
}
