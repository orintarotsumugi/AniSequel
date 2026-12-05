package com.anisequel

import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.MediaTag
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioEdge
import com.anisequel.data.model.StudioNode
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.RecommendationLibraryUnavailableException
import com.anisequel.data.repository.RecommendationRepositoryImpl
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationCandidateRequest
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationQuery
import com.anisequel.domain.recommend.RecommendationSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The local repository's contract: AniList in, engine-scored pages out.
 *
 * The important assertion is the last one in most of these: the percentage and
 * the explanation come from the rows the page will draw, not from a number a
 * service supplied. AniList is only the catalogue here.
 */
class RecommendationRepositoryTest {

    private class FakeAniList(
        var candidates: List<MediaNode> = emptyList(),
        var searchResults: List<MediaNode> = emptyList(),
        var detail: MediaNode? = null,
        var library: MediaListCollection? = null,
        var tags: List<String> = listOf("Magic", "Dungeon")
    ) : AniListRepository by UnsupportedRepository {
        override val listMutationVersion = MutableStateFlow(0L)
        val requests = mutableListOf<RecommendationCandidateRequest>()
        var searches = 0
        var libraryFetches = 0

        override suspend fun recommendationCandidates(
            request: RecommendationCandidateRequest
        ): Result<List<MediaNode>> {
            requests += request
            return Result.success(candidates)
        }

        override suspend fun recommendationTagOptions(): Result<List<String>> =
            Result.success(tags)

        override suspend fun searchMedia(
            query: String,
            type: MediaSearchType?
        ): Result<List<MediaNode>> {
            searches++
            return Result.success(searchResults)
        }

        override suspend fun getMediaDetail(mediaId: Int, mediaType: String?): Result<MediaNode> =
            detail?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("no detail fixture"))

