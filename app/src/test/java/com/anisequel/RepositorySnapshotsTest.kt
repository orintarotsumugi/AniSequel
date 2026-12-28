package com.anisequel

import com.anisequel.data.model.ActivityDetailData
import com.anisequel.data.model.ActivityFeedData
import com.anisequel.data.model.ActivityLikesData
import com.anisequel.data.model.AiringSchedule
import com.anisequel.data.model.AiringScheduleConnection
import com.anisequel.data.model.ApiStatusData
import com.anisequel.data.model.CharacterProfileData
import com.anisequel.data.model.DeleteMediaListEntryData
import com.anisequel.data.model.EntityPreviewPages
import com.anisequel.data.model.FollowersData
import com.anisequel.data.model.FollowersPage
import com.anisequel.data.model.FollowingData
import com.anisequel.data.model.FollowingPage
import com.anisequel.data.model.FollowRelationship
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.GraphQLRequest
import com.anisequel.data.model.ReceivedMessagesData
import com.anisequel.data.model.SentMessagesData
import com.anisequel.data.model.ActivityReplyWindowData
import com.anisequel.data.model.ActivityReplyLikersData
import com.anisequel.data.model.GraphQLResponse
import com.anisequel.data.model.MediaCoversData
import com.anisequel.data.model.MediaDetailData
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaFriendsData
import com.anisequel.data.model.MediaListCollectionData
import com.anisequel.data.model.MangaPreviewData
import com.anisequel.data.model.MediaListEntryData
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.NextAiringEpisode
import com.anisequel.data.model.NotificationNode
import com.anisequel.data.model.NotificationsData
import com.anisequel.data.model.NotificationsPage
import com.anisequel.data.model.NotificationsViewer
import com.anisequel.data.model.PageInfo
import com.anisequel.data.model.DeleteActivityReplyData
import com.anisequel.data.model.SaveActivityReplyData
import com.anisequel.data.model.SaveTextActivityData
import com.anisequel.data.model.ToggleFollowData
import com.anisequel.data.model.SaveMediaListEntryData
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.StaffProfileData
import com.anisequel.data.model.StudioData
import com.anisequel.data.model.ToggleLikeData
import com.anisequel.data.model.UserByNameData
import com.anisequel.data.model.UserOverview
import com.anisequel.data.model.UserOverviewData
import com.anisequel.data.model.ViewerData
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.network.AniListApiService
import com.anisequel.data.network.RecommendationCandidateData
import com.anisequel.data.network.RecommendationTagCollectionData
import com.anisequel.data.repository.AniListRepositoryImpl
import com.anisequel.data.repository.SnapshotStore
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The repository's caches across a restart: what a second launch is allowed to
 * answer without asking AniList, and what it still has to ask for.
 *
 * ## What was broken
 *
 * Every cache in [AniListRepositoryImpl] died with the process. Closing the app
 * meant the next launch re-bought the viewer's profile (before it could even name
 * the account), the whole list (one request per chunk), and every title whose
 * synopsis, cast and studios had already been read - none of which had changed.
 *
 * ## What this test pins
 *
 * - a launch inside the windows spends nothing: the same profile, list and title
 *   a previous launch fetched are served from disk;
 * - the windows are windows: the viewer's own profile is reused for half an hour
 *   and not reused a millisecond past it, the list follows the refresh interval
 *   the user chose, and a title's facts are reused for a day;
 * - a mutation that invalidates the list clears the disk copy too, or the next
 *   launch serves the list the mutation just replaced;
 * - signing out deletes what is on disk, so the next account on the device
 *   cannot read the previous one's list, bio or progress;
 * - a title page served from disk does not carry yesterday's viewer progress:
 *   its viewer-scoped entry is corrected against the list in hand.
 */
class RepositorySnapshotsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val moshi = Moshi.Builder().build()
    private val service = SnapshotTestService()

    /** A fixed, movable clock: the windows below are minutes and days long. */
    private var now = 1_700_000_000_000L

    /**
     * A **new process** over the same cache directory: a fresh repository with
     * empty in-memory caches and a store that starts by reading the files.
     */
    private fun launch(): AniListRepositoryImpl = AniListRepositoryImpl(
        apiService = service,
        listCacheTtlMillis = { LIST_WINDOW_MILLIS },
        snapshots = SnapshotStore(
            directory = folder.root,
            moshi = moshi,
            formatTag = "test-release",
            nowMillis = { now }
        ),
        nowMillis = { now }
    )

    @Test
    fun `a launch inside the windows spends no requests at all`() = runTest {
        val first = launch()
        first.getViewer().getOrThrow()
        first.getUserAnimeList(VIEWER_ID).getOrThrow()
        first.getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        val spentByTheFirstLaunch = service.requests

        now += 5 * 60 * 1000L
        val second = launch()
        second.getViewer().getOrThrow()
        second.getUserAnimeList(VIEWER_ID).getOrThrow()
        second.getMediaDetail(MEDIA_ID, ANIME).getOrThrow()

        assertEquals(
            "a second launch is the requests the app used to spend before it could " +
                "draw anything: the viewer, the list, and the title it opened",
            spentByTheFirstLaunch,
            service.requests
        )
    }

    @Test
    fun `the list follows the refresh interval the user chose`() = runTest {
        launch().getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals(1, service.listRequests)

        now += 5 * 60 * 1000L
        val list = launch().getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals("inside the window the list is not re-fetched", 1, service.listRequests)
        assertEquals("and it is the list that was fetched", 9, list.progress())

        now += LIST_WINDOW_MILLIS
        launch().getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals("past the window it is", 2, service.listRequests)
    }

    @Test
    fun `the viewer's own profile is reused for half an hour and not a minute more`() = runTest {
        launch().getViewer().getOrThrow()
        assertEquals(1, service.viewerRequests)

        now += 30 * 60 * 1000L
        launch().getViewer().getOrThrow()
        assertEquals("at exactly half an hour the profile is still the one we have", 1, service.viewerRequests)

        now += 1
        launch().getViewer().getOrThrow()
        assertEquals("a millisecond past it, the account is asked about again", 2, service.viewerRequests)
    }

    @Test
    fun `a title's facts are reused for a day`() = runTest {
        val first = launch()
        val fetched = first.getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals("A synopsis the list query does not carry", fetched.description)
        assertEquals(1, service.detailRequests)

        now += DAY_MILLIS
        assertEquals(
            "the synopsis, cast and studios of a title do not change in a day",
            fetched,
            launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        )
        assertEquals(1, service.detailRequests)

        now += 1
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals("a day later it is worth asking again", 2, service.detailRequests)
    }

    @Test
    fun `a finished title is reused for three days`() = runTest {
        service.detailStatus = "FINISHED"
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(1, service.detailRequests)

        // The window was seven days, on the argument that a finished show's
        // record never changes. The synopsis and the cast do not, but the score,
        // popularity, favourites and rankings keep moving - so a title opened a
        // week later showed a score from the week before, beside a live one on the
        // profile.
        now += 2 * DAY_MILLIS + DAY_MILLIS - 1
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(
            "a finished show's synopsis, cast and studios are still good after three days",
            1,
            service.detailRequests
        )

        now += 2
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals("past three days it is worth asking again", 2, service.detailRequests)
    }

    @Test
    fun `a releasing title is refreshed after three hours`() = runTest {
        service.detailStatus = "RELEASING"
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(1, service.detailRequests)

        now += 3 * 60 * 60 * 1000L + 1
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(
            "an airing show's score and countdown move within a day",
            2,
            service.detailRequests
        )
    }

    @Test
    fun `a schedule-only record expires when its last slot airs`() = runTest {
        // The weekly show with no announced length carries no `nextAiringEpisode`
        // for the countdown check to expire, so this record stayed fresh for its
        // whole three-hour window after the slots it described had aired - and the
        // countdown the app could build from it ran out to nothing.
        service.detailStatus = "RELEASING"
        service.airingScheduleSlots = listOf(now / 1000 + 60, now / 1000 + 3600)

        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(1, service.detailRequests)

        // The first slot airs; a second is still ahead, so the record still
        // answers correctly and must not be re-bought.
        now += 61_000L
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(
            "a record with a slot still ahead is not stale",
            1,
            service.detailRequests
        )

        // The last slot airs: nothing in the record describes the future now.
        now += 3_600_000L
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(
            "the schedule described only slots that have now aired",
            2,
            service.detailRequests
        )
    }

    @Test
    fun `an episode that has aired since the snapshot makes it stale immediately`() = runTest {
        service.detailStatus = "RELEASING"
        service.nextAiringAtSeconds = now / 1000 + 60

        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(1, service.detailRequests)

        // 61 seconds later: well inside the 3h window, but the cached
        // "next episode" has already aired, so the record is provably wrong.
        now += 61_000L
        launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        assertEquals(
            "a passed airing time overrides the TTL, not the other way round",
            2,
            service.detailRequests
        )
    }

    @Test
    fun `an empty list response cannot replace a populated one`() = runTest {
        val first = launch()
        assertEquals(9, first.getUserAnimeList(VIEWER_ID).getOrThrow().progress())

        service.returnEmptyList = true
        val result = first.getUserAnimeList(VIEWER_ID, forceRefresh = true)

        assertTrue(
            "a throttled empty answer must be a failure, not a deletion",
            result.isFailure
        )

        assertEquals(
            "the list the reader was reading is still the list they get",
            9,
            first.getUserAnimeList(VIEWER_ID).getOrThrow().progress()
        )
    }

    @Test
    fun `a mutation clears the disk copy of the list too`() = runTest {
        val first = launch()
        first.getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals(1, service.listRequests)

        first.addToPlanning(MEDIA_ID).getOrThrow()
        assertEquals(1, service.mutationRequests)

        launch().getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals(
            "a mutation that invalidates the list has to invalidate the snapshot " +
                "with it, or the next launch serves exactly the list the mutation " +
                "replaced - the failure the epoch bump exists to prevent",
            2,
            service.listRequests
        )
    }

    @Test
    fun `signing out takes the snapshots with it`() = runTest {
        val first = launch()
        first.getViewer().getOrThrow()
        first.getUserAnimeList(VIEWER_ID).getOrThrow()
        first.getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        first.getUserFollowers(VIEWER_ID).getOrThrow()

        first.clearDetailCache()

        assertTrue(
            "sign-out has to leave nothing on disk: the list, the profile and the " +
                "viewer's progress inside a detail node are that person's data",
            folder.root.listFiles().orEmpty().isEmpty()
        )

        val next = launch()
        next.getViewer().getOrThrow()
        next.getUserAnimeList(VIEWER_ID).getOrThrow()
        next.getMediaDetail(MEDIA_ID, ANIME).getOrThrow()
        next.getUserFollowers(VIEWER_ID).getOrThrow()
        assertEquals(2, service.viewerRequests)
        assertEquals(2, service.listRequests)
        assertEquals(2, service.detailRequests)
        assertEquals(2, service.followersRequests)
    }

    @Test
    fun `a second launch reuses the social lists from disk`() = runTest {
        val first = launch()
        val followers = first.getUserFollowers(VIEWER_ID).getOrThrow()
        val following = first.getUserFollowing(VIEWER_ID).getOrThrow()
        assertEquals(1, service.followersRequests)
        assertEquals(1, service.followingRequests)

        now += 5 * 60 * 1000L
        val second = launch()
        assertEquals(followers, second.getUserFollowers(VIEWER_ID).getOrThrow())
        assertEquals(following, second.getUserFollowing(VIEWER_ID).getOrThrow())
        assertEquals("a relaunch inside the window must not re-buy the follower lists", 1, service.followersRequests)
        assertEquals(1, service.followingRequests)
    }

    @Test
    fun `a social snapshot expires with the list window and force refresh bypasses it`() = runTest {
        launch().getUserFollowers(VIEWER_ID).getOrThrow()
        assertEquals(1, service.followersRequests)

        now += LIST_WINDOW_MILLIS + 1
        launch().getUserFollowers(VIEWER_ID).getOrThrow()
        assertEquals("past the window the list is fetched again", 2, service.followersRequests)

        launch().getUserFollowers(VIEWER_ID, forceRefresh = true).getOrThrow()
        assertEquals("an explicit refresh must not be answered by the fresh disk copy", 3, service.followersRequests)
    }

    @Test
    fun `a follow toggle drops the social snapshot`() = runTest {
        val first = launch()
        first.getUserFollowers(VIEWER_ID).getOrThrow()
        first.getUserFollowing(VIEWER_ID).getOrThrow()
        assertEquals(1, service.followersRequests)
        assertEquals(1, service.followingRequests)

        first.toggleFollow(2).getOrThrow()
        assertEquals(1, service.toggleFollowRequests)

        val after = launch()
        after.getUserFollowers(VIEWER_ID).getOrThrow()
        after.getUserFollowing(VIEWER_ID).getOrThrow()
        assertEquals(
            "the old relationship must not come back off disk after the toggle",
            2,
            service.followersRequests
        )
        assertEquals(2, service.followingRequests)
    }

    @Test
    fun `a title page from disk carries the list's progress, not the snapshot's`() = runTest {
        // The list and the fetched detail disagree about the viewer's progress
        // (the detail node is the one carrying a `mediaListEntry`): 3 in the
        // title page, 9 on the list. Both are snapshotted.
        val first = launch()
        first.getViewer().getOrThrow()
        first.getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals(3, first.getMediaDetail(MEDIA_ID, ANIME).getOrThrow().mediaListEntry?.progress)

        // Second launch, list in hand: the page follows the list, which is what
        // the row behind it draws too.
        val second = launch()
        second.getViewer().getOrThrow()
        second.getUserAnimeList(VIEWER_ID).getOrThrow()
        assertEquals(
            "a title opened from disk must not show yesterday's progress while " +
                "the list draws today's",
            9,
            second.getMediaDetail(MEDIA_ID, ANIME).getOrThrow().mediaListEntry?.progress
        )

        // Third launch with no list in hand: there is nothing better to correct
        // it with, so the snapshot's own entry is the fallback.
        assertEquals(
            3,
            launch().getMediaDetail(MEDIA_ID, ANIME).getOrThrow().mediaListEntry?.progress
        )

        // A list that no longer has the title: the entry is gone, not drawn as
        // tracked from the snapshot's copy.
        service.listHasEntry = false
        val fourth = launch()
        fourth.getViewer().getOrThrow()
        fourth.getUserAnimeList(VIEWER_ID, forceRefresh = true).getOrThrow()
        assertNull(fourth.getMediaDetail(MEDIA_ID, ANIME).getOrThrow().mediaListEntry)
    }

    @Test
    fun `a page fetched before a refresh cannot repopulate the cache`() = runTest {
        val repository = launch()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        service.notificationGate = gate
        service.notificationStarted = started

        // Page two is in flight when the reader pulls to refresh page one.
        val stalePageTwo = async { repository.getNotifications(page = 2) }
        started.await()
        repository.getNotifications(page = 1, forceRefresh = true).getOrThrow()
        gate.complete(Unit)
        stalePageTwo.await().getOrThrow()
        service.notificationGate = null

        val requestsBeforeSecondPage = service.notificationRequests
        repository.getNotifications(page = 2).getOrThrow()
        assertEquals(
            "the fenced response must not answer the next page-two request",
            requestsBeforeSecondPage + 1,
            service.notificationRequests
        )
    }

    @Test
    fun `a stale overview with markdown only refreshes once to fill its html`() = runTest {
        service.overview = UserOverview(
            id = 2,
            name = "Snapshot",
            about = "<img width='96%'\nsrc='https://media1.tenor.com/divider.webp'>",
            aboutHtml = null
        )
        val first = launch()
        first.getUserOverview(2, null, forceRefresh = false).getOrThrow()
        assertEquals(1, service.overviewRequests)

        service.overview = service.overview.copy(
            aboutHtml = "<p><img width='96%' src='https://media1.tenor.com/divider.webp'></p>"
        )
        now += 60_000
        val second = launch()
        val refreshed = second.getUserOverview(2, null, forceRefresh = false).getOrThrow()

        assertEquals("the stale entry must be refreshed once", 2, service.overviewRequests)
        assertEquals(service.overview.aboutHtml, refreshed.aboutHtml)

        second.getUserOverview(2, null, forceRefresh = false).getOrThrow()
        assertEquals("a refreshed html entry is cached normally", 2, service.overviewRequests)
    }

    @Test
    fun `offline refresh of a stale overview keeps its markdown and does not loop`() = runTest {
        val stale = UserOverview(
            id = 2,
            name = "Snapshot",
            about = "Some **markdown** bio",
            aboutHtml = null
        )
        service.overview = stale
        launch().getUserOverview(2, null, forceRefresh = false).getOrThrow()
        assertEquals(1, service.overviewRequests)

        service.overviewFails = true
        val offline = launch()
        val cached = offline.getUserOverview(2, null, forceRefresh = false).getOrThrow()

        assertEquals(2, service.overviewRequests)
        assertEquals(stale.about, cached.about)
        assertNull(cached.aboutHtml)

        offline.getUserOverview(2, null, forceRefresh = false).getOrThrow()
        assertEquals(
            "an attempted refresh for this cached entry must not repeat on every open",
            2,
            service.overviewRequests
        )
        assertTrue(
            "an explicit refresh may still try the network",
            offline.getUserOverview(2, null, forceRefresh = true).isFailure
        )
    }

    @Test
    fun `an empty cached overview does not trigger an html refresh`() = runTest {
        service.overview = UserOverview(id = 2, name = "Empty", about = null, aboutHtml = null)
        launch().getUserOverview(2, null, forceRefresh = false).getOrThrow()
        assertEquals(1, service.overviewRequests)

        val second = launch()
        val cached = second.getUserOverview(2, null, forceRefresh = false).getOrThrow()

        assertNull(cached.about)
        assertEquals("nothing to redraw means no request", 1, service.overviewRequests)
    }

    private fun MediaListCollection.progress(): Int? =
        lists?.firstOrNull()?.entries?.firstOrNull()?.progress

    private companion object {
        const val VIEWER_ID = 7
        const val MEDIA_ID = 1
        const val ANIME = "ANIME"
        const val LIST_WINDOW_MILLIS = 30 * 60 * 1000L
        const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}

