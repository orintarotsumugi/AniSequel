package com.anisequel.nextup

import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.PageInfo
import com.anisequel.data.model.PlanningMediaData
import com.anisequel.data.model.PlanningMediaPage
import com.anisequel.data.network.AniListApiService
import com.anisequel.data.repository.AniListPlanningSource
import com.anisequel.data.repository.AniListRepositoryImpl
import com.anisequel.domain.discovery.DiscoveryMediaType
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Planning-only walk.
 *
 * This exists because the obvious reuse - asking `getUserAnimeList` for the pool
 * - would either drop the synopsis and tags or inflate every dashboard load to
 * carry them. The dedicated query is paginated, so the two things worth pinning
 * are that it follows `hasNextPage` to the end and that a failure half-way is a
 * failure, not a truncated pool.
 */
class NextUpRepositoryPlanningTest {

    private fun page(
        ids: List<Int>,
        hasNext: Boolean
    ): GraphQLResponse<PlanningMediaData> = GraphQLResponse(
        data = PlanningMediaData(
            page = PlanningMediaPage(
                pageInfo = PageInfo(hasNextPage = hasNext),
                mediaList = ids.map { id ->
                    MediaListEntryItem(id = id, media = MediaNode(id = id, type = "ANIME"))
                }
            )
        )
    )

    @Test
    fun `the walk follows hasNextPage and de-duplicates ids across pages`() = runTest {
        val service = PlanningService { page ->
            when (page) {
                1 -> page(listOf(1, 2), hasNext = true)
                2 -> page(listOf(2, 3), hasNext = false)
                else -> error("the walk asked for an unexpected page $page")
            }
        }

        val result = AniListRepositoryImpl(service)
            .getPlanningMedia(userId = 7, mediaType = "ANIME", forceRefresh = true)

        assertEquals(listOf(1, 2, 3), result.getOrNull()?.map { it.id })
        assertEquals(listOf(1, 2), service.pages)
    }

    @Test
    fun `a failed page fails the whole read instead of caching a prefix`() = runTest {
        val service = PlanningService { page ->
            when (page) {
                1 -> page(listOf(1, 2), hasNext = true)
                2 -> throw IllegalStateException("network lost on page two")
                else -> error("the walk did not restart from page one")
            }
        }
        val repository = AniListRepositoryImpl(service)

        assertTrue(repository.getPlanningMedia(7, "ANIME").isFailure)
        assertTrue(
            "an incomplete pool must not be reused as if it were the whole list",
            repository.getPlanningMedia(7, "ANIME").isFailure
        )
        assertEquals(listOf(1, 2, 1, 2), service.pages)
    }

    @Test
    fun `a non-forced read is served from the planning cache`() = runTest {
        val service = PlanningService { page ->
            if (page == 1) page(listOf(1), hasNext = false) else error("unexpected page $page")
        }
        val repository = AniListRepositoryImpl(service)

        repository.getPlanningMedia(7, "ANIME")
        repository.getPlanningMedia(7, "ANIME")
        assertEquals(listOf(1), service.pages)

        repository.getPlanningMedia(7, "ANIME", forceRefresh = true)
        assertEquals(listOf(1, 1), service.pages)
    }

    @Test
    fun `a page with no pageInfo is malformed, not the end of the list`() = runTest {
        val service = PlanningService { page ->
            if (page != 1) error("unexpected page $page")
            GraphQLResponse(
                data = PlanningMediaData(
                    page = PlanningMediaPage(
                        pageInfo = null,
                        mediaList = listOf(
                            MediaListEntryItem(media = MediaNode(id = 1, type = "ANIME"))
                        )
                    )
                )
            )
        }
        val result = AniListRepositoryImpl(service)
            .getPlanningMedia(7, "ANIME", forceRefresh = true)
        assertTrue(result.isFailure)
    }

    @Test
    fun `the adapter source drops a node from the other media namespace`() = runTest {
        val service = PlanningService { page ->
            if (page != 1) error("unexpected page $page")
            GraphQLResponse(
                data = PlanningMediaData(
                    page = PlanningMediaPage(
                        pageInfo = PageInfo(hasNextPage = false),
                        mediaList = listOf(
                            MediaListEntryItem(
                                media = MediaNode(id = 1, type = "ANIME")
                            ),
                            MediaListEntryItem(
                                media = MediaNode(id = 2, type = "MANGA")
                            )
                        )
                    )
                )
            )
        }
        val source = AniListPlanningSource(AniListRepositoryImpl(service), userId = 7)

        val anime = source.load(DiscoveryMediaType.ANIME, forceRefresh = true)
        assertEquals(listOf(1), anime.getOrThrow().map { it.key.mediaId })
        assertEquals(
            "a manga id is not reusable as an anime id just because the number exists",
            DiscoveryMediaType.ANIME,
            anime.getOrThrow().single().key.mediaType
        )
    }

    @Test
    fun `an invalid type fails before a request is made`() = runTest {
        val service = PlanningService { error("no request should be made") }
        val result = AniListRepositoryImpl(service)
            .getPlanningMedia(7, "LIGHT_NOVEL", forceRefresh = true)
        assertTrue(result.isFailure)
        assertTrue(service.pages.isEmpty())
    }
}

/**
 * Delegates every unserved call to a proxy that throws, so this test only has to
 * name the one endpoint it actually exercises.
 */
private class PlanningService(
    private val onPage: (Int) -> GraphQLResponse<PlanningMediaData>
) : AniListApiService by unsupportedApi() {

    val pages = mutableListOf<Int>()

    override suspend fun getNextUpPlanning(
        request: GraphQLRequest
    ): GraphQLResponse<PlanningMediaData> {
        val page = request.variables["page"] as? Int
            ?: error("the Planning query must carry a page variable")
        pages += page
        return onPage(page)
    }
}

private fun unsupportedApi(): AniListApiService {
    val handler = InvocationHandler { proxy, method, args ->
        when (method.name) {
            "toString" -> "UnsupportedAniListApiService"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.firstOrNull()
            else -> throw UnsupportedOperationException("${method.name} is not served by this test")
        }
    }
    return Proxy.newProxyInstance(
        AniListApiService::class.java.classLoader,
        arrayOf(AniListApiService::class.java),
        handler
    ) as AniListApiService
}
