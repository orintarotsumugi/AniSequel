package com.anisequel

import com.anisequel.data.network.RecommendationApi
import com.anisequel.data.network.RecommendationAnimeDto
import com.anisequel.data.network.RecommendationFiltersDto
import com.anisequel.data.network.RecommendationRequestDto
import com.anisequel.data.network.RecommendationResponseDto
import com.anisequel.data.network.RecommendationSearchDto
import com.anisequel.data.network.RecommendationTargetDto
import com.anisequel.data.repository.RecommendationNotConfiguredException
import com.anisequel.data.repository.RecommendationRepository
import com.anisequel.data.repository.RecommendationRepositoryAvailability
import com.anisequel.data.repository.RecommendationRepositoryImpl
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationQuery
import com.anisequel.domain.recommend.RecommendationSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The repository's half of the contract: availability, mapping, and the fact that
 * it scores candidates itself.
 *
 * The last one is the point. A service can return a list and a percentage; this app
 * computes the percentage from the genres and tags it is about to draw, so a
 * fabricated or stale number on the wire cannot reach a card.
 */
class RecommendationRepositoryTest {

    private class FakeApi(
        private val filters: RecommendationFiltersDto = RecommendationFiltersDto(
            genres = listOf("fantasy", "Action"),
            tags = listOf("Magic", "Dungeon"),
            years = listOf(2020, 2025),
            dataSources = listOf("anilist")
        ),
        private val response: RecommendationResponseDto = emptyResponse(),
        private val seedRow: RecommendationAnimeDto = row(99, "Seed Show")
    ) : RecommendationApi {
        var lastRequest: RecommendationRequestDto? = null
        var lastSearch: Pair<String, Int>? = null
        var recommendCalls = 0

        override suspend fun filters(): RecommendationFiltersDto = filters

        override suspend fun search(query: String, limit: Int): RecommendationSearchDto {
            lastSearch = query to limit
            return RecommendationSearchDto(items = listOf(seedRow))
        }

        override suspend fun anime(animeId: Int): RecommendationAnimeDto = seedRow

        override suspend fun recommend(request: RecommendationRequestDto): RecommendationResponseDto {
            recommendCalls++
            lastRequest = request
            return response
        }

        companion object {
            fun row(id: Int, title: String, genres: List<String> = listOf("Action", "Fantasy"), tags: List<String> = listOf("Magic", "Dungeon"), score: Double = 80.0, adult: Boolean = false) =
                RecommendationAnimeDto(
                    animeId = id,
                    title = title,
                    genres = genres,
                    tags = tags,
                    score = score,
                    isAdult = adult
                )

            fun emptyResponse() = RecommendationResponseDto()
        }
    }

    private fun repository(api: RecommendationApi): RecommendationRepositoryImpl =
        RecommendationRepositoryImpl(
            baseUrl = "https://dataset.test/",
            apiFactory = { api }
        )

    @Test
    fun `an empty base url is reported as not configured`() {
        val repository = RecommendationRepositoryImpl(baseUrl = "")

        val availability = repository.availability

        assertTrue(availability is RecommendationRepositoryAvailability.NotConfigured)
        assertEquals(
            RecommendationRepository.CONFIGURATION_KEY,
            (availability as RecommendationRepositoryAvailability.NotConfigured).configurationKey
        )
    }

    @Test
    fun `a configured base url is available`() {
        val repository = RecommendationRepositoryImpl(baseUrl = "https://dataset.test/")

        assertTrue(repository.availability is RecommendationRepositoryAvailability.Available)
    }

    @Test
    fun `requests with no configured service fail explicitly`() = runTest {
        val repository = RecommendationRepositoryImpl(baseUrl = "")

        try {
            repository.filterOptions()
            fail("expected the not-configured failure")
        } catch (expected: RecommendationNotConfiguredException) {
            assertNotNull(expected.message)
        }
    }

    @Test
    fun `filter options are mapped and sorted`() = runTest {
        val repository = repository(FakeApi())

        val options = repository.filterOptions()

        assertEquals(listOf("Action", "fantasy"), options.genres)
        assertEquals(listOf("2025", "2020"), options.years.map { it.toString() })
        assertEquals(listOf("anilist"), options.dataSources)
    }

    @Test
    fun `a blank seed search spends no request`() = runTest {
        val api = FakeApi()
        val repository = repository(api)

        val results = repository.searchSeeds("   ")

        assertTrue(results.isEmpty())
        assertNull(api.lastSearch)
    }

    @Test
    fun `a seed search maps the dataset rows`() = runTest {
        val api = FakeApi()
        val repository = repository(api)

        val results = repository.searchSeeds("seed")

        assertEquals("seed" to RecommendationRepository.SEARCH_LIMIT, api.lastSearch)
        assertEquals("Seed Show", results.single().title)
        assertEquals(listOf("Action", "Fantasy"), results.single().genres)
    }

    @Test
    fun `one dataset row is fetched by AniList id`() = runTest {
        val repository = repository(FakeApi())

        val anime = repository.seed(99)

        assertEquals(99, anime.id)
    }