        override suspend fun getRecommendationLibrary(
            userId: Int
        ): Result<MediaListCollection> {
            libraryFetches++
            return library?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("no library fixture"))
        }
    }

    private fun repository(
        aniList: AniListRepository,
        viewerId: Int? = null
    ): RecommendationRepositoryImpl = RecommendationRepositoryImpl(
        aniList = aniList,
        viewerId = { viewerId },
        now = { 1_800_000_000_000L }
    )

    @Test
    fun `filter options come from AniList's own vocabulary`() = runTest {
        val repository = repository(FakeAniList(tags = listOf("Magic", "Dungeon")))

        val options = repository.filterOptions()

        assertTrue(options.genres.contains("Action"))
        assertEquals(listOf("Magic", "Dungeon"), options.tags)
        assertTrue(options.types.contains("TV"))
        // One provider is not a choice; the control is hidden rather than left as a no-op.
        assertEquals(emptyList<String>(), options.dataSources)
        assertTrue(options.years.contains(2020))
    }

    @Test
    fun `a blank seed search spends no request`() = runTest {
        val aniList = FakeAniList()
        val repository = repository(aniList)

        assertTrue(repository.searchSeeds("   ").isEmpty())
        assertEquals(0, aniList.searches)
    }

    @Test
    fun `a seed search maps AniList's rows into the engine's shape`() = runTest {
        val aniList = FakeAniList(
            searchResults = listOf(node(9, "Seed Show", listOf("Action"), listOf("Magic")))
        )
        val repository = repository(aniList)

        val results = repository.searchSeeds("seed")

        assertEquals(1, aniList.searches)
        assertEquals(9, results.single().id)
        assertEquals("Seed Show", results.single().title)
        assertEquals(listOf("Action"), results.single().genres)
        assertEquals("AniList", results.single().dataSource)
    }

    @Test
    fun `recommendations are scored locally and adult rows never reach the page`() = runTest {
        val seed = node(99, "Seed Show", listOf("Action", "Fantasy"), listOf("Magic", "Dungeon"))
        val aniList = FakeAniList(
            detail = seed,
            candidates = listOf(
                node(2, "Perfect Match", listOf("Action", "Fantasy"), listOf("Magic", "Dungeon")),
                node(3, "Different Genre", listOf("Comedy"), listOf("Magic")),
                node(4, "Adult Match", listOf("Action", "Fantasy"), listOf("Magic", "Dungeon"), adult = true)
            )
        )
        val repository = repository(aniList)

        val page = repository.recommend(
            RecommendationQuery(
                seedAnimeId = 99,
                settings = RecommendationSettings(limit = 10, excludeLibrary = false)
            )
        )

        assertEquals(listOf(2), page.items.map { it.anime.id })
        assertEquals(100.0, page.items.single().percentage, 0.0001)
        assertEquals(1, page.total)
        assertFalse(page.items.single().anime.isAdult)
    }

    @Test
    fun `narrowing genres and tags are also candidate slices`() = runTest {
        val seed = node(99, "Seed Show", listOf("Action"), listOf("Magic"))
        val aniList = FakeAniList(
            detail = seed,
            candidates = listOf(node(2, "Perfect", listOf("Action", "Comedy"), listOf("Magic", "Parody")))
        )
        val repository = repository(aniList)

        repository.recommend(
            RecommendationQuery(
                seedAnimeId = 99,
                settings = RecommendationSettings(excludeLibrary = false),
                filters = RecommendationFilters(
                    includeGenres = setOf("Comedy"),
                    includeTags = setOf("Parody"),
                    types = setOf("TV"),
                    years = setOf(2020),
                    sources = setOf("ORIGINAL"),
                    countries = setOf("JP")
                )
            )
        )

        assertTrue(aniList.requests.any { it.genres == listOf("Comedy") })
        assertTrue(aniList.requests.any { it.tags == listOf("Parody") })
        assertTrue(aniList.requests.all { it.formats == listOf("TV") })
        assertTrue(aniList.requests.all { it.seasonYear == 2020 })
        assertTrue(aniList.requests.all { it.source == "ORIGINAL" })
        assertTrue(aniList.requests.all { it.country == "JP" })
    }

    @Test
    fun `paging slices the full local ranking instead of refetching one page`() = runTest {
        val aniList = FakeAniList(
            candidates = (1..5).map { id ->
                node(100 + id, "Title $id", listOf("Action"), listOf("Magic"))
            }
        )
        val repository = repository(aniList)
        val query = RecommendationQuery(
            tasteGenres = listOf("Action"),
            tasteTags = listOf("Magic"),
            settings = RecommendationSettings(limit = 2, excludeLibrary = false)
        )

        val first = repository.recommend(query)
        val second = repository.recommend(query.copy(offset = first.nextOffset))

        assertEquals(5, first.total)
        assertEquals(2, first.items.size)
        assertEquals(2, first.nextOffset)
        assertEquals(2, second.items.size)
        assertEquals(4, second.nextOffset)
        assertTrue(first.items.map { it.anime.id }.intersect(second.items.map { it.anime.id }.toSet()).isEmpty())
    }

    @Test
    fun `a later page reuses the first ranking instead of touching AniList again`() = runTest {
        val seed = node(99, "Seed Show", listOf("Action"), listOf("Magic"))
        val aniList = FakeAniList(
            detail = seed,
            candidates = (1..4).map { id ->
                node(100 + id, "Title $id", listOf("Action"), listOf("Magic"))
            }
        )
        val repository = repository(aniList)
        val query = RecommendationQuery(
            seedAnimeId = 99,
            settings = RecommendationSettings(limit = 2, excludeLibrary = false)
        )

        val first = repository.recommend(query)
        val requestsAfterFirstPage = aniList.requests.size
        val second = repository.recommend(query.copy(offset = first.nextOffset))

        assertEquals(2, first.items.size)
        assertEquals(2, second.items.size)
        assertEquals(requestsAfterFirstPage, aniList.requests.size)
    }

    @Test
    fun `library mode builds a weighted profile and hides titles already on the list`() = runTest {
        val aniList = FakeAniList(
            library = library(
                LibraryRow(1, "Loved Action", listOf("Action"), listOf("Magic"), 92.0, "COMPLETED"),
                LibraryRow(2, "Loved Action 2", listOf("Action"), listOf("Magic"), 88.0, "COMPLETED"),
                LibraryRow(3, "Dropped Comedy", listOf("Comedy"), listOf("Romance"), 30.0, "DROPPED")
            ),
            candidates = listOf(
                node(1, "Loved Action", listOf("Action"), listOf("Magic")),
                node(10, "New Action", listOf("Action"), listOf("Magic")),
                node(11, "Action Drama", listOf("Action", "Drama"), listOf("Magic")),
                node(12, "Comedy Magic", listOf("Comedy"), listOf("Magic"))
            )
        )
        val repository = repository(aniList, viewerId = 7)
        val query = RecommendationQuery(
            settings = RecommendationSettings(limit = 10),
            fromLibrary = true
        )

        val page = repository.recommend(query)

        assertTrue(page.target.fromLibrary)
        assertNotNull(page.target.basis)
        assertTrue(page.target.genreWeights.keys.contains("action"))
        assertTrue(page.target.tagWeights.keys.contains("magic"))
        assertEquals(listOf(10, 11), page.items.map { it.anime.id })
        assertEquals(10, page.items.first().anime.id)
    }

    @Test
    fun `a custom list does not count the same entry twice`() = runTest {
        val base = library(
            LibraryRow(1, "One", listOf("Action"), listOf("Magic"), 90.0, "COMPLETED")
        )
        // AniList returns custom lists as additional groups. The same entry in a
        // status list and a custom list used to double its weight and inflate the
        // "From N titles" line.
        val duplicated = base.copy(
            lists = base.lists.orEmpty() + base.lists.orEmpty().map {
                it.copy(name = "Custom")
            }
        )
        val repository = repository(FakeAniList(library = duplicated), viewerId = 7)

        val page = repository.recommend(
            RecommendationQuery(
                settings = RecommendationSettings(excludeLibrary = false),
                fromLibrary = true
            )
        )

        assertEquals("From 1 title in your library", page.target.basis)
    }

    @Test
    fun `the library profile is cached until the list mutation version moves`() = runTest {
        val aniList = FakeAniList(
            library = library(
                LibraryRow(1, "One", listOf("Action"), listOf("Magic"), 90.0, "COMPLETED")
            ),
            candidates = listOf(node(2, "Two", listOf("Action"), listOf("Magic")))
        )
        val repository = repository(aniList, viewerId = 7)
        val query = RecommendationQuery(
            settings = RecommendationSettings(excludeLibrary = false),
            fromLibrary = true
        )

        repository.recommend(query)
        // A different page size misses the ranking cache, so this must still
        // exercise the taste cache rather than the cached ranking.
        repository.recommend(query.copy(settings = query.settings.copy(limit = 2)))
        assertEquals(1, aniList.libraryFetches)

        aniList.listMutationVersion.value = 1L
        repository.recommend(query.copy(settings = query.settings.copy(limit = 3)))
        assertEquals(2, aniList.libraryFetches)
    }

    @Test
    fun `library mode signed out fails with an actionable message`() = runTest {
        val repository = repository(FakeAniList(), viewerId = null)

        try {
            repository.recommend(RecommendationQuery(fromLibrary = true))
            fail("expected the signed-out failure")
        } catch (expected: RecommendationLibraryUnavailableException) {
            assertTrue(expected.message.orEmpty().contains("Sign in"))
        }
    }

    @Test
    fun `a seed title maps onto the engine's media row`() = runTest {
        val seed = node(
            id = 7,
            title = "Mapped",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Magic"),
            score = 88,
            studios = listOf("MAPPA"),
            status = "PLANNING"
        )
        val repository = repository(FakeAniList(detail = seed))

        val item: DatasetAnime = repository.seed(7)

        assertEquals("TV", item.type)
        assertEquals(12, item.episodes)
        assertEquals(88.0, item.score ?: 0.0, 0.0001)
        assertEquals(listOf("MAPPA"), item.studios)
        assertEquals("JP", item.countryOfOrigin)
        assertEquals("PLANNING", item.libraryStatus)
        assertEquals("AniList", item.dataSource)
    }

    @Test
    fun `an empty candidate answer is a page rather than an error`() = runTest {
        val repository = repository(FakeAniList(), viewerId = null)

        val page = repository.recommend(
            RecommendationQuery(
                tasteGenres = listOf("Action"),
                settings = RecommendationSettings(excludeLibrary = false)
            )
        )

        assertTrue(page.items.isEmpty())
        assertEquals(0, page.total)
        assertNull(page.target.seedAnimeId)
    }

    private data class LibraryRow(
        val id: Int,
        val title: String,
        val genres: List<String>,
        val tags: List<String>,
        val score: Double,
        val status: String
    )

    private fun library(vararg rows: LibraryRow): MediaListCollection = MediaListCollection(
        lists = listOf(
            MediaListGroup(
                name = "Completed",
                status = "COMPLETED",
                entries = rows.map { row ->
                    MediaListEntryItem(
                        status = row.status,
                        score = row.score,
                        updatedAt = 1_700_000_000,
                        media = node(
                            id = row.id,
                            title = row.title,
                            genres = row.genres,
                            tags = row.tags,
                            score = row.score.toInt()
                        )
                    )
                }
            )
        )
    )

    private fun node(
        id: Int,
        title: String,
        genres: List<String> = listOf("Action"),
        tags: List<String> = listOf("Magic"),
        score: Int = 80,
        adult: Boolean = false,
        studios: List<String> = emptyList(),
        status: String? = null
    ): MediaNode = MediaNode(
        id = id,
        title = MediaTitle(romaji = title, english = title),
        type = "ANIME",
        format = "TV",
        status = "FINISHED",
        episodes = 12,
        season = "WINTER",
        seasonYear = 2020,
        averageScore = score,
        popularity = 10_000,
        countryOfOrigin = "JP",
        genres = genres,
        tags = tags.map { MediaTag(name = it, rank = 80) },
        studios = StudioConnection(
            edges = studios.map { StudioEdge(isMain = true, node = StudioNode(name = it)) }
        ),
        source = "ORIGINAL",
        isAdult = adult,
        coverImage = null,
        mediaListEntry = status?.let { SimpleMediaListEntry(status = it) }
    )
}
