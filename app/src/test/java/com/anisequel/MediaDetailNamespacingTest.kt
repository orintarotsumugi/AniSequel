package com.anisequel

import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.viewmodel.MediaDetailStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A detail fetch must be scoped to one AniList media namespace, and the cache that
 * holds the answer must be scoped with it.
 *
 * ## The bug
 *
 * AniList media ids are **unique per namespace, not globally**: `anime/1` and
 * `manga/1` are different entities that happen to share a number. The detail query
 * asked `Media(id: $id)` with no type, so AniList resolved the id against both and
 * answered with whichever it preferred, and the result was cached under the bare id.
 *
 * Two distinct failures fell out of that one mistake:
 *
 *  - **Wrong content.** Opening a manga rendered the anime sharing that id - its
 *    title, synopsis, cast and relations.
 *  - **Missing content.** Where the id matched nothing in the manga namespace,
 *    AniList answered 404, `require("That entry is no longer available on
 *    AniList.")` threw, and `MediaDetailStore` swallowed the failure *by design*.
 *    The page was left with the thin summary node: no cast, no staff, no
 *    relations. That is the "the relations and the character list don't work"
 *    report, and it came from a sheet that was flawless for every anime - which is
 *    exactly why it read as a missing feature rather than a wrong id.
 *
 * `MediaCoverKey` documents the same collision for cover art, where
 * `getMediaCoversQuery` already keeps the two apart by keying each answer on the
 * media type as well as the id. The detail path is the one that was missed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaDetailNamespacingTest {

    /**
     * The headline regression: the same id in two namespaces must produce two
     * entries, not one entry served twice.
     *
     * Asserted through [MediaDetailStore] rather than the repository, because the
     * store is where a collision would survive a session - the repository's cache
     * is cleared wholesale at a soft cap, while the store keeps answering from
     * what it holds.
     */
    @Test
    fun `an anime and a manga sharing an id are two different details`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 1, mediaType = "ANIME")
        store.load(mediaId = 1, mediaType = "MANGA")
        advanceUntilIdle()

        assertEquals(
            "the two namespaces must be fetched separately; a shared id resolved " +
                "once is how a manga opened to an anime's synopsis",
            listOf("ANIME" to 1, "MANGA" to 1),
            repository.requests.toList()
        )
        assertTrue(
            "both namespaces have to be requested, not deduplicated into one",
            repository.requests.size == 2
        )
    }

    /**
     * The cached read has to be namespaced too, not just the write.
     *
     * A store that fetches correctly but reads back by bare id still serves the
     * anime's node to the manga's card - and the fold that performs is invisible,
     * because the card simply keeps rendering a synopsis that is not its own.
     */
    @Test
    fun `a cached read for the other namespace misses`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 1, mediaType = "ANIME")
        advanceUntilIdle()

        assertNotNull("the anime's own cache entry must be there", store.cached(1, "ANIME"))
        assertNull(
            "a manga must not be answered out of the anime's cache entry",
            store.cached(1, "MANGA")
        )
    }

    /** Re-opening a title must not spend a second request. */
    @Test
    fun `re-opening the same title reuses the cached detail`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 7, mediaType = "MANGA")
        advanceUntilIdle()
        store.load(mediaId = 7, mediaType = "MANGA")
        advanceUntilIdle()

        assertEquals("a re-open must not refetch", 1, repository.requests.size)
    }

    /**
     * Whatever the store keeps has to be bounded, and the bound must not drop the
     * title that was just opened.
     *
     * ## The bug
     *
     * The fetch cache was LRU-bounded at [MediaDetailStore.MAX_ENTRIES], but the
     * published map the screens read was `_details.value + (id to node)` for the
     * life of the store. So the 251st title evicted an entry from one map and
     * left the node itself reachable from the other: the cap was nominal, and a
     * long session held every synopsis, cast and studio tree it had ever opened.
     * Nothing visibly breaks when this map drops an entry, which is why the leak
     * went unnoticed.
     *
     * The second assertion is the one that matters at the call site. A sheet reads
     * this map for the node it is showing, and it was published by opening - so
     * the entry just opened must survive its own publication even when that
     * publication is what pushes the map past the bound.
     */
    @Test
    fun `the published details map is bounded without dropping the newest entry`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)
        val total = MediaDetailStore.MAX_ENTRIES + 1

        repeat(total) { index -> store.load(mediaId = index + 1, mediaType = "ANIME") }
        advanceUntilIdle()

        assertTrue(
            "the published map held ${store.details.value.size} nodes after $total " +
                "fetches; the fetch cache's bound has to bound what the screens keep " +
                "reachable too",
            store.details.value.size <= MediaDetailStore.MAX_ENTRIES
        )
        assertNotNull(
            "the entry just opened has to survive its own publication - the sheet " +
                "on screen reads it back by id",
            store.details.value[MediaCoverKey("ANIME", total)]
        )
    }

    /**
     * The type has to be normalised on the way in, or the cache misses on a title it
     * already holds. AniList's enum is uppercase and so is what the parser produces,
     * but a hand-built node can carry either, so `MediaCoverKey` normalises in its
     * constructor and every key - store, cover query or hand-built - agrees.
     */
    @Test
    fun `the type is normalised so casing cannot cause a miss`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 9, mediaType = "manga")
        advanceUntilIdle()
        store.load(mediaId = 9, mediaType = "MANGA")
        advanceUntilIdle()

        assertEquals(
            "lower and upper case are the same AniList type and must be one entry",
            1,
            repository.requests.size
        )
        assertNotNull(store.cached(9, "ManGa"))
    }

    /**
     * An untyped fetch still works, and lands in a namespace of its own so it can
     * never be served to a caller that asked for a specific one.
     *
     * Some summary nodes cannot supply a type; that is a reason for the untyped form
     * to exist, not a reason for the typed one to become unreliable.
     */
    @Test
    fun `an untyped fetch is kept apart from a typed one`() = runTest {
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 3, mediaType = null)
        advanceUntilIdle()

        assertNull("an untyped entry must not answer a typed lookup", store.cached(3, "ANIME"))
        assertNotNull("but it must answer its own", store.cached(3, null))
    }

    /**
     * `MediaCoverKey` is the type the caches are keyed on, and it is the type whose
     * own doc records why. Its equality has to include the type - a key that
     * compared only on the id would silently reintroduce the whole bug in the data
     * type that is supposed to prevent it.
     */
    @Test
    fun `the cache key distinguishes the namespaces`() {
        assertTrue(
            "MediaCoverKey compares on id alone, which is the bug this work set out " +
                "to fix - everything keyed on it inherits the collision",
            MediaCoverKey("ANIME", 1) != MediaCoverKey("MANGA", 1)
        )
        assertEquals(MediaCoverKey("ANIME", 1), MediaCoverKey("ANIME", 1))
    }

    /**
     * A detail fetch that throws must not escape the store's coroutine.
     *
     * The store already treats a *failed* detail load as unremarkable - the sheet
     * keeps drawing the summary it was opened with - but that design only covers
     * the `Result.failure` half. A repository that throws instead used to take
     * the throw into `viewModelScope`, and Android answers an uncaught exception
     * there by closing the app while the detail sheet is opening. The spinner
     * must also clear, or the page shows a loading state for a request that has
     * already ended.
     */
    @Test
    fun `a detail fetch that throws is swallowed like a failure`() = runTest {
        val repository = RecordingRepository(throwOnDetail = true)
        val store = storeFor(repository, testScheduler)

        store.load(mediaId = 1, mediaType = "ANIME")
        advanceUntilIdle()

        assertNull(
            "a thrown fetch must not publish anything",
            store.details.value[MediaCoverKey("ANIME", 1)]
        )
        assertFalse(
            "the spinner outlived the request",
            store.loading.value.contains(MediaCoverKey("ANIME", 1))
        )
        // And the next open is allowed to try again: the in-flight guard has to
        // have been cleared, or one failed open disables that title for the
        // session.
        store.load(mediaId = 1, mediaType = "ANIME")
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)
    }

    /**
     * Friends has its own request and must own its own loading state. A cached
     * detail makes `loading` false while this request is still on the wire; using
     * the detail flag for the Info card made the Friends section disappear in
     * precisely that common case.
     */
    @Test
    fun `friends loading remains visible after cached detail has finished`() = runTest {
        val friendAnswer = CompletableDeferred<Result<List<MediaFriend>>>()
        val repository = RecordingRepository(friendsAnswer = friendAnswer)
        val store = storeFor(repository, testScheduler)
        val key = MediaCoverKey("ANIME", 1)

        store.load(1, "ANIME")
        advanceUntilIdle()
        assertFalse("the detail request has finished", key in store.loading.value)

        store.loadFriends(1, "ANIME")
        runCurrent()

        assertTrue("the separate friends request is still pending", key in store.friendsLoading.value)
        assertFalse("friends loading must not depend on detail loading", key in store.loading.value)

        friendAnswer.complete(Result.success(emptyList()))
        advanceUntilIdle()
        assertFalse("the friends marker clears when its request completes", key in store.friendsLoading.value)
    }

    /**
     * Timestamps follow cache membership, not fetch age.
     *
     * The old trim removed the oldest timestamp whenever the timestamp map
     * crossed the bound. Re-opening a fresh old title touches its LRU position
     * without changing its timestamp, so the next insert evicted a *newer*
     * cache entry while deleting the still-cached title's timestamp. That made
     * the cached title read as never fetched and spend the session re-fetching.
     */
    @Test
    fun `detail timestamps are pruned by cache membership rather than age`() = runTest {
        var clock = 700_000L
        val repository = RecordingRepository()
        val store = storeFor(repository, testScheduler) { clock }
        val oldestTitleRequests = { repository.requests.count { it.second == 1 } }

        store.load(1, "ANIME")
        advanceUntilIdle()
        assertEquals(1, oldestTitleRequests())

        for (id in 2..MediaDetailStore.MAX_ENTRIES) {
            clock += 1_000L
            store.load(id, "ANIME")
            advanceUntilIdle()
        }
        // Touch the oldest title without refreshing its timestamp.
        clock += 1_000L
        store.load(1, "ANIME")
        advanceUntilIdle()
        assertEquals(1, oldestTitleRequests())

        // This insert evicts id 2, whose timestamp is newer than id 1's.
        clock += 1_000L
        store.load(MediaDetailStore.MAX_ENTRIES + 1, "ANIME")
        advanceUntilIdle()

        clock += 1_000L
        store.load(1, "ANIME")
        advanceUntilIdle()
        assertEquals(
            "the cached title whose timestamp is oldest must keep a fresh timestamp, " +
                "not be treated as never fetched because a newer entry was evicted",
            1,
            oldestTitleRequests()
        )
    }

    /**
     * `clear` cancels the requests it launched, rather than leaving them on the
     * wire. Before this, a cleared detail and friends request kept running and
     * could clear the next request's in-flight marker from their `finally`.
     */
    @Test
    fun `clear cancels in-flight detail and friends requests`() = runTest {
        val detailPending = CompletableDeferred<Result<MediaNode>>()
        val friendsPending = CompletableDeferred<Result<List<MediaFriend>>>()
        val repository = RecordingRepository().apply {
            pendingDetails += detailPending
            pendingFriends += friendsPending
        }
        val store = storeFor(repository, testScheduler)
        val key = MediaCoverKey("ANIME", 3)

        store.load(3, "ANIME")
        store.loadFriends(3, "ANIME")
        runCurrent()
        assertTrue(key in store.loading.value)
        assertTrue(key in store.friendsLoading.value)

        store.clear()
        runCurrent()

        assertEquals("the detail request was cancelled with the store", 1, repository.detailCancellations)
        assertEquals("the friends request was cancelled too", 1, repository.friendsCancellations)
        assertFalse("no spinner survives the clear", key in store.loading.value)
        assertFalse("no friends spinner survives the clear", key in store.friendsLoading.value)
        assertTrue(store.details.value.isEmpty())
        assertTrue(store.friends.value.isEmpty())
    }

    /**
     * A new request for the same title after `clear` owns the in-flight marker
     * and spinner; nothing from the cleared generation may clear them.
     */
    @Test
    fun `a cleared generation cannot clear the next requests spinner`() = runTest {
        val first = CompletableDeferred<Result<MediaNode>>()
        val second = CompletableDeferred<Result<MediaNode>>()
        val repository = RecordingRepository().apply {
            pendingDetails += first
            pendingDetails += second
        }
        val store = storeFor(repository, testScheduler)
        val key = MediaCoverKey("ANIME", 4)

        store.load(4, "ANIME")
        runCurrent()
        store.clear()
        runCurrent()

        store.load(4, "ANIME")
        runCurrent()
        assertTrue("the replacement request claimed the spinner", key in store.loading.value)

        // A cleared request's finally must not remove the replacement's marker;
        // it was cancelled above, and completing its deferred changes nothing.
        first.complete(Result.success(MediaNode(id = 4, type = "ANIME")))
        runCurrent()
        assertTrue(key in store.loading.value)

        second.complete(Result.success(MediaNode(id = 4, type = "ANIME")))
        advanceUntilIdle()
        assertFalse(key in store.loading.value)
        assertNotNull(store.cached(4, "ANIME"))
    }

    // ---- helpers -----------------------------------------------------------------

    /**
     * A store whose scope shares the *test's* scheduler.
     *
     * That sharing is the whole reason this helper exists. `runTest` owns a
     * `TestScope` on a `StandardTestDispatcher`, and `MediaDetailStore` launches its
     * fetch into whatever scope it is handed - so a store built on its own
     * `TestScope(StandardTestDispatcher(testScheduler))` works, while one built on a
     * bare `CoroutineScope(StandardTestDispatcher())` is a *second* scheduler, and
     * `advanceUntilIdle()` will not move it. The coroutine stays parked, the request
     * list stays empty, and an assertion like "two namespaces produce two requests"
     * passes by comparing an empty list with an empty list.
     *
     * Takes the scheduler rather than the scope so the scope cannot outlive the test
     * it belongs to.
     */
    private fun storeFor(
        repository: AniListRepository,
        scheduler: TestCoroutineScheduler,
        now: () -> Long = { System.currentTimeMillis() }
    ): MediaDetailStore = MediaDetailStore(
        repository = repository,
        scope = TestScope(StandardTestDispatcher(scheduler)),
        isDemo = false,
        now = now
    )

    // ---- fake --------------------------------------------------------------------

    /**
     * Answers each request with a node named for the namespace it was asked for, so
     * a cross-namespace hit is visible in the returned data rather than inferred.
     *
     * [AniListRepository] has a handful of members with no default - `getViewer`,
     * `getUserByName`, `getUserAnimeList`, `getUserAnimeListByUsername`,
     * `getUserMangaList`, `addToPlanning`, `getDemoProfile`, `getDemoAnimeList` - and
     * they are listed here even though this test never calls them, because an
     * interface with a default for everything except those eight means a fake that
     * omits one does not compile. They all fail, rather than returning something, so
     * a test that *did* reach one by accident would fail loudly instead of quietly
     * answering.
     */
    private class RecordingRepository(
        /**
         * Answers the detail fetch by throwing rather than returning a failure.
         *
         * The repository classifies its own failures; this exists to pin what the
         * store does when one gets past that, which is the shape that used to
         * close the app.
         */
        private val throwOnDetail: Boolean = false,
        private val friendsAnswer: CompletableDeferred<Result<List<MediaFriend>>>? = null
    ) : AniListRepository {
        val requests = mutableListOf<Pair<String?, Int>>()
        val pendingDetails = ArrayDeque<CompletableDeferred<Result<MediaNode>>>()
        val pendingFriends = ArrayDeque<CompletableDeferred<Result<List<MediaFriend>>>>()
        var detailCancellations = 0
            private set
        var friendsCancellations = 0
            private set

        override suspend fun getMediaDetail(mediaId: Int, mediaType: String?): Result<MediaNode> {
            requests += mediaType to mediaId
            if (throwOnDetail) throw IllegalStateException("the socket closed under us")
            pendingDetails.removeFirstOrNull()?.let { pending ->
                try {
                    return pending.await()
                } catch (cancelled: CancellationException) {
                    detailCancellations++
                    throw cancelled
                }
            }
            val label = mediaType ?: "UNTYPED"
            return Result.success(
                MediaNode(
                    id = mediaId,
                    type = mediaType,
                    title = MediaTitle(english = "$label-$mediaId")
                )
            )
        }

        override suspend fun getMediaFriends(
            mediaId: Int,
            mediaType: String?,
            forceRefresh: Boolean
        ): Result<List<MediaFriend>> {
            pendingFriends.removeFirstOrNull()?.let { pending ->
                try {
                    return pending.await()
                } catch (cancelled: CancellationException) {
                    friendsCancellations++
                    throw cancelled
                }
            }
            return friendsAnswer?.await() ?: Result.success(emptyList())
        }

        override suspend fun getViewer(): Result<ViewerProfile> = failure()
        override suspend fun getUserByName(userName: String): Result<ViewerProfile> = failure()

        override suspend fun getUserAnimeList(
            userId: Int,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = failure()

        override suspend fun getUserAnimeListByUsername(
            userName: String,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = failure()

        override suspend fun getUserMangaList(
            userId: Int,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = failure()

        override suspend fun addToPlanning(mediaId: Int): Result<SimpleMediaListEntry> =
            failure()

        override fun getDemoProfile(): ViewerProfile = ViewerProfile(1, "Demo", null, null)
        override fun getDemoAnimeList(): MediaListCollection = MediaListCollection(emptyList())

        private fun <T> failure(): Result<T> =
            Result.failure(UnsupportedOperationException("not used by this test"))
    }
}
