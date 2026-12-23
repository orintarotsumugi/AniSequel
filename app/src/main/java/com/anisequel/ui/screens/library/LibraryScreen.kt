package com.anisequel.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.mediaCoverKey
import com.anisequel.data.model.detailFor
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.withSummaryProgress
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.components.StateCrossfade
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.SequelDetailSheet
import com.anisequel.ui.components.detail.rememberDetailHandoff
import com.anisequel.ui.screens.profile.ProfileErrorView
import com.anisequel.ui.screens.profile.RememberedLibraryView
import com.anisequel.ui.viewmodel.MediaDetailHost
import com.anisequel.ui.viewmodel.UserOverviewUiState
import com.anisequel.ui.viewmodel.UserOverviewViewModel
import com.anisequel.ui.viewmodel.rememberDetailSelection
import com.anisequel.ui.viewmodel.rememberPersonProfileHost
import com.anisequel.ui.viewmodel.rememberPlanningAddHost
import com.anisequel.ui.viewmodel.toMediaNode

/**
 * The reader's own library, as a page of the app's main bar.
 *
 * ## Why this is not a profile tab any more
 *
 * The list used to be the fourth tab of *every* profile - the viewer's own, a
 * follower's, a scanned stranger's - and it never belonged to most of them: a
 * library is one account's, and the bar is where the reader's own things live.
 * So the list left the profile and became one of the bar's pages. What is drawn
 * is unchanged - the profile's Library tab is the composable it always was -
 * because the browsing surface was never the problem; where it hung was.
 *
 * ## The sheet is the sheet
 *
 * A title here opens the same sheet the dashboard opens - same page, same
 * "My Entry" destination - because that tab always holds the reader's own
 * entry for the media, which has nothing to do with which list they came from.
 * The host hands over a `RepositoryEntryEditor` when a session exists; without
 * one the sheet is read-only and the tab is not drawn at all, which is the rule
 * `EntryEditor` states. A library row's title is already on the list, so the
 * sheet's quick add draws its "On Planning List" / "Currently Watching" badge
 * there rather than a button - there is nothing to add. It is still offered for
 * a title the reader walks to from a relation or opens from the cast, which is
 * why the sheet owns the control and not this page. There is no activity feed or
 * comment thread either - those are about a *person*, and they stayed on the
 * profile this page left.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: AniListRepository,
    overviewViewModel: UserOverviewViewModel,
    detailHost: MediaDetailHost,
    remembered: RememberedLibraryView,
    gridState: LazyGridState,
    onOpenProfile: () -> Unit,
    onOpenStudio: (Int, String?) -> Unit,
    onSignInAgain: () -> Unit,
    /**
     * Read/write access to the reader's own entry for the opened title, or null
     * when there is no session to write with.
     *
     * Supplied by the host rather than built here: which account is signed in is
     * the navigation's answer, not this page's - see
     * `com.anisequel.ui.components.detail.RepositoryEntryEditor`. Null removes the
     * "My Entry" destination entirely rather than drawing it disabled.
     */
    entryEditor: EntryEditor? = null,
    modifier: Modifier = Modifier
) {
    val uiState by overviewViewModel.uiState.collectAsStateWithLifecycle()

    // The manga half of the library. Collected at this level rather than inside
    // the grid because a fetch is already a request when it starts, and a
    // collection that started with a grid somebody scrolled away from would drop
    // an answer that is already on the wire.
    val mangaLibrary by overviewViewModel.mangaLibrary.collectAsStateWithLifecycle()
    val isLoadingManga by overviewViewModel.isLoadingManga.collectAsStateWithLifecycle()
    val mangaError by overviewViewModel.mangaError.collectAsStateWithLifecycle()
    val detailNodes by detailHost.details.collectAsStateWithLifecycle()
    val loadingDetailIds by detailHost.loading.collectAsStateWithLifecycle()
    val detailFriends by detailHost.friends.collectAsStateWithLifecycle()
    val friendsLoadingIds by detailHost.friendsLoading.collectAsStateWithLifecycle()

    // One-tap Planning for a title the sheet shows. The host writes through the
    // same repository the rest of the page reads, and is only handed a session
    // when the sheet has one: with no editor there is nothing to write with, and
    // the row says so rather than drawing a button that cannot work.
    val planningAdd = rememberPlanningAddHost(
        repository = repository,
        canWrite = entryEditor != null
    )
    val quickAddStatuses by planningAdd.statuses.collectAsStateWithLifecycle()

    // The manga half used to be asked for only when its own chip was tapped, and
    // on a cold start that tap spent a whole list download with an empty grid under
    // it - the anime half never had that gap, because it rides along with the
    // profile. This is the only screen that draws both halves of the reader's own
    // list, so both are asked for here: one request per open, and none at all once
    // the repository has the answer cached or on disk.
    LaunchedEffect(overviewViewModel) { overviewViewModel.prefetchMangaLibrary() }

    // The poster that was tapped, as its own list node so the sheet has
    // something to draw on the first frame. The fetched detail supersedes it
    // once it lands.
    var selectedMedia by rememberDetailSelection()
    val detailHandoff = rememberDetailHandoff()

    val selectedSubject = selectedMedia?.let { summary ->
        AnimeDetailSubject.Media(detailNodes.detailFor(summary)?.withSummaryProgress(summary) ?: summary)
    }
    val detailLoading = selectedMedia?.mediaCoverKey?.let { it in loadingDetailIds } == true

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen"),
    ) { paddingValues ->
        // Read once and passed to both, rather than read twice at the call site:
        // a CompositionLocal read is a dependency, and taking it in the same
        // lambda that consumes it keeps this to one.
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Start/end insets are applied; the bottom deliberately is not,
                // because the app's main bar floats over the content rather than
                // pushing it, and its clearance lives in the grid's own
                // `contentPadding`.
                //
                // Only the top was applied here, which is the safe-area bug this
                // fixes: `padding(top = ...)` discarded the start and end insets
                // the Scaffold had already resolved, so on a landscape device
                // with a display cutout along one edge the top bar and every
                // poster ran underneath it. The cutout was invisible as a cutout -
                // it looked like the layout was simply using more of the screen
                // than it should.
                .padding(
                    start = paddingValues.calculateStartPadding(layoutDirection),
                    end = paddingValues.calculateEndPadding(layoutDirection),
                    top = paddingValues.calculateTopPadding()
                )
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            StateCrossfade(
                targetState = uiState,
                modifier = Modifier.fillMaxSize(),
                label = "library_state",
            ) { state ->
                when (state) {
                    is UserOverviewUiState.Loading -> LibraryLoadingView(message = state.message)
                    is UserOverviewUiState.Error -> {
                        // Same calm view as the profile: this is a main-bar page, and a
                        // list that failed to reload gets a sentence and a button rather
                        // than the dashboard's heartbreak. See [ProfileErrorView].
                        ProfileErrorView(
                            message = state.message,
                            kind = state.kind,
                            canRetry = state.canRetry,
                            isAuthError = state.isAuthError,
                            onRetry = { overviewViewModel.load() },
                            onSignInAgain = onSignInAgain
                        )
                    }
                    is UserOverviewUiState.Success -> {
                        // Favourites are their own connection in AniList rather than a
                        // list status, so the Favourites filter tests membership of
                        // these ids instead of matching a status string. Taken from the
                        // same overview the profile's Home tab renders, so pinning and
                        // favouriting can never disagree.
                        //
                        // Keys rather than ids: the two connections are two namespaces,
                        // and the grid this filters is their union.
                        val favouriteIds = remember(state.favouriteAnime, state.favouriteManga) {
                            (state.favouriteAnime + state.favouriteManga)
                                .mapTo(mutableSetOf()) { it.namespaceKey }
                        }
                        // The grid is the page. The Nova header owns the name,
                        // count and controls, so nothing is drawn above the grid
                        // that would shift the first row when the live list lands.
                        NovaLibraryScreen(
                            modifier = Modifier.fillMaxSize(),
                            animeEntries = state.libraryAnime,
                            // Nullable on the ViewModel: the manga collection
                            // has not been requested yet. The new grid draws the
                            // "nothing here yet" state, not a loading frame
                            // forever, so it gets the empty list.
                            mangaEntries = mangaLibrary.orEmpty(),
                            favouriteIds = favouriteIds,
                            isLoadingManga = isLoadingManga,
                            isAnimeLoading = state.isLibraryLoading,
                            libraryError = state.libraryError,
                            mangaError = mangaError,
                            isRefreshing = state.isRefreshing,
                            onRefresh = { overviewViewModel.refresh() },
                            // Pulling the Manga half must actually re-read it, not
                            // just refresh the profile and leave the rows stale.
                            onRefreshManga = {
                                overviewViewModel.loadMangaLibrary(forceRefresh = true)
                            },
                            onLoadManga = { overviewViewModel.loadMangaLibrary() },
                            onOpenDetail = { selectedMedia = it },
                            onOpenProfile = onOpenProfile,
                            remembered = remembered,
                            gridState = gridState,
                            username = state.username,
                            avatarUrl = state.avatarUrl
                        )
                    }
                }
            }
        }
    }

    // The person whose profile sheet is opened from the cast and crew rows.
    //
    // Passed in rather than reached for on a ViewModel: `UserOverviewViewModel`
    // holds its repository privately, and a cast tap is a *read* belonging to
    // whoever drew the sheet rather than to the profile loader.
    val profiles = rememberPersonProfileHost(repository)

    // Both sheets are siblings of the page's content rather than children of it,
    // which is the rule `UserProfileScreen` states for its tabs and for the same
    // reason: a `ModalBottomSheet` is a window of its own, so one drawn from
    // inside the content is torn down with the piece that drew it.
    //
    // The poster's detail sheet. A plain media subject: a library entry is a
    // title the reader already tracks, so it has no parent - the same
    // distinction [com.anisequel.data.model.ArrivingEntry] draws. Its list
    // status travels on the node itself, so the action row draws the badge
    // rather than offering to add a title that is already there.
    if (selectedSubject != null && !detailHandoff.hidden) {
        val subject = selectedSubject
        SequelDetailSheet(
            subject = subject,
            onDismiss = {
                profiles.discardSuspendedAppearance()
                selectedMedia = null
            },
            onAddToPlanning = {},
            onAddToWatching = {},
            quickAddStatuses = quickAddStatuses,
            onAddMediaToPlanning = planningAdd.onAddToPlanning,
            onAddMediaToWatching = planningAdd.onAddToWatching,
            onLoadDetail = detailHost.onLoadDetail,
            onLoadFriends = detailHost.onLoadFriends,
            friends = detailFriends[subject.media.mediaCoverKey].orEmpty(),
            isFriendsLoading = subject.media.mediaCoverKey in friendsLoadingIds,
            isDetailLoading = detailLoading,
            // The sheet is the same one the dashboard opens, so it gets the same
            // access: null here still draws the whole Info page, minus the one
            // tab it cannot honour. See the KDoc on [entryEditor].
            canWriteToAniList = entryEditor != null,
            entryEditor = entryEditor,
            // A relation replaces the visible page rather than stacking a sheet;
            // the sheet keeps the page it replaced so Back returns to it. See
            // `InfoRelationsSection`. The summary is kept alongside the fetched
            // detail so the reader's own progress survives the hop.
            onOpenMedia = { media -> selectedMedia = media },
            onOpenStudio = { id, name ->
                // Hide the window for the pushed route without clearing the
                // selection: Back restores the Info page the reader left.
                detailHandoff.onNavigate()
                onOpenStudio(id, name)
            },
            onOpenCharacter = profiles.onOpenCharacter,
            onOpenStaff = profiles.onOpenStaff,
            personOriginKey = profiles.appearanceOriginKey,
            onReturnToPerson = { profiles.restoreSuspended() }
        )
    }

    // A sibling of the detail sheet, not a child: a `ModalBottomSheet` lives in its
    // own window, so one drawn from inside another covers it, and a reader who
    // tapped a face in the cast would find themselves unable to get back. A tap on
    // the titles row replaces the title underneath rather than stacking a third
    // window - that row is how you walk from a cast member to the next season.
    profiles.Sheet(
        originKey = selectedMedia?.namespaceKey
    ) { appearance ->
        selectedMedia = appearance.toMediaNode()
    }
}