/**
 * Answers the four calls a launch makes - viewer, list, title, and the one
 * mutation the invalidation test needs - and nothing else.
 *
 * Every other method is `notServed` for the same reason as
 * `MediaListChunkWalkTest.ChunkedListService`: a new endpoint on
 * [AniListApiService] stops the test module compiling until it is answered here,
 * and an unanswered one fails loudly rather than quietly inventing data.
 */
private class SnapshotTestService : AniListApiService {
    override suspend fun getMediaRecommendations(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.MediaRecommendationsData> =
        throw UnsupportedOperationException("getMediaRecommendations is not served by this double")
    override suspend fun getThread(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.ThreadDetailData> =
        throw UnsupportedOperationException("getThread is not served by this double")

    override suspend fun getThreadComments(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.ThreadCommentsData> =
        throw UnsupportedOperationException("getThreadComments is not served by this double")
// Not exercised here: a test that reaches one of these should fail
// loudly with this name in the stack rather than invent an answer.
override suspend fun getGlobalActivity(request: GraphQLRequest): GraphQLResponse<ActivityFeedData> =
    throw UnsupportedOperationException("getGlobalActivity is not served by this double")
// loudly with this name in the stack rather than invent an answer.
override suspend fun getActivityReplyWindow(request: GraphQLRequest): GraphQLResponse<ActivityReplyWindowData> =
    throw UnsupportedOperationException("getActivityReplyWindow is not served by this double")
// loudly with this name in the stack rather than invent an answer.
override suspend fun getActivityReplyLikers(request: GraphQLRequest): GraphQLResponse<ActivityReplyLikersData> =
    throw UnsupportedOperationException("getActivityReplyLikers is not served by this double")
    override suspend fun getNextUpPlanning(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.PlanningMediaData> =
        throw UnsupportedOperationException("getNextUpPlanning is not served by this double")

    override suspend fun getMangaPreview(request: GraphQLRequest): GraphQLResponse<MangaPreviewData> =
        throw UnsupportedOperationException("getMangaPreview is not served by this double")
    override suspend fun searchMedia(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.MediaSearchData> =
        throw UnsupportedOperationException("searchMedia is not served by this double")

    override suspend fun getRandomAnime(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.MediaSearchData> =
        throw UnsupportedOperationException("getRandomAnime is not served by this double")
    // The fake does not serve direct messages; a test that ever sends one should
    // fail loudly rather than invent an answer.
    override suspend fun saveActivityMessage(
        request: com.anisequel.data.model.GraphQLRequest
    ): com.anisequel.data.model.GraphQLResponse<
        com.anisequel.data.model.SendActivityMessageData
        > = error("This fake does not send messages")


    var viewerRequests = 0

    var overviewRequests = 0
    var overviewFails = false
    var overview = UserOverview(
        id = 2,
        name = "Snapshot",
        about = null,
        aboutHtml = null
    )
    var listRequests = 0
    var detailRequests = 0
    var mutationRequests = 0
    var notificationRequests = 0
    var followersRequests = 0
    var followingRequests = 0
    var toggleFollowRequests = 0

    /** Set by the cache-fence test to hold a page-two response open. */
    var notificationGate: CompletableDeferred<Unit>? = null
    var notificationStarted: CompletableDeferred<Unit>? = null

    /** Every request this service has been asked to spend, across all calls. */
    val requests: Int
        get() = viewerRequests + listRequests + detailRequests + mutationRequests + notificationRequests

    /** Whether the viewer's list currently holds an entry for the title. */
    var listHasEntry = true

    /** The progress the list says the viewer is at. */
    var listedProgress: Int? = 9

    /** The progress the fetched detail node's own entry says - what a snapshot keeps. */
    var detailProgress: Int? = 3

    /** The status the detail node reports; null keeps the old default window. */
    var detailStatus: String? = null

    /** The cached next episode's airing time, in Unix seconds. */
    var nextAiringAtSeconds: Long? = null

    /** Slots the cached detail's airing schedule carries, in Unix seconds. */
    var airingScheduleSlots: List<Long>? = null

    /** When true, the next list response is well-formed but has no entries. */
    var returnEmptyList = false

    override suspend fun getViewer(request: GraphQLRequest): GraphQLResponse<ViewerData> {
        viewerRequests++
        return GraphQLResponse(data = ViewerData(viewer = ViewerProfile(id = 7, name = "reader")))
    }

    override suspend fun getMediaListCollection(
        request: GraphQLRequest
    ): GraphQLResponse<MediaListCollectionData> {
        listRequests++
        return GraphQLResponse(
            data = MediaListCollectionData(
                collection = MediaListCollection(
                    lists = listOf(
                        MediaListGroup(
                            name = "Watching",
                            entries = if (listHasEntry && !returnEmptyList) {
                                listOf(
                                    MediaListEntryItem(
                                        id = 11,
                                        status = "CURRENT",
                                        progress = listedProgress,
                                        media = MediaNode(
                                            id = 1,
                                            type = "ANIME",
                                            title = MediaTitle(romaji = "A Show")
                                        )
                                    )
                                )
                            } else {
                                emptyList()
                            }
                        )
                    ),
                    hasNextChunk = false
                )
            )
        )
    }

    override suspend fun getMediaDetail(
        request: GraphQLRequest
    ): GraphQLResponse<MediaDetailData> {
        detailRequests++
        return GraphQLResponse(
            data = MediaDetailData(
                media = MediaNode(
                    id = 1,
                    type = "ANIME",
                    status = detailStatus,
                    title = MediaTitle(romaji = "A Show"),
                    description = "A synopsis the list query does not carry",
                    nextAiringEpisode = nextAiringAtSeconds?.let {
                        NextAiringEpisode(episode = 2, airingAt = it)
                    },
                    airingSchedule = airingScheduleSlots?.let { slots ->
                        AiringScheduleConnection(
                            nodes = slots.map { AiringSchedule(episode = 3, airingAt = it) }
                        )
                    },
                    mediaListEntry = detailProgress?.let {
                        SimpleMediaListEntry(mediaId = 1, status = "CURRENT", progress = it)
                    }
                )
            )
        )
    }

    override suspend fun saveMediaListEntry(
        request: GraphQLRequest
    ): GraphQLResponse<SaveMediaListEntryData> {
        mutationRequests++
        return GraphQLResponse(
            data = SaveMediaListEntryData(entry = SimpleMediaListEntry(mediaId = 1, progress = 0))
        )
    }

    override suspend fun getUserByName(
        request: GraphQLRequest
    ): GraphQLResponse<UserByNameData> = notServed("getUserByName")

    override suspend fun getMediaListEntry(
        request: GraphQLRequest
    ): GraphQLResponse<MediaListEntryData> = notServed("getMediaListEntry")

    override suspend fun deleteMediaListEntry(
        request: GraphQLRequest
    ): GraphQLResponse<DeleteMediaListEntryData> = notServed("deleteMediaListEntry")

    override suspend fun toggleFavourite(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.ToggleFavouriteData> = notServed("toggleFavourite")

    override suspend fun getStudio(
        request: GraphQLRequest
    ): GraphQLResponse<StudioData> = notServed("getStudio")
    override suspend fun getMediaRelationGraph(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.MediaRelationGraphData> =
        notServed("getMediaRelationGraph")


    override suspend fun getMediaCovers(
        request: GraphQLRequest
    ): GraphQLResponse<MediaCoversData> = notServed("getMediaCovers")

    override suspend fun getEntityPreviews(
        request: GraphQLRequest
    ): GraphQLResponse<EntityPreviewPages> = notServed("getEntityPreviews")

    override suspend fun getUserOverview(
        request: GraphQLRequest
    ): GraphQLResponse<UserOverviewData> {
        overviewRequests++
        if (overviewFails) throw java.io.IOException("offline")
        return GraphQLResponse(data = UserOverviewData(user = overview))
    }

    override suspend fun getUserActivity(
        request: GraphQLRequest
    ): GraphQLResponse<ActivityFeedData> = notServed("getUserActivity")

    override suspend fun getFollowingActivity(
        request: GraphQLRequest
    ): GraphQLResponse<ActivityFeedData> = notServed("getFollowingActivity")

    override suspend fun getSentMessages(
        request: GraphQLRequest
    ): GraphQLResponse<SentMessagesData> = notServed("getSentMessages")

    override suspend fun getReceivedMessages(
        request: GraphQLRequest
    ): GraphQLResponse<ReceivedMessagesData> = notServed("getReceivedMessages")

    override suspend fun getNotifications(
        request: GraphQLRequest
    ): GraphQLResponse<NotificationsData> {
        notificationRequests++
        val page = request.variables["page"] as? Int ?: 1
        if (page == 2 && notificationGate != null) {
            notificationStarted?.complete(Unit)
            notificationGate?.await()
        }
        return GraphQLResponse(
            data = NotificationsData(
                viewer = NotificationsViewer(unreadNotificationCount = 0),
                page = NotificationsPage(
                    pageInfo = PageInfo(hasNextPage = page == 1),
                    notifications = listOf(
                        NotificationNode(
                            id = page * 100,
                            typename = "FollowingNotification",
                            type = "FOLLOWING",
                            context = "page $page"
                        )
                    )
                )
            )
        )
    }

    override suspend fun getUserFollowers(
        request: GraphQLRequest
    ): GraphQLResponse<FollowersData> {
        followersRequests++
        return GraphQLResponse(
            data = FollowersData(
                page = FollowersPage(followers = listOf(FollowUser(2, "Follower")))
            )
        )
    }

    override suspend fun getUserFollowing(
        request: GraphQLRequest
    ): GraphQLResponse<FollowingData> {
        followingRequests++
        return GraphQLResponse(
            data = FollowingData(
                page = FollowingPage(following = listOf(FollowUser(3, "Followed")))
            )
        )
    }

    override suspend fun getMediaFriends(
        request: GraphQLRequest
    ): GraphQLResponse<MediaFriendsData> = notServed("getMediaFriends")

    override suspend fun getActivityReplies(
        request: GraphQLRequest
    ): GraphQLResponse<ActivityDetailData> = notServed("getActivityReplies")

    override suspend fun getActivityLikes(
        request: GraphQLRequest
    ): GraphQLResponse<ActivityLikesData> = notServed("getActivityLikes")

    override suspend fun toggleActivityLike(
        request: GraphQLRequest
    ): GraphQLResponse<ToggleLikeData> = notServed("toggleActivityLike")

    override suspend fun toggleActivityReplyLike(
        request: GraphQLRequest
    ): GraphQLResponse<ToggleLikeData> = notServed("toggleActivityReplyLike")

    override suspend fun saveActivityReply(
        request: GraphQLRequest
    ): GraphQLResponse<SaveActivityReplyData> = notServed("saveActivityReply")

    override suspend fun saveTextActivity(
        request: GraphQLRequest
    ): GraphQLResponse<SaveTextActivityData> = notServed("saveTextActivity")
    override suspend fun toggleFollow(
        request: GraphQLRequest
    ): GraphQLResponse<ToggleFollowData> {
        toggleFollowRequests++
        return GraphQLResponse(
            data = ToggleFollowData(
                user = FollowRelationship(id = 2, isFollowing = true, isFollower = false)
            )
        )
    }

    override suspend fun deleteActivityReply(
        request: GraphQLRequest
    ): GraphQLResponse<DeleteActivityReplyData> = notServed("deleteActivityReply")

    override suspend fun getCharacterProfile(
        request: GraphQLRequest
    ): GraphQLResponse<CharacterProfileData> = notServed("getCharacterProfile")

    override suspend fun getStaffProfile(
        request: GraphQLRequest
    ): GraphQLResponse<StaffProfileData> = notServed("getStaffProfile")

    override suspend fun recommendationCandidates(
        request: GraphQLRequest
    ): GraphQLResponse<RecommendationCandidateData> = notServed("recommendationCandidates")

    override suspend fun recommendationTags(
        request: GraphQLRequest
    ): GraphQLResponse<RecommendationTagCollectionData> = notServed("recommendationTags")

    override suspend fun getAccountOptions(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.AccountOptionsData> =
        notServed("getAccountOptions")

    override suspend fun updateAccountOptions(
        request: GraphQLRequest
    ): GraphQLResponse<com.anisequel.data.model.UpdateAccountOptionsData> =
        notServed("updateAccountOptions")

    // The reachability probe, added with the status strip. Refusing rather than
    // answering keeps an accidental call from inventing a reachable AniList.
    override suspend fun ping(request: GraphQLRequest): GraphQLResponse<ApiStatusData> =
        notServed("ping")
}

private fun notServed(name: String): Nothing =
    error("$name is not served by this test's fake")
