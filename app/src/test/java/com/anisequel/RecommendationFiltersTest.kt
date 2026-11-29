package com.anisequel

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterCategory
import com.anisequel.domain.recommend.RecommendationFilters
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The narrowing rules: OR inside a category, AND between categories.
 *
 * The filter sheet states that rule in its subtitles, so the object that enforces
 * it is the one place it can be caught disagreeing with what the reader was told.
 */
class RecommendationFiltersTest {

    private fun anime(
        id: Int = 1,
        genres: List<String> = listOf("Action", "Fantasy"),
        tags: List<String> = listOf("Magic", "Dungeon"),
        type: String? = "TV",
        source: String? = "MANGA",
        season: String? = "WINTER",
        year: Int? = 2025,
        studios: List<String> = listOf("A-1 Pictures"),
        status: String? = "FINISHED",
        country: String? = "JP",
        rating: String? = "pg_13",
        dataSource: String? = "anilist",
        score: Double? = 80.0,
        popularity: Int? = 50_000
    ) = DatasetAnime(
        id = id,
        title = "Title $id",
        genres = genres,
        tags = tags,
        type = type,
        source = source,
        season = season,
        seasonYear = year,
        studios = studios,
        status = status,
        countryOfOrigin = country,
        rating = rating,
        dataSource = dataSource,
        score = score,
        popularity = popularity
    )

    @Test
    fun `an empty filter matches everything`() {
        val filters = RecommendationFilters()

        assertFalse(filters.isActive)
        assertTrue(filters.matches(anime()))
    }

    @Test
    fun `multiple genres are OR-ed`() {
        val filters = RecommendationFilters(includeGenres = setOf("Comedy", "Fantasy"))

        assertTrue(filters.matches(anime(genres = listOf("Fantasy"))))
        assertFalse(filters.matches(anime(genres = listOf("Action"))))
    }

    @Test
    fun `multiple tags are OR-ed`() {
        val filters = RecommendationFilters(includeTags = setOf("Isekai", "Dungeon"))

        assertTrue(filters.matches(anime(tags = listOf("Dungeon"))))
        assertFalse(filters.matches(anime(tags = listOf("Magic"))))
    }

    @Test
    fun `separate categories are AND-ed`() {
        val filters = RecommendationFilters(
            includeGenres = setOf("Fantasy"),
            types = setOf("TV"),
            years = setOf(2025)
        )

        assertTrue(filters.matches(anime()))
        assertFalse(filters.matches(anime(type = "MOVIE")))
        assertFalse(filters.matches(anime(year = 2020)))
    }

    @Test
    fun `an excluded genre rejects a title that has it`() {
        val filters = RecommendationFilters(excludeGenres = setOf("Ecchi"))

        assertFalse(filters.matches(anime(genres = listOf("Action", "Ecchi"))))
        assertTrue(filters.matches(anime(genres = listOf("Action"))))
    }

    @Test
    fun `an excluded tag rejects a title that has it`() {
        val filters = RecommendationFilters(excludeTags = setOf("Gore"))

        assertFalse(filters.matches(anime(tags = listOf("Magic", "Gore"))))
        assertTrue(filters.matches(anime(tags = listOf("Magic"))))
    }

    @Test
    fun `source material and data provider are separate filters`() {
        val sourceFilter = RecommendationFilters(sources = setOf("LIGHT_NOVEL"))
        val providerFilter = RecommendationFilters(dataSources = setOf("anilist"))

        assertFalse(sourceFilter.matches(anime(source = "MANGA")))
        assertTrue(providerFilter.matches(anime(dataSource = "anilist")))
        // A row's source material must not satisfy the provider filter.
        assertFalse(providerFilter.matches(anime(dataSource = null, source = "anilist")))
    }

    @Test
    fun `a studio selection matches any credited studio case-insensitively`() {
        val filters = RecommendationFilters(studios = setOf("mappa"))

        assertTrue(filters.matches(anime(studios = listOf("MAPPA"))))
        assertFalse(filters.matches(anime(studios = listOf("Bones"))))
    }

    @Test
    fun `a field the row does not carry fails the category that asks for it`() {
        val filters = RecommendationFilters(studios = setOf("MAPPA"))

        assertFalse(filters.matches(anime(studios = emptyList())))
        assertFalse(RecommendationFilters(countries = setOf("JP")).matches(anime(country = null)))
    }

    @Test
    fun `score and popularity floors are inclusive`() {
        val filters = RecommendationFilters(minScore = 80.0, minPopularity = 50_000)

        assertTrue(filters.matches(anime(score = 80.0, popularity = 50_000)))
        assertFalse(filters.matches(anime(score = 79.9, popularity = 50_000)))
        assertFalse(filters.matches(anime(score = 80.0, popularity = 49_999)))
    }

    @Test
    fun `clearing one category leaves the others alone`() {
        val filters = RecommendationFilters(
            types = setOf("TV"),
            years = setOf(2025),
            minPopularity = 10_000
        )

        val cleared = filters.cleared(RecommendationFilterCategory.TYPES)

        assertTrue(cleared.types.isEmpty())
        assertTrue(cleared.years == setOf(2025))
        assertTrue(cleared.minPopularity == 10_000)

        val withoutPopularity = filters.cleared(RecommendationFilterCategory.POPULARITY)
        assertTrue(withoutPopularity.minPopularity == null)
        assertTrue(withoutPopularity.types == setOf("TV"))
    }

    @Test
    fun `cleared returns the shipped no-opinion filters`() {
        val filters = RecommendationFilters(
            includeGenres = setOf("Action"),
            includeTags = setOf("Magic"),
            types = setOf("TV"),
            minScore = 70.0
        )

        val cleared = filters.cleared()

        assertFalse(cleared.isActive)
        assertTrue(cleared.types.isEmpty())
        assertTrue(cleared.includeGenres.isEmpty())
    }

    @Test
    fun `case and surrounding whitespace are ignored`() {
        val filters = RecommendationFilters(includeGenres = setOf("  ACTION "))

        assertTrue(filters.matches(anime(genres = listOf("action"))))
    }
}
