package com.anisequel.ui.screens.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.anisequel.ui.components.refresh.AniSequelPullToRefreshBox
import com.anisequel.ui.components.refresh.pullFromStaticBody
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaNode
import com.anisequel.domain.library.LibraryAdvancedFilters
import com.anisequel.domain.library.filterLibraryAdvanced
import com.anisequel.domain.library.libraryReleaseYears
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.screens.nova.NovaEmptyNote
import com.anisequel.ui.screens.profile.LibraryFilter
import com.anisequel.ui.screens.profile.LibrarySort
import com.anisequel.ui.screens.profile.LibraryType
import com.anisequel.ui.screens.profile.PendingDataNote
import com.anisequel.ui.screens.profile.RememberedLibraryView
import com.anisequel.ui.screens.profile.filterLibrary
import com.anisequel.ui.screens.profile.libraryCounts
import com.anisequel.ui.screens.profile.sortLibrary
import com.anisequel.ui.theme.LocalLibraryViewMode
import kotlinx.coroutines.launch

/**
 * The Library.
 *
 * ## What the shape does differently
 *
 * A single scrolling grid puts its controls inside the thing that scrolls away.
 * That is a good browsing surface and a poor *answering* surface: the type, the
 * status and the sort all leave the screen. Here the header stays put - which
 * list this is, how many are in it, and the status row with its counts - and only
 * the posters move underneath. It is the reference layout's split, and it is the
 * reason the type can be a two-way choice rather than a third "All" bucket.
 *
 * The filters, counts and ordering are the *same pure functions* a profile's
 * Library tab uses (`filterLibrary`, `libraryCounts`, `sortLibrary`), so a title
 * can never be filed differently depending on where it is drawn. Only the
 * drawing is new.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaLibraryScreen(
    animeEntries: List<MediaListEntryItem>,
    mangaEntries: List<MediaListEntryItem>,
    favouriteIds: Set<String>,
    isLoadingManga: Boolean,
    isAnimeLoading: Boolean,
    libraryError: String?,
    mangaError: String?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    /**
     * A forced re-read of the manga half for pull-to-refresh.
     *
     * Separate from [onLoadManga] because that call is the guarded lazy load the
     * type chip runs on every switch; pulling has to supersede the rows already
     * on screen, or the Manga half stayed at the version the pull was meant to
     * replace. Mirrors `ProfileLibraryTab`'s `refreshVisibleHalves`.
     */
    onRefreshManga: () -> Unit,
    onLoadManga: () -> Unit,
    onOpenDetail: (MediaNode) -> Unit,
    onOpenProfile: () -> Unit,
    remembered: RememberedLibraryView,
    gridState: LazyGridState,
    username: String? = null,
    avatarUrl: String? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val viewMode = LocalLibraryViewMode.current
    val haptic = LocalHapticFeedback.current

    var choiceMade by rememberSaveable { mutableStateOf(false) }
    var type by rememberSaveable {
        mutableStateOf(initialLibraryType(remembered.type))
    }
    var filter by rememberSaveable { mutableStateOf(remembered.filter ?: LibraryFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(remembered.sort ?: LibrarySort.UPDATED_AT) }
    var sortAscending by rememberSaveable { mutableStateOf(remembered.sortAscending ?: false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var advancedFilters by rememberSaveable(
        stateSaver = LibraryAdvancedFiltersSaver
    ) { mutableStateOf(LibraryAdvancedFilters()) }
    val filterSheetState = rememberFullHeightSheetState()
    // Apply and dismissal both leave through the sheet's own exit: flipping
    // `filterOpen` directly unmounted the sheet on that frame and cut the
    // animation a swipe gets for free - see `rememberSheetDismissal`.
    val closeFilterSheet = rememberSheetDismissal(filterSheetState) { filterOpen = false }

    // A remembered choice arriving after the page is already up. Once this page
    // has written a choice, later emissions are echoes of its own writes and
    // applying them would let a stale value overwrite a newer local one.
    LaunchedEffect(remembered.type, remembered.filter, remembered.sort, remembered.sortAscending) {
        applyRememberedLibrary(
            remembered = remembered,
            choiceMade = choiceMade,
            currentType = type,
            gridState = gridState,
            onType = { type = it },
            onFilter = { filter = it },
            onSort = { nextSort, nextAscending ->
                sort = nextSort
                sortAscending = nextAscending
            }
        )
    }

    val isManga = type == LibraryType.MANGA
    val scoped = if (isManga) mangaEntries else animeEntries
    val counts = remember(scoped, favouriteIds) { libraryCounts(scoped, favouriteIds) }
    val scopedError = if (isManga) mangaError else libraryError
    val awaitingAnime = isAnimeLoading && !isManga
    val availableYears = remember(scoped) { libraryReleaseYears(scoped) }
    val availableGenres = remember(scoped) {
        scoped.flatMap { entry -> entry.media.genres.orEmpty() }
            .distinct()
            .sorted()
    }

    val visible = remember(
        scoped,
        type,
        filter,
        favouriteIds,
        query,
        advancedFilters,
        sort,
        sortAscending
    ) {
        sortLibrary(
            filterLibraryAdvanced(
                filterLibrary(scoped, type, filter, favouriteIds, query),
                advancedFilters,
                favouriteIds
            ),
            sort,
            sortAscending
        )
    }

    LoadScopedList(type = type, onLoadManga = onLoadManga)

    val chooseType: (LibraryType) -> Unit = { chosen ->
        applyLibraryTypeChoice(
            chosen = chosen,
            type = type,
            haptic = haptic,
            onApplied = { chosenType ->
                choiceMade = true
                type = chosenType
                // The new list starts at the top, and it is told so *here* rather
                // than from an effect watching `type`. An effect runs after the frame
                // that swapped the item set, so the grid laid the new list out at the
                // old list's scroll index first and was then jumped - with a spring on
                // every cell, so the page slid into place from positions it never
                // belonged at. `requestScrollToItem` is applied by the next measure
                // pass, which is the same one that lays the new list out, so that
                // frame does not exist, and it cannot be cancelled the way a
                // `scrollToItem` coroutine could be when the reader switches again.
                gridState.requestScrollToItem(0)
                query = ""
                // A format/year filter chosen for anime would empty the manga half,
                // and the switch would look broken rather than separated. The two
                // lists are separate searches, so their filter drafts are too.
                advancedFilters = LibraryAdvancedFilters()
                filterOpen = false
            },
            onPersist = { chosenType ->
                scope.launch { remembered.preferences.setType(chosenType.name) }
            }
        )
    }

    val chooseFilter: (LibraryFilter) -> Unit = { chosen ->
        applyLibraryFilterChoice(
            chosen = chosen,
            filter = filter,
            advancedFilters = advancedFilters,
            onSelect = { chosenFilter, nextFilters ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                choiceMade = true
                filter = chosenFilter
                advancedFilters = nextFilters
            },
            onPersist = { chosenFilter ->
                scope.launch { remembered.preferences.setFilter(chosenFilter.name) }
            }
        )
    }

    val chooseSort: (LibrarySort, Boolean) -> Unit = { nextSort, nextAscending ->
        applyLibrarySortChoice(
            nextSort = nextSort,
            nextAscending = nextAscending,
            sort = sort,
            sortAscending = sortAscending,
            onApplied = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                choiceMade = true
                sort = nextSort
                sortAscending = nextAscending
            },
            onPersist = {
                scope.launch { remembered.preferences.setSort(nextSort.name, nextAscending) }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("nova_library_screen")
    ) {
        NovaLibraryHeader(
            isManga = isManga,
            scopedSize = scoped.size,
            username = username,
            avatarUrl = avatarUrl,
            searchOpen = searchOpen,
            type = type,
            animeCount = animeEntries.size,
            mangaCount = mangaEntries.size,
            isLoadingManga = isLoadingManga,
            isLoadingAnime = isAnimeLoading,
            activeFilterCount = advancedFilters.activeCount,
            scopedError = scopedError,
            onSearchOpenChange = { open ->
                // Closing search must not leave a hidden query filtering the list.
                if (!open) query = ""
                searchOpen = open
            },
            onOpenFilters = { filterOpen = true },
            onOpenProfile = onOpenProfile,
            onSelectType = chooseType
        )

        NovaLibraryTools(
            isManga = isManga,
            searchOpen = searchOpen,
            query = query,
            onQueryChange = { query = it },
            onOpenFilters = { filterOpen = true },
            sort = sort,
            sortAscending = sortAscending,
            onToggleDirection = { chooseSort(sort, !sortAscending) },
            filter = filter,
            counts = counts,
            countsKnown = !scopedLibraryLoading(
                isManga = isManga,
                isLoadingManga = isLoadingManga,
                isLoadingAnime = isAnimeLoading
            ),
            onChooseFilter = chooseFilter
        )

        NovaLibraryBody(
            isRefreshing = isRefreshing,
            onRefresh = {
                onRefresh()
                if (isManga) onRefreshManga()
            },
            rememberedAnswered = remembered.answered,
            awaitingAnime = awaitingAnime,
            visible = visible,
            isManga = isManga,
            isLoadingManga = isLoadingManga,
            animeEntriesEmpty = animeEntries.isEmpty(),
            scopedError = scopedError,
            query = query,
            filter = filter,
            advancedFiltersActive = advancedFilters.isActive,
            viewMode = viewMode,
            gridState = gridState,
            onOpenDetail = onOpenDetail,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
    }

    if (filterOpen) {
        LibraryFilterSheet(
            sheetState = filterSheetState,
            filters = advancedFilters,
            sort = sort,
            ascending = sortAscending,
            years = availableYears,
            genres = availableGenres,
            statusFilter = filter,
            onApply = { nextFilters, nextSort, nextAscending ->
                advancedFilters = mergeFilterSheetFilters(nextFilters, filter)
                chooseSort(nextSort, nextAscending)
                closeFilterSheet()
            },
            onDismiss = closeFilterSheet
        )
    }
}

private fun initialLibraryType(rememberedType: LibraryType?): LibraryType =
    if (rememberedType == LibraryType.MANGA) LibraryType.MANGA else LibraryType.ANIME

/**
 * Applies a remembered selection arriving after the page is already up.
 *
 * Once the page has written a choice, later emissions are echoes of its own
 * writes and must not overwrite a newer local value. A type can arrive from
 * outside a tap - the dashboard's "Manga List" shortcut writes the preference
 * before it navigates - so it still resets the scroll position.
 */
private fun applyRememberedLibrary(
    remembered: RememberedLibraryView,
    choiceMade: Boolean,
    currentType: LibraryType,
    gridState: LazyGridState,
    onType: (LibraryType) -> Unit,
    onFilter: (LibraryFilter) -> Unit,
    onSort: (LibrarySort, Boolean) -> Unit
) {
    if (choiceMade) return
    remembered.type?.let { stored ->
        val next = initialLibraryType(stored)
        // A type can arrive from outside a tap - the dashboard's "Manga List"
        // shortcut writes the preference before it navigates. That is still a
        // switch between the halves, so it still starts at the top; the saved
        // position belongs to the list that was on screen.
        if (next != currentType) gridState.requestScrollToItem(0)
        onType(next)
    }
    remembered.filter?.let(onFilter)
    remembered.sort?.let { stored ->
        onSort(stored, remembered.sortAscending ?: false)
    }
}

private fun applyLibraryTypeChoice(
    chosen: LibraryType,
    type: LibraryType,
    haptic: HapticFeedback,
    onApplied: (LibraryType) -> Unit,
    onPersist: (LibraryType) -> Unit
) {
    if (chosen == type) return
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onApplied(chosen)
    onPersist(chosen)
}

private fun applyLibraryFilterChoice(
    chosen: LibraryFilter,
    filter: LibraryFilter,
    advancedFilters: LibraryAdvancedFilters,
    onSelect: (LibraryFilter, LibraryAdvancedFilters) -> Unit,
    onPersist: (LibraryFilter) -> Unit
) {
    if (chosen == filter) return
    // The status Favourites pill already applies this membership test;
    // keep the advanced duplicate off so the count and sheet agree.
    val adjustedFilters =
        if (chosen == LibraryFilter.FAVOURITES && advancedFilters.onlyFavourites) {
            advancedFilters.copy(onlyFavourites = false)
        } else {
            advancedFilters
        }
    onSelect(chosen, adjustedFilters)
    onPersist(chosen)
}

private fun applyLibrarySortChoice(
    nextSort: LibrarySort,
    nextAscending: Boolean,
    sort: LibrarySort,
    sortAscending: Boolean,
    onApplied: () -> Unit,
    onPersist: () -> Unit
) {
    if (nextSort != sort || nextAscending != sortAscending) {
        onApplied()
        onPersist()
    }
}

private fun mergeFilterSheetFilters(
    nextFilters: LibraryAdvancedFilters,
    statusFilter: LibraryFilter
): LibraryAdvancedFilters =
    if (statusFilter == LibraryFilter.FAVOURITES) {
        nextFilters.copy(onlyFavourites = false)
    } else {
        nextFilters
    }

/**
 * Asks for the other list on a type switch.
 *
 * The fetch only. This used to reset the scroll as well, from a `LaunchedEffect`
 * watching `type` - which runs on the frame *after* the one that replaced the
 * item set, so the grid laid the new list out at the old list's scroll index
 * before being jumped. See [NovaLibraryScreen]'s `chooseType` for where the
 * reset lives now and what the old shape looked like.
 */
@Composable
private fun LoadScopedList(
    type: LibraryType,
    onLoadManga: () -> Unit
) {
    LaunchedEffect(type) {
        if (type == LibraryType.MANGA) onLoadManga()
    }
}

/**
 * The scrolling half of the page: the resolving spinner, the empty state, and
 * the list or grid of posters.
 *
 * Extracted from [NovaLibraryScreen] so the page's own body is state and layout,
 * while the branches that pick a surface live here with the surfaces themselves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NovaLibraryBody(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    rememberedAnswered: Boolean,
    awaitingAnime: Boolean,
    visible: List<MediaListEntryItem>,
    isManga: Boolean,
    isLoadingManga: Boolean,
    animeEntriesEmpty: Boolean,
    scopedError: String?,
    query: String,
    filter: LibraryFilter,
    advancedFiltersActive: Boolean,
    viewMode: LibraryViewMode,
    gridState: LazyGridState,
    onOpenDetail: (MediaNode) -> Unit,
    modifier: Modifier = Modifier
) {
    // The resolving skeleton and the empty / failed notice are static, so
    // nothing inside them dispatches a nested scroll and the pull had no
    // way to reach the box - pulling on the two states that most want a
    // retry did nothing, while the list beside them pulled fine. Those two
    // get a drag source of their own; the list-shaped branches scroll
    // themselves, and a second source there would count every pull twice.
    //
    // The source goes on a wrapper *inside* the box, never on the box's own
    // modifier: a nested-scroll dispatcher reaches its nearest ancestor, and
    // on the box's modifier that ancestor is whatever scrolls the page
    // behind it - the pull would still be lost, with nothing to show for it.
    val scrollableBody = rememberedAnswered && visible.isNotEmpty()
    AniSequelPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (scrollableBody) Modifier else Modifier.pullFromStaticBody())
        ) {
            when {
                !rememberedAnswered -> NovaLibraryResolving()
                visible.isEmpty() -> NovaLibraryEmpty(
                    awaitingAnime = awaitingAnime,
                    showsMangaLoader = (isManga && isLoadingManga) ||
                        (awaitingAnime && animeEntriesEmpty),
                    scopedError = scopedError,
                    query = query,
                    filter = filter,
                    advancedFiltersActive = advancedFiltersActive,
                    isManga = isManga
                )
                viewMode == LibraryViewMode.TABLE -> NovaLibraryTable(
                    visible = visible,
                    awaitingAnime = awaitingAnime,
                    scopedError = scopedError,
                    onOpenDetail = onOpenDetail
                )
                viewMode == LibraryViewMode.LIST -> NovaLibraryList(
                    visible = visible,
                    awaitingAnime = awaitingAnime,
                    scopedError = scopedError,
                    onOpenDetail = onOpenDetail
                )
                viewMode == LibraryViewMode.GROUPED -> NovaLibraryGrouped(
                    visible = visible,
                    isManga = isManga,
                    awaitingAnime = awaitingAnime,
                    scopedError = scopedError,
                    onOpenDetail = onOpenDetail
                )
                else -> NovaLibraryGrid(
                    visible = visible,
                    isManga = isManga,
                    viewMode = viewMode,
                    awaitingAnime = awaitingAnime,
                    scopedError = scopedError,
                    gridState = gridState,
                    onOpenDetail = onOpenDetail
                )
            }
        }
    }
}

@Composable
private fun NovaLibraryResolving() {
    // The shape of the library that is coming, matched to the selected view mode
    // and card design so covers, rows, headings and captions replace placeholders
    // in place instead of reflowing when the first real frame arrives.
    LibraryBodySkeleton(viewMode = LocalLibraryViewMode.current)
}

@Composable
private fun NovaLibraryEmpty(
    awaitingAnime: Boolean,
    showsMangaLoader: Boolean,
    scopedError: String?,
    query: String,
    filter: LibraryFilter,
    advancedFiltersActive: Boolean,
    isManga: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp)
    ) {
        // The skeleton below already says the list is coming; a line above it saying
        // the same thing made an empty Library open with two loading states stacked
        // on each other. The note stays for the case it exists for - a list that has
        // rows already and is still being completed.
        if (awaitingAnime && !showsMangaLoader) {
            PendingDataNote("Still fetching this list - these counts are not final yet")
        }
        if (scopedError != null && !awaitingAnime) {
            // `busy = false`: a failure is an answer, not a wait. With the default
            // this note spun a loader beside "Couldn't load this list", promising an
            // answer that had already arrived - the rule PendingDataNote documents
            // and the profile's stats tab already follows.
            PendingDataNote(
                "Couldn't load this list - $scopedError. " +
                    "Your bio, favourites and stats are still here.",
                busy = false
            )
        }
        when {
            showsMangaLoader -> NovaLibraryResolving()
            scopedError == null -> NovaEmptyNote(
                text = emptyText(
                    query = query,
                    filter = filter,
                    advancedFiltersActive = advancedFiltersActive,
                    isManga = isManga
                )
            )
        }
    }
}

private fun emptyText(
    query: String,
    filter: LibraryFilter,
    advancedFiltersActive: Boolean,
    isManga: Boolean
): String = when {
    query.isNotBlank() -> "No title in this list matches \"$query\"."
    advancedFiltersActive -> "No title in this list matches these filters."
    filter != LibraryFilter.ALL -> "Nothing in ${filter.labelFor(isManga)} yet."
    else -> "Nothing in this list yet."
}