    @Test
    fun `recommendations are scored by the engine from the target's own data`() = runTest {
        val api = FakeApi(
            response = RecommendationResponseDto(
                target = RecommendationTargetDto(
                    animeId = 1,
                    title = "Seed Show",
                    genres = listOf("Action", "Fantasy"),
                    tags = listOf("Magic", "Dungeon")
                ),
                items = listOf(
                    // A perfect match, and one with no shared genre at all.
                    FakeApi.row(2, "Perfect"),
                    FakeApi.row(3, "No Shared Genre", genres = listOf("Comedy"), tags = listOf("Magic"))
                ),
                total = 2,
                offset = 0,
                datasetVersion = "2026-11-29"
            )
        )
        val repository = repository(api)

        val page = repository.recommend(
            RecommendationQuery(seedAnimeId = 1, settings = RecommendationSettings(limit = 10))
        )

        assertEquals(1, page.items.size)
        assertEquals("Perfect", page.items.single().anime.title)
        assertEquals(100.0, page.items.single().percentage, 0.0001)
        assertEquals("2026-11-29", page.datasetVersion)
        assertEquals(2, page.total)
        // Two candidates came back and one survived the engine. The next page
        // must start after both candidates, or the filtered one is fetched again
        // and a heavily filtered set never reaches its total.
        assertEquals(2, page.nextOffset)
        assertFalse(page.hasMore)
    }

    @Test
    fun `the engine re-applies the adult exclusion to whatever the service returned`() = runTest {
        val api = FakeApi(
            response = RecommendationResponseDto(
                target = RecommendationTargetDto(genres = listOf("Action"), tags = listOf("Magic")),
                items = listOf(
                    FakeApi.row(2, "Adult", genres = listOf("Action"), tags = listOf("Magic"), adult = true),
                    FakeApi.row(3, "Ordinary", genres = listOf("Action"), tags = listOf("Magic"))
                ),
                total = 2
            )
        )
        val repository = repository(api)

        val page = repository.recommend(
            RecommendationQuery(tasteGenres = listOf("Action"), tasteTags = listOf("Magic"))
        )

        assertEquals(listOf(3), page.items.map { it.anime.id })
    }

    @Test
    fun `the request carries the seed, the filters and the page window`() = runTest {
        val api = FakeApi(response = RecommendationResponseDto(target = RecommendationTargetDto(genres = listOf("Action"), tags = listOf("Magic"))))
        val repository = repository(api)

        repository.recommend(
            RecommendationQuery(
                seedAnimeId = 42,
                settings = RecommendationSettings(limit = 20, minScore = 70.0, excludeSequels = false),
                filters = RecommendationFilters(excludeGenres = setOf("Ecchi"), types = setOf("TV")),
                offset = 20
            )
        )

        val request = api.lastRequest
        assertNotNull(request)
        assertEquals(42, request?.seedAnimeId)
        assertEquals(20, request?.limit)
        assertEquals(20, request?.offset)
        assertEquals(70.0, request?.minScore ?: 0.0, 0.0001)
        assertEquals(false, request?.excludeSequels)
        assertEquals(listOf("Ecchi"), request?.filters?.excludeGenres)
        assertEquals(listOf("TV"), request?.filters?.types)
    }

    @Test
    fun `taste mode sends the selections instead of a seed id`() = runTest {
        val api = FakeApi(response = RecommendationResponseDto(target = RecommendationTargetDto(genres = listOf("Action"), tags = listOf("Magic"))))
        val repository = repository(api)

        repository.recommend(
            RecommendationQuery(tasteGenres = listOf("Action"), tasteTags = listOf("Magic"))
        )

        val request = api.lastRequest
        assertNull(request?.seedAnimeId)
        assertEquals(listOf("Action"), request?.genres)
        assertEquals(listOf("Magic"), request?.tags)
    }

    @Test
    fun `an empty page is still a page rather than an error`() = runTest {
        val api = FakeApi(
            response = RecommendationResponseDto(
                target = RecommendationTargetDto(genres = listOf("Action"), tags = listOf("Magic")),
                items = emptyList(),
                total = 0
            )
        )
        val repository = repository(api)

        val page = repository.recommend(RecommendationQuery(tasteGenres = listOf("Action")))

        assertTrue(page.items.isEmpty())
        assertEquals(0, page.total)
        assertEquals(1, api.recommendCalls)
    }

    @Test
    fun `a candidate the engine rejects never reaches the page`() = runTest {
        val api = FakeApi(
            response = RecommendationResponseDto(
                target = RecommendationTargetDto(genres = listOf("Action", "Fantasy"), tags = emptyList()),
                // Exactly the floor: one of two genres and no tags, which the strict
                // `> 0.3` comparison rejects.
                items = listOf(FakeApi.row(2, "Weak", genres = listOf("Action", "Comedy"), tags = emptyList())),
                total = 1
            )
        )
        val repository = repository(api)

        val page = repository.recommend(RecommendationQuery(tasteGenres = listOf("Action", "Fantasy")))

        assertTrue(page.items.isEmpty())
    }

    @Test
    fun `a dataset row maps onto the engine's model`() = runTest {
        val api = FakeApi(
            response = RecommendationResponseDto(
                target = RecommendationTargetDto(genres = listOf("Action"), tags = listOf("Magic")),
                items = listOf(
                    RecommendationAnimeDto(
                        animeId = 7,
                        title = "Mapped",
                        genres = listOf("Action", "Fantasy"),
                        tags = listOf("Magic", "Dungeon"),
                        type = "TV",
                        episodes = 12,
                        score = 88.5,
                        popularity = 1234,
                        studios = listOf("MAPPA"),
                        countryOfOrigin = "JP",
                        dataSource = "anilist"
                    )
                ),
                total = 1
            )
        )
        val repository = repository(api)

        val item: DatasetAnime = repository
            .recommend(RecommendationQuery(tasteGenres = listOf("Action")))
            .items
            .single()
            .anime

        assertEquals("TV", item.type)
        assertEquals(12, item.episodes)
        assertEquals(88.5, item.score ?: 0.0, 0.0001)
        assertEquals(listOf("MAPPA"), item.studios)
        assertEquals("JP", item.countryOfOrigin)
        assertEquals("anilist", item.dataSource)
    }
}
