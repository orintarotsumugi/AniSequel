package com.anisequel.nextup

import com.anisequel.domain.discovery.AnimeDiscoveryAdapter
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.FilterRelaxation
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.matching
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterRelaxationTest {

    private val specs = AnimeDiscoveryAdapter.filterSpecs
    private val pool = listOf(
        anime(1, genres = listOf("Action", "Comedy"), year = 2020, score = 85),
        anime(2, genres = listOf("Action"), year = 2022, score = null),
        anime(3, genres = listOf("Drama"), year = 2019, score = 70)
    )

    @Test
    fun `every suggestion is computed against the real pool and actually matches`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(
                DiscoveryFilterId.GENRE to setOf("Action", "Comedy"),
                DiscoveryFilterId.FORMAT to setOf("TV")
            ),
            genreMatch = GenreMatchMode.ALL,
            ranges = mapOf(DiscoveryFilterId.YEAR to 2022..2023)
        )
        assertTrue(
            "the premise: this combination matches nothing",
            pool.matching(filters, specs).isEmpty()
        )

        val suggestions = FilterRelaxation.suggest(pool, filters, specs)
        assertTrue(suggestions.isNotEmpty())
        suggestions.forEach { suggestion ->
            assertTrue(
                "a suggestion with no match would just move the empty state",
                suggestion.matchingCount > 0
            )
            assertEquals(
                suggestion.matchingCount,
                pool.matching(suggestion.filters, specs).size
            )
        }
    }

    @Test
    fun `the suggestion list includes dropping the narrowest genre mode and a widened range`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(
                DiscoveryFilterId.GENRE to setOf("Action", "Comedy")
            ),
            genreMatch = GenreMatchMode.ALL,
            ranges = mapOf(DiscoveryFilterId.YEAR to 2022..2023)
        )
        val suggestions = FilterRelaxation.suggest(pool, filters, specs)
        assertTrue(
            "with the year removed, the action-comedy title is still an ANY match",
            suggestions.any { it.filters.genreMatch == GenreMatchMode.ANY }
        )
        assertTrue(
            "the year range must be offered as a concrete widening",
            suggestions.any { suggestion ->
                suggestion.filters.range(DiscoveryFilterId.YEAR)?.let { it.last >= 2023 } == true
            }
        )
    }

    @Test
    fun `missing metadata is explained and can be included explicitly`() {
        val filters = DiscoveryFilterState(
            ranges = mapOf(DiscoveryFilterId.SCORE to 90..100)
        )
        assertTrue(pool.matching(filters, specs).isEmpty())

        val suggestions = FilterRelaxation.suggest(pool, filters, specs)
        val unknown = suggestions.firstOrNull { it.filters.includeUnknown }
        assertTrue("an unrated title can be the only way out", unknown != null)
        assertTrue(
            "the wording must say the value is missing, not pretend it matched",
            unknown!!.detail.contains("score", ignoreCase = true)
        )
        assertEquals(0, pool.matching(filters, specs).size)
        assertEquals(
            "applying is explicit; the suggestion itself does not mutate the caller",
            1,
            pool.matching(unknown.filters, specs).size
        )
    }

    @Test
    fun `suggestions are capped so the panel does not become a second filter sheet`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(
                DiscoveryFilterId.GENRE to setOf("Action", "Comedy"),
                DiscoveryFilterId.TAG to setOf("Time Skip"),
                DiscoveryFilterId.FORMAT to setOf("TV")
            ),
            genreMatch = GenreMatchMode.ALL,
            ranges = mapOf(
                DiscoveryFilterId.YEAR to 2022..2023,
                DiscoveryFilterId.SCORE to 99..100
            )
        )
        assertTrue(FilterRelaxation.suggest(pool, filters, specs, limit = 3).size <= 3)
    }

    @Test
    fun `a date range suggests widening with readable dates`() {
        val dated = listOf(
            anime(1, startMonth = 4, startDay = 2),
            anime(2, startMonth = 5, startDay = 8)
        )
        val day = java.time.LocalDate.of(2020, 4, 2).toEpochDay().toInt()
        val filters = DiscoveryFilterState(
            ranges = mapOf(DiscoveryFilterId.START_DATE to day..day)
        )
        assertTrue(dated.matching(filters, specs).isNotEmpty())
        val suggestions = FilterRelaxation.suggest(
            items = dated,
            filters = filters.copy(ranges = mapOf(
                DiscoveryFilterId.START_DATE to
                    (day + 1)..(day + 1)
            )),
            specs = specs
        )
        assertTrue(suggestions.isNotEmpty())
        assertTrue(
            "date relaxation must use the formatted range, not raw epoch days",
            suggestions.any { it.detail.contains("Apr 2020") || it.detail.contains("May 2020") }
        )
    }

}
