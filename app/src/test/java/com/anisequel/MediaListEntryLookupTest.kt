package com.anisequel

import com.anisequel.data.model.GraphQLError
import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MediaListEntryData
import com.anisequel.data.model.MediaListOptions
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.ViewerData
import com.anisequel.data.model.ViewerListOptions
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.network.AniListApiService
import com.anisequel.data.network.AniListErrorKind
import com.anisequel.data.network.AniListException
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.data.repository.AniListRepositoryImpl
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Pins the viewer-id resolution `getMediaListEntry` does before calling AniList.
 *
 * The live `MediaList(userId:)` field does not infer the user from the bearer
 * token: omitting `userId` used to ask for the wrong or no entry. The repository
 * must always send a numeric id, resolving one from the viewer when the caller
 * has none, and must not call the entry endpoint when that lookup fails.
 */
class MediaListEntryLookupTest {

    @Test
    fun `a missing user id resolves the viewer and sends that id`() = runTest {
        val service = EntryService(
            viewer = { GraphQLResponse(ViewerData(ViewerProfile(id = 42, name = "viewer"))) },
            entry = {
                GraphQLResponse(
                    MediaListEntryData(
                        entry = SimpleMediaListEntry(id = 9, mediaId = 101, status = "CURRENT"),
                        viewer = ViewerListOptions(MediaListOptions(scoreFormat = "POINT_100"))
                    )
                )
            }
        )
        val repository = AniListRepositoryImpl(service)

        val result = repository.getMediaListEntry(mediaId = 101, userId = null)

        assertTrue(result.isSuccess)
        assertEquals(1, service.viewerCalls)
        assertEquals(1, service.entryCalls)
        val request = service.entryRequests.single()
        assertEquals(GraphQLQueries.GET_MEDIA_LIST_ENTRY, request.query)
        assertEquals(101, request.variables["mediaId"])
        assertEquals(42, request.variables["userId"])
        assertEquals("POINT_100", result.getOrThrow().scoreFormat)
    }

    @Test
    fun `an explicit user id is sent without a viewer lookup`() = runTest {
        val service = EntryService(
            viewer = { error("the viewer must not be fetched when an id is given") },
            entry = {
                GraphQLResponse(
                    MediaListEntryData(
                        entry = SimpleMediaListEntry(id = 9, mediaId = 101, status = "CURRENT")
                    )
                )
            }
        )
        val repository = AniListRepositoryImpl(service)

        val result = repository.getMediaListEntry(mediaId = 101, userId = 7)

        assertTrue(result.isSuccess)
        assertEquals(0, service.viewerCalls)
        assertEquals(1, service.entryCalls)
        val request = service.entryRequests.single()
        assertEquals(101, request.variables["mediaId"])
        assertEquals(7, request.variables["userId"])
    }

    @Test
    fun `a failed viewer lookup propagates and never asks for the entry`() = runTest {
        val service = EntryService(
            viewer = {
                GraphQLResponse(
                    data = null,
                    errors = listOf(GraphQLError("Internal Server Error", status = 500))
                )
            },
            entry = { error("the entry endpoint must not be called after a failed viewer lookup") }
        )
        val repository = AniListRepositoryImpl(service)

        val result = repository.getMediaListEntry(mediaId = 101, userId = null)

        assertTrue(result.isFailure)
        assertEquals(AniListErrorKind.SERVER, (result.exceptionOrNull() as AniListException).kind)
        assertEquals(1, service.viewerCalls)
        assertEquals(0, service.entryCalls)
    }

    /**
     * Serves only the two endpoints this test exercises; every other member of
     * the forty-method interface fails loudly through the proxy.
     */
    private class EntryService(
        private val viewer: () -> GraphQLResponse<ViewerData>,
        private val entry: () -> GraphQLResponse<MediaListEntryData>
    ) : AniListApiService by unsupportedApi() {

        var viewerCalls = 0
            private set
        var entryCalls = 0
            private set
        val entryRequests = mutableListOf<GraphQLRequest>()

        override suspend fun getViewer(request: GraphQLRequest): GraphQLResponse<ViewerData> {
            viewerCalls++
            return viewer()
        }

        override suspend fun getMediaListEntry(
            request: GraphQLRequest
        ): GraphQLResponse<MediaListEntryData> {
            entryCalls++
            entryRequests += request
            return entry()
        }
    }
}

/** An `AniListApiService` whose unserved members throw instead of inventing data. */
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
