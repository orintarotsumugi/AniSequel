package com.anisequel.nextup

import com.anisequel.domain.discovery.AnimeDiscoveryAdapter
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.MangaDiscoveryAdapter
import com.anisequel.domain.discovery.formatDiscoveryDate
import com.anisequel.domain.discovery.matching
import java.time.LocalDate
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
                DiscoveryFilterId.EXCLUDED_GENRE,
                DiscoveryFilterId.TAG,
                DiscoveryFilterId.EXCLUDED_TAG,
                DiscoveryFilterId.YEAR,
                DiscoveryFilterId.START_DATE,
                DiscoveryFilterId.END_DATE,
                DiscoveryFilterId.SCORE,
                DiscoveryFilterId.POPULARITY,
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
                DiscoveryFilterId.EXCLUDED_GENRE,
                DiscoveryFilterId.TAG,
                DiscoveryFilterId.EXCLUDED_TAG,
                DiscoveryFilterId.YEAR,
                DiscoveryFilterId.START_DATE,
                DiscoveryFilterId.END_DATE,
                DiscoveryFilterId.SCORE,
                DiscoveryFilterId.POPULARITY,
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

    @Test
    fun `an excluded genre vetoes a title while the positive genre still requires one`() {
        val pool = listOf(
            anime(1, genres = listOf("Action", "Ecchi")),
            anime(2, genres = listOf("Action")),
            anime(3, genres = listOf("Comedy"))
        )
        val filters = DiscoveryFilterState(
            choices = mapOf(
                DiscoveryFilterId.GENRE to setOf("Action"),
                DiscoveryFilterId.EXCLUDED_GENRE to setOf("Ecchi")
            )
        )
        assertEquals(
            listOf(2),
            pool.matching(filters, AnimeDiscoveryAdapter.filterSpecs).map { it.key.mediaId }
        )
        assertEquals(
            setOf(DiscoveryFilterId.EXCLUDED_GENRE),
            filters.match(pool[0], AnimeDiscoveryAdapter.filterSpecs).failed
        )
    }

    @Test
    fun `date ranges only trust complete dates and label them consistently`() {
        val complete = anime(1, startMonth = 4, startDay = 2)
        val partial = anime(2, startMonth = 4)
        val day = LocalDate.of(2020, 4, 2).toEpochDay().toInt()
        val filters = DiscoveryFilterState(
            ranges = mapOf(DiscoveryFilterId.START_DATE to day..day)
        )
        val specs = AnimeDiscoveryAdapter.filterSpecs

        assertTrue(filters.match(complete, specs).passes)
        assertEquals(
            "a year-and-month date is not silently promoted to the first of the month",
            setOf(DiscoveryFilterId.START_DATE),
            filters.match(partial, specs).unknown
        )
        assertFalse(filters.match(partial, specs).passes)
        assertTrue(filters.copy(includeUnknown = true).match(partial, specs).passes)
        assertEquals("2 Apr 2020", formatDiscoveryDate(day))
        assertTrue(
            filters.summary(specs).any { it.label == "Aired from" && it.value == "2 Apr 2020 – 2 Apr 2020" }
        )
    }

    @Test
    fun `popularity is a real audience filter and not conflated with score`() {
        val niche = anime(1, score = 95, popularity = 12)
        val popular = anime(2, score = 70, popularity = 90_000)
        val filters = DiscoveryFilterState(
            ranges = mapOf(DiscoveryFilterId.POPULARITY to 50_000..100_000)
        )
        val specs = AnimeDiscoveryAdapter.filterSpecs
        assertEquals(
            listOf(2),
            listOf(niche, popular).matching(filters, specs).map { it.key.mediaId }
        )
    }

    @Test
    fun `an excluded tag vetoes only the titles carrying it`() {
        val pool = listOf(
            anime(1, tags = listOf("Isekai", "Time Skip")),
            anime(2, tags = listOf("Time Skip"))
        )
        val filters = DiscoveryFilterState(
            choices = mapOf(DiscoveryFilterId.EXCLUDED_TAG to setOf("Isekai"))
        )
        assertEquals(
            listOf(2),
            pool.matching(filters, AnimeDiscoveryAdapter.filterSpecs).map { it.key.mediaId }
        )
    }

    @Test
    fun `both adapters read the shared filters in one order`() {
        val shared = listOf(
            DiscoveryFilterId.GENRE,
            DiscoveryFilterId.EXCLUDED_GENRE,
            DiscoveryFilterId.TAG,
            DiscoveryFilterId.EXCLUDED_TAG,
            DiscoveryFilterId.YEAR,
            DiscoveryFilterId.START_DATE,
            DiscoveryFilterId.END_DATE,
            DiscoveryFilterId.FORMAT,
            DiscoveryFilterId.RELEASE_STATUS
        )
        assertEquals(
            "Story first, then release and format, then the audience ranges",
            shared,
            AnimeDiscoveryAdapter.filterSpecs.map { it.id }.take(shared.size)
        )
        assertEquals(
            shared,
            MangaDiscoveryAdapter.filterSpecs.map { it.id }.take(shared.size)
        )
        // The sheet draws group by group in enum order (NextUpFilterSheet groups the
        // specs itself), so a list is free to interleave - the anime adapter's season
        // is a Release rule that sits after its length rule. What it may not do is
        // skip a group the other type has: the two decks must offer the same shape.
        for (adapter in listOf(AnimeDiscoveryAdapter, MangaDiscoveryAdapter)) {
            val groups = adapter.filterSpecs.map { it.group }.distinct()
            assertEquals(
                "both decks offer Story, Release, Length and Audience, in that order " +
                    "(anime adds Production)",
                groups.sortedBy { it.ordinal },
                groups
            )
        }
    }

    @Test
    fun `a blank format is not offered as a chip by either adapter`() {
        // A format of " " is what a sloppy import leaves behind; the sheet would draw
        // an empty chip for it that matches nothing but itself.
        for (blank in listOf(anime(1, format = " "), manga(id = 2, format = " "))) {
            for (adapter in listOf(AnimeDiscoveryAdapter, MangaDiscoveryAdapter)) {
                val format = adapter.filterSpecs.first { it.id == DiscoveryFilterId.FORMAT }
                assertEquals(emptyList<String>(), format.options(listOf(blank)))
                assertEquals(emptySet<String>(), format.values(blank))
            }
        }
    }
}
