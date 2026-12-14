package com.anisequel

import com.anisequel.data.model.FavouriteSubject
import com.anisequel.data.model.GraphQLError
import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaDetailData
import com.anisequel.data.model.MediaEntryEdit
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.ToggleFavouriteData
import com.anisequel.data.model.ToggleFavouritePayload
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.network.AniListApiService
import com.anisequel.data.network.GraphQLQueries
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.AniListRepositoryImpl
import com.anisequel.ui.components.detail.DetailFavouriteState
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.favouriteGuard
import com.anisequel.ui.viewmodel.MediaDetailStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * The title page's favourite action, from the document AniList receives to the
 * heart on screen.
 *
 * ## The bug this is built around
 *
 * `ToggleFavourite` answers with the viewer's favourite **connections**, and those
 * are paginated. Deriving the new state from membership in that answer - "is the id
 * in the list I got back" - clears the heart after a successful add as soon as the
 * account has more favourites than one page holds. That snap-back shipped in the
 * reference client this feature was studied from, and it is the reason nothing here
 * reads the mutation's payload: the call's success is the confirmation, and these
 * tests pin that the state survives a payload with no connection in it at all.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FavouriteToggleTest {

    // ---------------------------------------------------------------- documents

    @Test
    fun `the detail query asks for the viewer's favourite state`() {
        val query = GraphQLQueries.getMediaDetailQuery("ANIME")

        assertTrue(
            "the heart has nothing to draw unless the detail answer carries the state",
            query.contains("isFavourite")
        )
        assertTrue(
            "a blocked title must be known before its heart is drawn enabled",
            query.contains("isFavouriteBlocked")
        )
    }

    @Test
    fun `the favourite mutation names exactly one kind of media`() {
        val anime = GraphQLQueries.toggleFavouriteQuery(FavouriteSubject.ANIME)
        assertTrue("anime must be favourited by animeId", anime.contains("animeId: \$mediaId"))
        assertFalse("a document naming both ids is rejected by AniList", anime.contains("mangaId"))

        val manga = GraphQLQueries.toggleFavouriteQuery(FavouriteSubject.MANGA)
        assertTrue("manga must be favourited by mangaId", manga.contains("mangaId: \$mediaId"))
        assertFalse("a document naming both ids is rejected by AniList", manga.contains("animeId"))
    }

    @Test
    fun `a character, a creator and a studio are favourited by their own id`() {
        val expected = listOf(
            FavouriteSubject.CHARACTER to "characterId",
            FavouriteSubject.STAFF to "staffId",
            FavouriteSubject.STUDIO to "studioId"
        )

        expected.forEach { (subject, argument) ->
            val query = GraphQLQueries.toggleFavouriteQuery(subject)
            assertTrue("$subject must be sent as $argument", query.contains("$argument: \$mediaId"))
            assertFalse(
                "a document naming two ids is rejected by AniList",
                query.contains("animeId") || query.contains("mangaId")
            )
            // A person and a studio are the same mutation as a title, so it has to be
            // classified as a write in the same way - see the test above.
            assertTrue(query.trimStart().startsWith("mutation"))
        }
    }

    @Test
    fun `favouriting a person sends the id in that person's namespace`() = runTest {
        val service = FavouriteService(
            detail = { detail(isFavourite = false) },
            toggle = { toggled() }
        )
        val repository = AniListRepositoryImpl(service)

        // `Staff(42)` and `Character(42)` are different people; the argument is what
        // tells AniList which one this is.
        assertTrue(repository.setEntityFavourite(FavouriteSubject.STAFF, 42, true).isSuccess)

        assertEquals(1, service.toggleCalls)
        assertTrue(service.toggleQueries.single().contains("staffId"))
        assertEquals(42, service.toggleVariables.single()["mediaId"])
    }

    @Test
    fun `the favourite mutation is a write and asks for no favourites page`() {
        val query = GraphQLQueries.toggleFavouriteQuery(FavouriteSubject.ANIME)

        // The repository's `isReadOnly` looks for the word: a mutation that looked
        // like a read would be folded into the request coalescer with a concurrent
        // identical one, and one of two taps would never reach the server.
        assertTrue(
            "a mutation must start with `mutation`",
            query.trimStart().startsWith("mutation")
        )
        // The whole snap-back bug is answered here: no connection is requested, so
        // no connection can be consulted.
        assertFalse("the payload must not carry a favourites page", query.contains("nodes"))
        assertFalse("the payload must not carry a favourites page", query.contains("pageInfo"))
    }

    /**
     * The heart on screen follows a confirmed write.
     *
     * This *was* broken in the first pass: the flag was published from a lambda
     * inside `Result.onSuccess`, typed `Nothing` and never run, and it was keyed by
     * the caller's raw type - so the write reached AniList, the detail cache was
     * patched, and the store that draws the page kept the pre-write state until the
     * title was closed and reopened. The repository is the real one and the API is
     * the double: a double that inverts the request is what hid this from the first
     * version of this test.
     */
    @Test
    fun `a confirmed toggle reaches the store through the repository's own write`() = runTest {
        val repository = AniListRepositoryImpl(
            FavouriteService(
                detail = { detail(isFavourite = false) },
                toggle = { toggled() }
            )
        )
        val key = MediaCoverKey("ANIME", 1)

        assertTrue(repository.setFavourite(1, "ANIME", true).isSuccess)

        assertEquals(
            "the store's collector has nothing to apply unless the write publishes the flag",
            mapOf(key to true),
            repository.favouriteStates.value
        )
    }

    @Test
    fun `a payload with no favourite connection still confirms the toggle`() = runTest {
        // Exactly what the document asks for: a `Favorites` object and nothing in it.
        val service = FavouriteService(
            detail = { detail(isFavourite = false) },
            toggle = { toggled() }
        )
        val repository = AniListRepositoryImpl(service)

        // The node has to be cached before the write: the point of the patch is that
        // the title the reader has open is repaired in place, not re-bought. Without
        // this read there is nothing to patch and the assertion below would be
        // testing the double's answer instead of the write.
        repository.getMediaDetail(1, "ANIME").getOrThrow()

        assertTrue(repository.setFavourite(1, "ANIME", true).isSuccess)
        assertEquals(1, service.toggleCalls)
        assertTrue(service.toggleQueries.single().contains("animeId"))

        // And the write is what the page is served from afterwards: no second
        // detail request, and no read-back that could answer from a stale page.
        val node = repository.getMediaDetail(1, "ANIME").getOrThrow()
        assertEquals(true, node.isFavourite)
        assertEquals("the cache is patched, not re-bought", 1, service.detailCalls)
    }

    // ------------------------------------------------------------------- caching

    @Test
    fun `anime and manga with one number keep separate favourite state`() = runTest {
        val service = FavouriteService(
            detail = { detail(isFavourite = false) },
            toggle = { toggled() }
        )
        val repository = AniListRepositoryImpl(service)
        repository.getMediaDetail(1, "ANIME").getOrThrow()
        repository.getMediaDetail(1, "MANGA").getOrThrow()

        assertTrue(repository.setFavourite(1, "MANGA", true).isSuccess)

        assertEquals(
            "the anime sharing this id was not favourited",
            false,
            repository.getMediaDetail(1, "ANIME").getOrThrow().isFavourite
        )
        assertEquals(
            "the manga id was favourited",
            true,
            repository.getMediaDetail(1, "MANGA").getOrThrow().isFavourite
        )
        assertTrue(service.toggleQueries.single().contains("mangaId"))
        assertEquals(1, service.toggleVariables.single()["mediaId"])
    }

    @Test
    fun `a rejected toggle leaves the cached state alone and publishes nothing`() = runTest {
        val service = FavouriteService(
            detail = { detail(isFavourite = false) },
            toggle = { GraphQLResponse(null, listOf(GraphQLError("Invalid token", 400))) }
        )
        val repository = AniListRepositoryImpl(service)
        repository.getMediaDetail(1, "ANIME").getOrThrow()

        val result = repository.setFavourite(1, "ANIME", true)

        assertTrue("a GraphQL error has to reach the caller as a failure", result.isFailure)
        assertEquals(
            "a failed write must not claim a favourite",
            false,
            repository.getMediaDetail(1, "ANIME").getOrThrow().isFavourite
        )
        assertTrue(
            "a failed write must not publish a flag to the screens",
            repository.favouriteStates.value.isEmpty()
        )
    }

    // -------------------------------------------------------------------- store

    @Test
    fun `a confirmed favourite reaches the node the page is reopened with`() = runTest {
        val repository = favouriteRepository(MediaNode(id = 7, type = "ANIME", isFavourite = false))
        // Uncapped scope rather than the test's own: the store keeps a collector of
        // the repository's flags for its whole life, which is the point, and
        // `runTest` would wait for that collector forever.
        val store = MediaDetailStore(
            repository = repository,
            scope = CoroutineScope(Dispatchers.Unconfined),
            isDemo = false
        )
        val key = MediaCoverKey("ANIME", 7)

        store.load(7, "ANIME")
        assertEquals(false, store.details.value[key]?.isFavourite)

        // What `AniListRepositoryImpl.setFavourite` publishes after a confirmed call.
        repository.flags.value = mapOf(key to true)

        assertEquals(
            "reopening the title must not restore the state from before the write",
            true,
            store.details.value[key]?.isFavourite
        )
        assertEquals("the repair costs no request", 1, repository.detailCalls)
    }

    // -------------------------------------------------------------------- state

    @Test
    fun `a tap shows the new state before the request answers`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val editor = RecordingEditor {
            gate.await()
            Result.success(Unit)
        }
        val state = DetailFavouriteState()
        val media = MediaNode(id = 3, type = "ANIME", isFavourite = false)

        state.toggle(media, editor, this) {}
        assertEquals("the heart fills on the press", true, state.current(media))
        assertTrue("the control refuses a second tap while this is out", state.isBusy)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, state.current(media))
        assertFalse(state.isBusy)
        assertEquals(listOf(Triple(3, "ANIME", true)), editor.calls)
    }

    @Test
    fun `a second tap while the first is in flight is dropped`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val editor = RecordingEditor {
            gate.await()
            Result.success(Unit)
        }
        val state = DetailFavouriteState()
        val media = MediaNode(id = 4, type = "MANGA", isFavourite = false)

        state.toggle(media, editor, this) {}
        state.toggle(media, editor, this) {}
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("one press must send one write", 1, editor.calls.size)
        assertEquals(
            "and the only write is the one the first press asked for",
            true,
            editor.calls.single().third
        )
    }

    @Test
    fun `two presses on one frame send one write`() {
        // The frame, not a coroutine: see [FavouriteToggleKernel]. The request runs
        // where it is called, so the second press below happens while the first write
        // is still out - which is exactly the window the class used to leave open.
        val sent = mutableListOf<Boolean>()
        val kernel = FavouriteToggleKernel()

        kernel.toggle(serverSays = false) { target ->
            sent += target
            // The other tap on the same frame, before this write returns.
            kernel.toggle(serverSays = false) { other ->
                sent += other
                Result.success(Unit)
            }
            Result.success(Unit)
        }

        assertEquals("one press must send one write", listOf(true), sent)
    }

    @Test
    fun `the page refuses a press on the same guard the kernel tests`() {
        val state = DetailFavouriteState()
        val gate = CompletableDeferred<Unit>()

        assertFalse("a page with no request out accepts a press", state.pressedMeanwhile())

        state.toggle(MediaNode(id = 11, type = "ANIME", isFavourite = false), RecordingEditor {
            gate.await()
            Result.success(Unit)
        }, CoroutineScope(Dispatchers.Unconfined)) {}
        // The gate keeps the request out, so the coroutine has suspended and the
        // launch has returned. The guard was taken by the press before that coroutine
        // existed: this assertion runs on the test's thread, straight after the call.
        assertTrue(
            "the press, not the coroutine, has to take the guard",
            state.pressedMeanwhile()
        )

        gate.complete(Unit)
        assertFalse("the guard is released when the request ends", state.pressedMeanwhile())

        // And the rule itself: a press while one is out, or with nothing to invert,
        // is refused synchronously.
        assertFalse(favouriteGuard(inFlight = true, serverSays = false))
        assertFalse(favouriteGuard(inFlight = false, serverSays = null))
        assertTrue(favouriteGuard(inFlight = false, serverSays = false))
    }

    @Test
    fun `an unknown state is never inverted, even with a write in flight`() {
        val sent = mutableListOf<Boolean>()
        val kernel = FavouriteToggleKernel()

        kernel.toggle(serverSays = null) { target -> sent += target; Result.success(Unit) }

        assertTrue("a heart with no answer has nothing to invert", sent.isEmpty())
        assertNull(kernel.current(serverSays = null))
        assertFalse(kernel.isBusy)
    }

    @Test
    fun `a failed toggle restores the previous state and reports why`() = runTest {
        val editor = RecordingEditor { Result.failure(IllegalStateException("No connection")) }
        val state = DetailFavouriteState()
        val media = MediaNode(id = 5, type = "ANIME", isFavourite = false)
        var reported: String? = null

        state.toggle(media, editor, this) { reported = it }
        advanceUntilIdle()

        assertEquals("the heart goes back to what the server still has", false, state.current(media))
        assertFalse(state.isBusy)
        assertEquals("No connection", reported)
    }

    @Test
    fun `an unknown favourite state is not inverted`() = runTest {
        val editor = RecordingEditor { Result.success(Unit) }
        val state = DetailFavouriteState()
        val media = MediaNode(id = 6, type = "ANIME", isFavourite = null)

        assertNull("the page has not been told, so it must not claim a state", state.current(media))
        state.toggle(media, editor, this) {}
        advanceUntilIdle()

        assertTrue("an unknown state must not be sent as a favourite", editor.calls.isEmpty())
        assertNull(state.current(media))
    }

    @Test
    fun `the merge keeps an unknown favourite unknown and a known one known`() {
        val summary = MediaNode(id = 8, type = "ANIME")
        val detail = MediaNode(id = 8, type = "ANIME", isFavourite = false)

        val merged = summary.withDetail(detail)
        assertEquals("a detail answer is the one source of the flag", false, merged.isFavourite)

        // A relation hop re-merges a page that already carries the flag with a node
        // that has not asked for it; the known answer must survive.
        val remerged = merged.withDetail(MediaNode(id = 8, type = "ANIME"))
        assertEquals(false, remerged.isFavourite)
        // And an unanswered flag stays unanswered rather than becoming "not a
        // favourite", which would offer a tap that changes an account.
        assertNull(summary.withDetail(MediaNode(id = 8, type = "ANIME")).isFavourite)
    }

    @Test
    fun `a blocked title is known to be blocked through the merge`() {
        val merged = MediaNode(id = 9, type = "ANIME")
            .withDetail(MediaNode(id = 9, type = "ANIME", isFavourite = false, isFavouriteBlocked = true))

        assertEquals(true, merged.isFavouriteBlocked)
    }

    // ------------------------------------------------------------------- doubles

    private fun detail(isFavourite: Boolean) = GraphQLResponse(
        MediaDetailData(MediaNode(id = 1, type = "ANIME", isFavourite = isFavourite))
    )

    /**
     * What AniList answers `ToggleFavourite` with.
     *
     * The endpoint is declared `GraphQLResponse<ToggleFavouriteData>`, so a double
     * has to answer with that type. Returning an inferred `GraphQLResponse<T>` from a
     * `{ ... }` lambda does not do - it is consistent with any `T`, and the suite it
     * was written for silently folded every favourite write into the read path.
     */
    private fun toggled() = GraphQLResponse(ToggleFavouriteData(ToggleFavouritePayload("Favorites")))

    /**
     * The two endpoints this test uses, on a proxy that refuses the other forty.
     *
     * The same shape `NextUpRepositoryPlanningTest` uses: an interface with forty
     * members is not worth forty stub bodies, and a method this double does not serve
     * should fail loudly rather than answer something invented.
     */
    private class FavouriteService(
        private val detail: () -> GraphQLResponse<MediaDetailData>,
        private val toggle: () -> GraphQLResponse<ToggleFavouriteData>
    ) : AniListApiService by unsupportedApi() {

        var detailCalls = 0
            private set
        var toggleCalls = 0
            private set
        val toggleQueries = mutableListOf<String>()
        val toggleVariables = mutableListOf<Map<String, Any?>>()

        override suspend fun getMediaDetail(request: GraphQLRequest): GraphQLResponse<MediaDetailData> {
            detailCalls++
            return detail()
        }

        override suspend fun toggleFavourite(
            request: GraphQLRequest
        ): GraphQLResponse<ToggleFavouriteData> {
            toggleCalls++
            toggleQueries += request.query
            toggleVariables += request.variables
            return toggle()
        }
    }

    /**
     * An unsupported repository, with only the detail read and the flag it publishes.
     *
     * Each test builds its own: a `StateFlow` here is state, and a shared instance is
     * how one test's sign-out emptied the flags a test running beside it depended on.
     */
    private fun favouriteRepository(node: MediaNode) = object : FavouriteRepository {
        val flags = MutableStateFlow<Map<MediaCoverKey, Boolean>>(emptyMap())

        var detailCalls = 0
            private set

        override val favouriteStates: StateFlow<Map<MediaCoverKey, Boolean>>
            get() = flags

        override suspend fun getMediaDetail(mediaId: Int, mediaType: String?): Result<MediaNode> {
            detailCalls++
            return Result.success(node)
        }

        // The base interface delegates this to nothing, so a double that keeps its
        // own flags has to empty them here or a sign-out in one test leaks into the
        // next.
        override fun favouriteStatesCleared() {
            flags.value = emptyMap()
        }
    }

    /**
     * The repository interface's own default bodies, with a proxy nowhere near them.
     *
     * `unsupportedRepository()` below answers through a Java `InvocationHandler`,
     * and that is not a neutral shortcut for a double that is passed to the real
     * `AniListRepositoryImpl`: the interface's default bodies are what a proxy
     * calls, and the route a write takes through them is not the one these tests
     * are about. Re-declaring the parent rebinds every default to the interface
     * itself, so [FavouriteRepository] implements one method and inherits the rest
     * from Kotlin source; the parent's few members with no default body are declared
     * here and throw, so a test that reached one by accident fails loudly.
     */
    private interface FavouriteRepository : AniListRepository {
        // The parent's members with no default body. A fake that omits one does not
        // compile, so they are declared here and fail loudly rather than answering
        // something this test never asked for.
        override suspend fun getViewer(): Result<ViewerProfile> = unsupported()
        override suspend fun getUserByName(userName: String): Result<ViewerProfile> =
            unsupported()

        override suspend fun getUserAnimeList(
            userId: Int,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = unsupported()

        override suspend fun getUserAnimeListByUsername(
            userName: String,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = unsupported()

        override suspend fun addToPlanning(mediaId: Int): Result<SimpleMediaListEntry> =
            unsupported()

        override fun getDemoProfile(): ViewerProfile = unsupported()
        override fun getDemoAnimeList(): MediaListCollection = unsupported()

        private fun <T> unsupported(): T =
            throw UnsupportedOperationException("not used by this test")
    }

    /** Records what the page asked for, and answers with [onFavourite]. */
    private class RecordingEditor(
        private val onFavourite: suspend () -> Result<Unit>
    ) : EntryEditor {

        val calls = mutableListOf<Triple<Int, String?, Boolean>>()

        override suspend fun load(mediaId: Int): Result<SimpleMediaListEntry> =
            Result.success(SimpleMediaListEntry(mediaId = mediaId))

        override suspend fun save(edit: MediaEntryEdit): Result<SimpleMediaListEntry> =
            Result.failure(UnsupportedOperationException("not this test"))

        override suspend fun delete(entryId: Int): Result<Unit> =
            Result.failure(UnsupportedOperationException("not this test"))

        override suspend fun setFavourite(
            mediaId: Int,
            mediaType: String?,
            favourite: Boolean
        ): Result<Unit> {
            calls += Triple(mediaId, mediaType, favourite)
            return onFavourite()
        }
    }
}

/** An `AniListApiService` whose every member throws unless a double overrides it. */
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

/** The same, for [AniListRepository]. */
private fun unsupportedRepository(): AniListRepository {
    val handler = InvocationHandler { proxy, method, args ->
        when (method.name) {
            "toString" -> "UnsupportedAniListRepository"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.firstOrNull()
            else -> throw UnsupportedOperationException("${method.name} is not served by this test")
        }
    }
    return Proxy.newProxyInstance(
        AniListRepository::class.java.classLoader,
        arrayOf(AniListRepository::class.java),
        handler
    ) as AniListRepository
}
