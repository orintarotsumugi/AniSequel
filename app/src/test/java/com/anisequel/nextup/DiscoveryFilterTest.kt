package com.anisequel.nextup

import com.anisequel.domain.discovery.AnimeDiscoveryAdapter
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.MangaDiscoveryAdapter
import com.anisequel.domain.discovery.matching
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryFilterTest {

    @Test
    fun `genre ALL requires every selected genre and ANY accepts one`() {
        val pool = listOf(
            anime(1, genres = listOf("Action", "Comedy")),
            anime(2, genres = listOf("Action")),
            anime(3, genres = listOf("Drama"))
        )
        val specs = AnimeDiscoveryAdapter.filterSpecs
        val base = DiscoveryFilterState(
            choices = mapOf(DiscoveryFilterId.GENRE to setOf("Action", "Comedy"))
        )

        assertEquals(
            "ANY is the default because two genre chips usually mean 'either'",
            listOf(1, 2),
            pool.matching(base, specs).map { it.key.mediaId }
        )
        assertEquals(
            "ALL is an explicit narrowing, so only the title carrying both remains",
            listOf(1),
            pool.matching(base.copy(genreMatch = GenreMatchMode.ALL), specs)
                .map { it.key.mediaId }
        )
    }

    @Test
    fun `a missing numeric fact is unknown rather than a mismatch`() {
        val unrated = anime(1, score = null)
        val low = anime(2, score = 40)
        val filters = DiscoveryFilterState(
            ranges = mapOf(DiscoveryFilterId.SCORE to 70..100)
        )
        val specs = AnimeDiscoveryAdapter.filterSpecs

        assertEquals(
            "the low score fails the rule; the missing score must not be reported as failing",
            setOf(DiscoveryFilterId.SCORE),
            filters.match(low, specs).failed
        )
        assertEquals(
            "an unrated title has an unknown score, not a zero",
            setOf(DiscoveryFilterId.SCORE),
            filters.match(unrated, specs).unknown
        )
        assertFalse(filters.match(unrated, specs).passes)
        assertTrue(
            "including unknown data is an explicit choice, never a silent default",
            filters.copy(includeUnknown = true).match(unrated, specs).passes
        )
    }

    @Test
    fun `an inactive filter does not touch the result`() {
        val item = anime(1, score = null, genres = emptyList())
        assertTrue(
            DiscoveryFilterState().match(item, AnimeDiscoveryAdapter.filterSpecs).passes
        )
        assertEquals(0, DiscoveryFilterState().activeCount(AnimeDiscoveryAdapter.filterSpecs))
    }

    @Test
    fun `the summary names the genre mode and the numeric range`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(DiscoveryFilterId.GENRE to setOf("Action", "Comedy")),
            ranges = mapOf(DiscoveryFilterId.YEAR to 2010..2020),
            genreMatch = GenreMatchMode.ALL
        )
        val summary = filters.summary(AnimeDiscoveryAdapter.filterSpecs)
        assertTrue(summary.any { it.label == "Genres (all selected)" })
        assertTrue(summary.any { it.label == "Year" && it.value == "2010–2020" })
        assertTrue(
            "including unknown values is a filter decision, not an invisible default",
            filters.copy(includeUnknown = true).summary(AnimeDiscoveryAdapter.filterSpecs)
                .any { it.label == "Missing data" && it.value == "Included" }
        )
        assertEquals(
            3,
            filters.copy(includeUnknown = true).activeCount(AnimeDiscoveryAdapter.filterSpecs)
        )
    }

    @Test
    fun `anime and manga expose their own length and production filters`() {
        val animeIds = AnimeDiscoveryAdapter.filterSpecs.map { it.id }.toSet()
        val mangaIds = MangaDiscoveryAdapter.filterSpecs.map { it.id }.toSet()

        assertEquals(
            setOf(
                DiscoveryFilterId.GENRE,
                DiscoveryFilterId.TAG,
                DiscoveryFilterId.YEAR,
                DiscoveryFilterId.SCORE,
                DiscoveryFilterId.FORMAT,
                DiscoveryFilterId.RELEASE_STATUS,
                DiscoveryFilterId.EPISODES,
                DiscoveryFilterId.SEASON,
                DiscoveryFilterId.STUDIO
            ),
            animeIds
        )
        assertEquals(
            setOf(
                DiscoveryFilterId.GENRE,
                DiscoveryFilterId.TAG,
                DiscoveryFilterId.YEAR,
                DiscoveryFilterId.SCORE,
                DiscoveryFilterId.FORMAT,
                DiscoveryFilterId.RELEASE_STATUS,
                DiscoveryFilterId.CHAPTERS,
                DiscoveryFilterId.VOLUMES
            ),
            mangaIds
        )
        assertTrue(
            "episode length is meaningless on a book and must not be offered",
            DiscoveryFilterId.EPISODES !in mangaIds
        )
        assertTrue(
            "AniList exposes no serialization field, so the chip is omitted rather than dead",
            DiscoveryFilterId.entries.none { it.name == "SERIALIZATION" }
        )
    }

    @Test
    fun `media-specific facts do not leak across the anime and manga accessors`() {
        val book = manga(1, chapters = 120, volumes = 12)
        val show = anime(1, episodes = 24)

        assertEquals(120, book.manga?.chapters)
        assertEquals(null, book.anime)
        assertEquals(24, show.anime?.episodes)
        assertEquals(null, show.manga)
    }
}
