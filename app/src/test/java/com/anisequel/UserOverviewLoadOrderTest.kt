package com.anisequel

import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.SimpleMediaListEntry
import com.anisequel.data.model.UserOverview
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.viewmodel.UserOverviewUiState
import com.anisequel.ui.viewmodel.UserOverviewViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The order the profile screen's two fetches are *published* in.
 *
 * ## The regression this pins
 *
 * The overview and the media list used to be awaited together before anything was
 * shown, on the argument that a page with a name and a "7 Watching" is worse than
 * a spinner. The list is the expensive half by an order of magnitude - one request
 * per 500 entries, chunk-merged - and only the Stats tab and the Library page read
 * it, so the cost of that ordering was the whole download in front of a bio that
 * had already arrived.
 *
 * The fix publishes the overview immediately and merges the list in afterwards,
 * which is only *correct* because of the flag: without `isLibraryLoading` the
 * Stats tab and the Library page would read an empty list as "this account tracks
 * nothing", and the summary card would print zeroes for somebody with 900
 * entries. Both halves are asserted here, because the second one is the reason the
 * first is safe - a future change that awaits both again fails the first test, and
 * one that publishes early without the flag fails the second.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UserOverviewLoadOrderTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the profile is published before the list arrives, flagged as still counting`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<Unit>()
            val viewModel = UserOverviewViewModel(
                GatedListRepository(listGate = gate),
                userId = 1
            )

            advanceUntilIdle()

            val loading = viewModel.uiState.value as UserOverviewUiState.Success
            assertEquals("Bocchi", loading.username)
            assertTrue(
                "the list must not be awaited before the profile is shown",
                loading.isLibraryLoading
            )
            assertTrue(
                "nothing may claim to be a tally before the list has landed",
                loading.libraryAnime.isEmpty()
            )

            gate.complete(Unit)
            advanceUntilIdle()

            val settled = viewModel.uiState.value as UserOverviewUiState.Success
            assertFalse("the list arrived, so nothing is pending", settled.isLibraryLoading)
            assertEquals(1, settled.libraryAnime.size)
            assertEquals(11, settled.libraryAnime.single().media.id)
        }

    /**
     * The bio's cover batch must not be queued behind the chunked list download.
     *
     * `getUserAnimeList` is the app's single most expensive query - chunked, one
     * request per 500 entries, sequentially. `loadMediaCovers` used to be called
     * *after* `listDeferred.await()`, so every AniList card in a "hall of fame"
     * bio sat on its placeholder icon for the whole length of that download and
     * then popped a poster in, and the comment above that call said the opposite
     * of what the code did.
     *
     * The assertion is made while the list is still suspended, which is the only
     * moment the ordering is observable: once the gate opens both have landed and
     * the map looks identical either way.
     */
    @Test
    fun `a bio's cover batch is requested while the list download is still in flight`() =
        runTest(testDispatcher) {
            val listGate = CompletableDeferred<Unit>()
            // Named so the assertion can read what the *repository* was asked for.
            // The ViewModel exposes the answer (`mediaCovers`) but not the question,
            // and this test is about the question - the batch had to be issued while
            // the list was still suspended, not merely have landed by the end.
            val repository = GatedListRepository(
                listGate = listGate,
                bio = "**Favourites**\n\nhttps://anilist.co/anime/128893"
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)

            // Idles with the list still suspended: `gate.await()` never completes,
            // so the scheduler reaches idle with the download in flight, which is
            // the only moment the ordering is observable.
            advanceUntilIdle()

            val settled = viewModel.uiState.value as UserOverviewUiState.Success
            assertTrue("the list must still be in flight", settled.isLibraryLoading)
            assertTrue("the list has not landed yet", settled.libraryAnime.isEmpty())
            assertEquals(
                "covers must be requested without waiting for the list download",
                listOf(MediaCoverKey("ANIME", 128893)),
                repository.requestedCoverKeys
            )

            listGate.complete(Unit)
            advanceUntilIdle()
        }

    /**
     * Covers fetched before the list lands must survive it.
     *
     * The state is published twice - once with the list still loading, once with
     * it - so the cover map has to be owned by something other than the final
     * publish. Publishing the list-less state over the top of the first would
     * empty it and put every card back on its placeholder.
     */
    @Test
    fun `covers fetched during the list download are still there once it lands`() =
        runTest(testDispatcher) {
            val listGate = CompletableDeferred<Unit>()
            val viewModel = UserOverviewViewModel(
                GatedListRepository(
                    listGate = listGate,
                    bio = "https://anilist.co/anime/128893"
                ),
                userId = 1
            )
            advanceUntilIdle()
            assertTrue(viewModel.mediaCovers.value.isNotEmpty())

            listGate.complete(Unit)
            advanceUntilIdle()

            assertTrue(
                "the cover must survive the publish that carries the list",
                viewModel.mediaCovers.value.containsKey(MediaCoverKey("ANIME", 128893))
            )
        }

    /**
     * An unchanged bio must not be re-asked for its posters by a refresh.
     *
     * The page publishes twice - the saved copy, then the live overview - and the
     * live publish used to cancel the batch the saved copy had just started, empty
     * the map, and ask for the same keys again. Every inline poster blinked off and
     * came back, and the profile spent a request on a document it had already
     * answered. A refresh with no bio edit was the same story a third time.
     *
     * The map is asserted too: skipping the repeat request must leave the posters
     * on screen, not merely stop asking.
     */
    @Test
    fun `an unchanged bio's covers are asked for once`() = runTest(testDispatcher) {
        val repository = GatedListRepository(
            listGate = CompletableDeferred<Unit>().apply { complete(Unit) },
            bio = "https://anilist.co/anime/128893"
        )
        val viewModel = UserOverviewViewModel(repository, userId = 1)
        advanceUntilIdle()

        assertEquals("one batch for one bio", 1, repository.requestedCoverKeys.size)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(
            "the bio did not change, so its posters are still the answer on screen",
            1,
            repository.requestedCoverKeys.size
        )
        assertTrue(
            "skipping the repeat request must keep the posters",
            viewModel.mediaCovers.value.containsKey(MediaCoverKey("ANIME", 128893))
        )
    }

    @Test
    fun `a markdown edit is re-collected even when the rejected html is unchanged`() =
        runTest(testDispatcher) {
            // AniList sometimes publishes HTML that still contains Markdown.
            // The card falls back to the Markdown, so the cover collector must
            // key on that chosen representation too; keying on the raw HTML
            // skipped the reload even though the drawn preview cards changed.
            val rejectedHtml = "<p>**stale html**</p>"
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) },
                bio = "https://anilist.co/anime/128893",
                aboutHtml = rejectedHtml
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()
            assertTrue(
                viewModel.mediaCovers.value.containsKey(MediaCoverKey("ANIME", 128893))
            )

            repository.bio = "https://anilist.co/anime/16498"
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(
                "the new Markdown card must ask for its cover",
                listOf(
                    MediaCoverKey("ANIME", 128893),
                    MediaCoverKey("ANIME", 16498)
                ),
                repository.requestedCoverKeys
            )
            assertTrue(
                viewModel.mediaCovers.value.containsKey(MediaCoverKey("ANIME", 16498))
            )
        }

    @Test
    fun `a failed list fetch still shows the profile and stops claiming to be loading`() =
        runTest(testDispatcher) {
            val viewModel = UserOverviewViewModel(
                GatedListRepository(listGate = null),
                userId = 1
            )

            advanceUntilIdle()

            val state = viewModel.uiState.value as UserOverviewUiState.Success
            assertEquals("Bocchi", state.username)
            assertFalse(
                "a failed list is an answer: the screen must not spin forever",
                state.isLibraryLoading
            )
            assertTrue(state.libraryAnime.isEmpty())

            // And it is the *wrong* answer if it reads as an empty list.
            //
            // `getOrNull()` flattened "the list is empty" and "AniList refused to
            // send the list" into the same null, so the Library grid rendered
            // "Nothing in this list yet" with every chip at (0) - over a nine
            // hundred entry account behind a private list, or after one rate
            // limit. The app was asserting the one thing it had the least evidence
            // for, with no retry anywhere on the screen.
            assertNotNull(
                "a failed fetch must not be indistinguishable from an empty list",
                state.libraryError
            )
        }

    /**
     * A stranger's list that failed has to be re-asked by the only retry it has.
     *
     * On somebody else's profile the list is lazy: [loadAnimeLibrary] fetches it
     * when the Library tab opens, and that fetch can fail. The error state it
     * publishes sits over the grid with no button, so the pull-to-refresh gesture is
     * the retry - but `load` only fetched the list when it already had one in
     * memory, so a refresh re-read the bio and left the list unfetched. The reader
     * pulled, watched the spinner, and got the identical failure back, with no way
     * to ask again short of leaving the tab.
     */
    @Test
    fun `pull-to-refresh retries a borrowed list that failed`() =
        runTest(testDispatcher) {
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) },
                listFails = true
            )
            // A borrowed profile: its list waits for the tab that shows it.
            val viewModel = UserOverviewViewModel(
                repository,
                userId = 1,
                isOwnProfile = false
            )
            advanceUntilIdle()

            // Opening the Library tab is what asks for the list, and it failed.
            viewModel.loadAnimeLibrary()
            advanceUntilIdle()

            val failed = viewModel.uiState.value as UserOverviewUiState.Success
            assertNotNull("the failure must be on screen to have a retry", failed.libraryError)
            assertEquals(1, repository.listCalls)

            repository.listFails = false
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(
                "the refresh the failure is shown behind must re-ask the list",
                2,
                repository.listCalls
            )
            val recovered = viewModel.uiState.value as UserOverviewUiState.Success
            assertNull("the retry cleared the failure", recovered.libraryError)
            assertEquals(11, recovered.libraryAnime.single().media.id)
        }

    /**
     * A pull that lands while the tab's own list fetch is still running has to
     * count.
     *
     * The borrowed Library tab asks for its list the moment it opens. A reader
     * who pulls before that download lands had the forced fetch dropped on the
     * in-flight guard, so when the open's fetch came back a failure the page
     * kept the error and the pull appeared to do nothing at all. The pull must
     * re-ask; and because the in-flight download can be forty chunk requests,
     * it must not be thrown away to do it - the retry waits for it, and only
     * asks again when what landed was the failure.
     */
    @Test
    fun `a pull during an in flight list fetch retries only if that fetch failed`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<Unit>()
            // The download the pull lands behind fails: that is the case the
            // pull exists for, and the only one in which a retry is owed.
            val repository = GatedListRepository(listGate = gate, listFails = true)
            val viewModel = UserOverviewViewModel(repository, userId = 1, isOwnProfile = false)
            advanceUntilIdle()

            // The tab opens: the list fetch is now suspended on the gate.
            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)

            // The reader pulls mid-download.
            viewModel.loadAnimeLibrary(forceRefresh = true)
            advanceUntilIdle()
            assertEquals(
                "the download already running must not be spent twice",
                1,
                repository.listCalls
            )

            // It lands a failure - the case the pull exists for.
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                "the answer to the pull that landed mid-download was a failure, so it must ask again",
                2,
                repository.listCalls
            )
        }

    /**
     * The other half: a pull during a download that is going to succeed is
     * already answered by it, and must not buy a second whole download.
     */
    @Test
    fun `a pull during a successful in flight fetch does not ask again`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(listGate = gate)
            val viewModel = UserOverviewViewModel(repository, userId = 1, isOwnProfile = false)
            advanceUntilIdle()

            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            viewModel.loadAnimeLibrary(forceRefresh = true)
            advanceUntilIdle()

            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(
                "a download that succeeded was the answer the pull wanted",
                1,
                repository.listCalls
            )
            assertNull(
                (viewModel.uiState.value as UserOverviewUiState.Success).libraryError
            )
        }

    /**
     * The page pull must keep a borrowed list that was still downloading.
     *
     * The Library tab's own lazy fetch and the pull's page refresh are two
     * different jobs. `refresh()` cancels the list job in flight - its answer
     * would be published over the newer page - and the load then asks for the
     * list only when it already holds one or when an error is on screen. A
     * download that was still running is neither: it has no list yet and no
     * error to show, so the pull *cancelled the only request for that list and
     * never sent another*. The borrowed Library then sat on the "counting"
     * flag with nothing counting, and the only thing that asked again was
     * leaving the tab and coming back.
     *
     * The assertion is made on the request count rather than on the spinner,
     * because the spinner is a consequence: a fix that only cleared
     * `isLibraryLoading` would leave an empty grid claiming the person tracks
     * nothing.
     */
    @Test
    fun `a pull during a borrowed profile's first list download keeps the list`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(listGate = gate)
            val viewModel = UserOverviewViewModel(repository, userId = 1, isOwnProfile = false)
            advanceUntilIdle()

            // The borrowed Library tab opens: the list fetch is suspended here.
            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)

            // The reader pulls while that download is still running.
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(
                "the pull cancels the download, so it has to ask for the list itself",
                2,
                repository.listCalls
            )

            gate.complete(Unit)
            advanceUntilIdle()

            val settled = viewModel.uiState.value as UserOverviewUiState.Success
            assertFalse(
                "a list nobody is fetching any more must not read as still counting",
                settled.isLibraryLoading
            )
            assertEquals(11, settled.libraryAnime.single().media.id)
        }

    /**
     * A second pull while `load()` still owns the list fetch must keep the list.
     *
     * The first pull replaces the tab's fetch with a `listDeferred` child of
     * `loadJob` and clears `listJob` because cancelling `loadJob` already owns
     * that future. The next pull used to look only at `listJob`, conclude no
     * fetch was running, and skip the list entirely - leaving `isLibraryLoading`
     * true forever over an empty grid.
     */
    @Test
    fun `a second pull during a load owned list fetch keeps the list`() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondGate = CompletableDeferred<Unit>()
            val thirdGate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(
                listGate = null,
                listGates = listOf(firstGate, secondGate, thirdGate)
            )
            val viewModel = UserOverviewViewModel(
                repository,
                userId = 1,
                isOwnProfile = false
            )
            advanceUntilIdle()

            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)

            // First pull: the tab fetch is superseded and load owns the new one.
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(2, repository.listCalls)

            // Second pull lands while that load-owned deferred is still running.
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(
                "the second pull must re-issue the list it superseded",
                3,
                repository.listCalls
            )

            thirdGate.complete(Unit)
            advanceUntilIdle()
            val settled = viewModel.uiState.value as UserOverviewUiState.Success
            assertFalse(
                "a list nobody is fetching any more must not read as still counting",
                settled.isLibraryLoading
            )
            assertEquals(11, settled.libraryAnime.single().media.id)

            firstGate.complete(Unit)
            secondGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                11,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().media.id
            )
        }

    /**
     * Opening the Library tab must not spend a second download for a list
     * `load()` is already fetching.
     *
     * After a failed lazy fetch the pull retry starts a `listDeferred` child of
     * `loadJob` with `listJob` null. The tab's `LaunchedEffect` calls
     * `loadAnimeLibrary()` again; checking only `listJob` made that launch
     * another chunked download beside the one already in flight.
     */
    @Test
    fun `opening the Library tab does not duplicate a list fetch load already owns`() =
        runTest(testDispatcher) {
            val failedGate = CompletableDeferred<Unit>().apply { complete(Unit) }
            val retryGate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(
                listGate = null,
                listGates = listOf(failedGate, retryGate),
                listFails = true
            )
            val viewModel = UserOverviewViewModel(
                repository,
                userId = 1,
                isOwnProfile = false
            )
            advanceUntilIdle()

            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)
            assertNotNull(
                "the failed fetch must be on screen for the pull to retry it",
                (viewModel.uiState.value as UserOverviewUiState.Success).libraryError
            )

            repository.listFails = false
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(2, repository.listCalls)

            // The Library tab composes and asks for the list again.
            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(
                "the in-flight load-owned fetch already answers this request",
                2,
                repository.listCalls
            )

            retryGate.complete(Unit)
            advanceUntilIdle()
            val settled = viewModel.uiState.value as UserOverviewUiState.Success
            assertFalse(settled.isLibraryLoading)
            assertNull(settled.libraryError)
            assertEquals(11, settled.libraryAnime.single().media.id)
        }

    /**
     * A failed manga fetch must be distinguishable from an empty manga list.
     *
     * `loadMangaLibrary` used to `onFailure = { }`, which left `mangaLibrary`
     * null and `isLoadingManga` false - exactly the pair the Library page reads
     * as "the list is here and it is empty". An account with a private list or a
     * rate limit got "Nothing in this list yet" over a list nobody had read.
     *
     * The retry half is asserted too: the null is what keeps the chip able to
     * ask again, so failing without clearing it would trade a lie for a dead
     * control.
     */
    @Test
    fun `a failed manga fetch is reported instead of reading as an empty list`() =
        runTest(testDispatcher) {
            val listGate = CompletableDeferred<Unit>().apply { complete(Unit) }
            val repository = GatedListRepository(listGate = listGate, mangaFails = true)
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()

            viewModel.loadMangaLibrary()
            advanceUntilIdle()

            assertNotNull(
                "a failed fetch must not be indistinguishable from an empty list",
                viewModel.mangaError.value
            )
            assertNull(
                "a null list keeps the manga chip a retry",
                viewModel.mangaLibrary.value
            )
            assertFalse(viewModel.isLoadingManga.value)

            repository.mangaFails = false
            viewModel.loadMangaLibrary()
            advanceUntilIdle()

            assertNull("the retry cleared the failure", viewModel.mangaError.value)
            assertEquals(21, viewModel.mangaLibrary.value?.single()?.media?.id ?: -1)
        }

    /**
     * A write made on another screen re-reads the list this page is showing.
     *
     * The Library page's entry editor writes through the repository, which drops
     * its caches and bumps `listMutationVersion` - a signal only the Activity feed
     * used to follow. So finishing a show from the Library left its row on the
     * progress the page had loaded with, still under Currently Watching, until the
     * grid was pulled down, while the dashboard's copy of the same title was right
     * within the second.
     *
     * Both halves are asserted: that the bump is followed, and that what arrives is
     * the server's answer. A change that only repainted the list already in memory
     * would pass the first check while still showing the old progress.
     */
    @Test
    fun `a write from another screen re-reads the list that is on screen`() =
        runTest(testDispatcher) {
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) }
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()

            assertEquals("the page loaded its list once", 1, repository.listCalls)
            assertEquals(
                12,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )

            // The edit landed: the server holds 13 now, and the write published it.
            repository.listProgress = 13
            repository.mutationVersion.value = 1L
            advanceUntilIdle()

            assertEquals(
                "a write has to re-read the list, not repaint the one in memory",
                2,
                repository.listCalls
            )
            assertEquals(
                "and publish what the server now says",
                13,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )
        }

    /**
     * A write during the borrowed profile's first list download must supersede
     * it, not skip it.
     *
     * `refreshListsAfterMutation` used to return when the list job was active,
     * on the theory that the in-flight read would publish the same answer - but
     * that read began before the write and lands the old progress. The page has
     * to cancel it and start a fresh read.
     */
    @Test
    fun `a mutation during a borrowed first list fetch supersedes it`() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondGate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(
                listGate = null,
                listGates = listOf(firstGate, secondGate)
            )
            val viewModel = UserOverviewViewModel(
                repository,
                userId = 1,
                isOwnProfile = false
            )
            advanceUntilIdle()

            viewModel.loadAnimeLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)

            repository.listProgress = 13
            repository.mutationVersion.value = 1L
            advanceUntilIdle()

            assertEquals(
                "the pre-write fetch must be superseded by a fresh one",
                2,
                repository.listCalls
            )

            secondGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                13,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )

            // The old answer landing afterwards must not put progress back.
            firstGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                13,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )
        }

    /**
     * `load()`'s list future outliving a mutation refresh must not publish over it.
     *
     * That future is a child of `loadJob`, not `listJob`, so the post-mutation
     * refresh does not cancel it. It used to await and install its pre-write
     * collection afterwards, undoing the fresh answer that had already landed.
     */
    @Test
    fun `a stale load list result cannot overwrite the fresh list`() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondGate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(
                listGate = null,
                listGates = listOf(firstGate, secondGate)
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()
            assertEquals(1, repository.listCalls)

            repository.listProgress = 13
            repository.mutationVersion.value = 1L
            advanceUntilIdle()
            assertEquals(2, repository.listCalls)

            secondGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                13,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )

            // The initial load's list result arrives late with the old progress.
            firstGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(
                "the stale load result must not overwrite the fresh list",
                13,
                (viewModel.uiState.value as UserOverviewUiState.Success)
                    .libraryAnime.single().progress ?: -1
            )
        }

    /**
     * A write while the manga half is loaded must re-read it too.
     *
     * The Anime half already followed list mutations; the Manga half only
     * refreshed when it was already loaded, and a fetch that had been asked for
     * but was in flight or failed was skipped.
     */
    @Test
    fun `a mutation re-reads the manga half that is on screen`() =
        runTest(testDispatcher) {
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) },
                mangaGate = CompletableDeferred<Unit>().apply { complete(Unit) }
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()

            viewModel.loadMangaLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.mangaCalls)
            assertEquals(
                3,
                viewModel.mangaLibrary.value?.single()?.progress
            )

            repository.mangaProgress = 4
            repository.mutationVersion.value = 1L
            advanceUntilIdle()

            assertEquals("the manga half must be re-read", 2, repository.mangaCalls)
            assertEquals(
                "and publish what the server now says",
                4,
                viewModel.mangaLibrary.value?.single()?.progress
            )
        }

    /**
     * A forced manga refresh supersedes an in-flight fetch and its stale
     * `finally` must not clear the newer fetch's spinner.
     */
    @Test
    fun `a forced manga refresh supersedes an in-flight fetch`() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<Unit>()
            val secondGate = CompletableDeferred<Unit>()
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) },
                mangaGate = null,
                mangaGates = listOf(firstGate, secondGate)
            )
            val viewModel = UserOverviewViewModel(repository, userId = 1)
            advanceUntilIdle()

            viewModel.loadMangaLibrary()
            advanceUntilIdle()
            assertEquals(1, repository.mangaCalls)
            assertTrue(viewModel.isLoadingManga.value)

            repository.mangaProgress = 4
            viewModel.loadMangaLibrary(forceRefresh = true)
            advanceUntilIdle()
            assertEquals(
                "a forced pull must supersede the stale in-flight read",
                2,
                repository.mangaCalls
            )
            assertTrue(
                "the superseded fetch's finally must not clear the new spinner",
                viewModel.isLoadingManga.value
            )

            secondGate.complete(Unit)
            advanceUntilIdle()
            assertFalse(viewModel.isLoadingManga.value)
            assertEquals(4, viewModel.mangaLibrary.value?.single()?.progress)

            // The cancelled first read's gate resolving later changes nothing.
            firstGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(4, viewModel.mangaLibrary.value?.single()?.progress)
        }

    /**
     * The prefetch leaves the demo alone.
     *
     * The demo has no manga list to read - `mangaLibraryProblem` says so on the
     * chip - and asking for one at open would trade that note for a request that
     * cannot succeed.
     */
    @Test
    fun `the prefetch does not ask the demo for a manga list`() =
        runTest(testDispatcher) {
            val repository = GatedListRepository(
                listGate = CompletableDeferred<Unit>().apply { complete(Unit) }
            )
            val viewModel = UserOverviewViewModel(repository, isDemo = true)
            advanceUntilIdle()

            viewModel.prefetchMangaLibrary()
            advanceUntilIdle()

            assertEquals("the demo is not asked", 0, repository.mangaCalls)
            assertNull("and the chip keeps its own note", viewModel.mangaLibrary.value)
        }

    /**
     * A repository whose list fetch waits on [listGate].
     *
     * A gate rather than a delay: the point of the test is that the profile is
     * published while the list is *unresolved*, and only a suspended call can hold
     * that state still for the assertions. A null gate fails the fetch instead,
     * which is the other half of the contract.
     */
    private class GatedListRepository(
        private val listGate: CompletableDeferred<Unit>?,
        /** The bio the fake profile carries. Null for the tests that have none. */
        var bio: String? = null,
        /** The published HTML twin the fake profile carries. */
        var aboutHtml: String? = null,
        /** Whether the manga fetch fails. Mutable so the retry test can flip it. */
        var mangaFails: Boolean = false,
        /** Whether the anime list fetch fails. Mutable so the retry test can flip it. */
        var listFails: Boolean = false,
        /** Per-call anime gates, so a superseding fetch can be held separately. */
        private val listGates: List<CompletableDeferred<Unit>> = emptyList(),
        /** The manga gate for callers that do not need per-call gates. */
        private val mangaGate: CompletableDeferred<Unit>? = null,
        /** Per-call manga gates. */
        private val mangaGates: List<CompletableDeferred<Unit>> = emptyList()
    ) : AniListRepository {

        /** How many times the anime list was asked for, to pin *that* a retry happened. */
        var listCalls: Int = 0
            private set

        /** How many times the manga half was asked for, to pin the demo guard. */
        var mangaCalls: Int = 0
            private set

        /** The progress the fake's completed entry reports, so a save can change it. */
        var listProgress: Int = 12

        /** The progress the fake's manga entry reports. */
        var mangaProgress: Int = 3

        /** The write signal, bumped by a test that pretends an entry was saved. */
        val mutationVersion = MutableStateFlow(0L)

        override val listMutationVersion: StateFlow<Long> get() = mutationVersion

        /**
         * Every key the profile asked a cover for, in order.
         *
         * Recorded rather than inferred from the published state, because the
         * question these tests ask is *when* the batch was requested - and by the
         * time the list lands, the map looks the same either way.
         */
        val requestedCoverKeys = mutableListOf<MediaCoverKey>()

        override suspend fun getViewer(): Result<ViewerProfile> = failure()
        override suspend fun getUserByName(userName: String): Result<ViewerProfile> = failure()

        override suspend fun getUserAnimeList(
            userId: Int,
            forceRefresh: Boolean
        ): Result<MediaListCollection> {
            listCalls++
            val callIndex = listCalls
            // Capture before the gate: a superseded call has to be able to land
            // with the progress it started with, so a stale-result test can tell
            // it apart from the fresh call.
            val progressAtStart = listProgress
            // The gate is held *before* the failure, so a test can watch a
            // download that is still in flight and only then see it land a
            // failure - the window a pull-to-refresh lands in.
            (listGates.getOrNull(callIndex - 1) ?: listGate)?.await()
            if (listFails) return Result.failure(RuntimeException("rate limited"))
            if (listGates.isEmpty() && listGate == null) {
                return Result.failure(RuntimeException("no list for you"))
            }
            return Result.success(
                MediaListCollection(
                    lists = listOf(
                        MediaListGroup(
                            name = "Completed",
                            status = "COMPLETED",
                            entries = listOf(
                                MediaListEntryItem(
                                    status = "COMPLETED",
                                    progress = progressAtStart,
                                    media = MediaNode(
                                        id = 11,
                                        title = MediaTitle(english = "Bocchi the Rock!")
                                    )
                                )
                            )
                        )
                    )
                )
            )
        }

        override suspend fun getUserAnimeListByUsername(
            userName: String,
            forceRefresh: Boolean
        ): Result<MediaListCollection> = getUserAnimeList(0, forceRefresh)

        override suspend fun getUserMangaList(
            userId: Int,
            forceRefresh: Boolean
        ): Result<MediaListCollection> {
            mangaCalls++
            val callIndex = mangaCalls
            val progressAtStart = mangaProgress
            (mangaGates.getOrNull(callIndex - 1) ?: mangaGate)?.await()
            if (mangaFails) {
                return Result.failure(RuntimeException("rate limited"))
            }
            return Result.success(
                MediaListCollection(
                    lists = listOf(
                        MediaListGroup(
                            name = "Reading",
                            status = "CURRENT",
                            entries = listOf(
                                MediaListEntryItem(
                                    status = "CURRENT",
                                    progress = progressAtStart,
                                    media = MediaNode(
                                        id = 21,
                                        title = MediaTitle(english = "Yotsuba&!")
                                    )
                                )
                            )
                        )
                    )
                )
            )
        }

        override suspend fun getMediaDetail(mediaId: Int, mediaType: String?): Result<MediaNode> = failure()
        override suspend fun addToPlanning(mediaId: Int): Result<SimpleMediaListEntry> = failure()

        override suspend fun getUserOverview(
            userId: Int?,
            userName: String?,
            forceRefresh: Boolean
        ): Result<UserOverview> = Result.success(
            // `bio` is null for the tests that have none, which skips the cover
            // batch: those are about the two fetches that build the page. The two
            // ordering tests pass one so the batch exists to be observed.
            UserOverview(id = 1, name = "Bocchi", about = bio, aboutHtml = aboutHtml)
        )

        override suspend fun getMediaCovers(
            keys: List<MediaCoverKey>
        ): Result<Map<MediaCoverKey, MediaCover>> {
            requestedCoverKeys += keys
            return Result.success(
                keys.associateWith { MediaCover(url = "https://img.anili.st/${it.type}/${it.id}.jpg") }
            )
        }

        override fun getDemoProfile(): ViewerProfile = ViewerProfile(1, "Demo", null, null)
        override fun getDemoAnimeList(): MediaListCollection = MediaListCollection(emptyList())

        /** The demo path the prefetch test walks; the interface's default throws. */
        override fun getDemoUserOverview(): UserOverview = UserOverview(id = 1, name = "Demo")

        private fun <T> failure(): Result<T> =
            Result.failure(UnsupportedOperationException("not used by this test"))
    }
}
