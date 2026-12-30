package com.anisequel.ui.screens.tier

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.domain.tier.TierMediaType
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.viewmodel.TierListViewModel

/**
 * The tier list destination: the lists, and whichever one is open.
 *
 * ## One route, two screens, and one place that decides
 *
 * The shortcut still opens one destination, and this is it. Which of the two screens
 * is showing is `opened == null` - the library - and nothing else: no second route,
 * no argument in the navigation graph, and therefore no way for a deep link, a
 * restored back stack and the app's own back gesture to disagree about where they
 * are. Back inside a list returns to the lists because that is one state change
 * ([TierListViewModel.closeList]) rather than a pop of something that was pushed.
 *
 * ## The library has two shelves
 *
 * Anime and manga are separate pools with separate lists. The section lives here,
 * in the screen, because it is a way of looking at the library rather than a
 * property of any list: a list already knows its own type, and opening one switches
 * the shelf to match it. The manga half of the library is fetched the first time
 * that shelf is opened - AniList numbers the two namespaces independently and the
 * ids collide, so neither pool can be used to answer for the other.
 *
 * ## This file was 1,587 lines and is now a host
 *
 * The board, its geometry, its gestures and its sheets were parts of it that change
 * for different reasons: the drag maths is arithmetic over boxes and is unit-tested
 * without a device, the sheets hand one decision back to the caller, and this is
 * wiring. They now live in `TierBoardLogic`, `TierBoard`, `TierBoardScreen` and
 * `TierPlacementSheets`, all in this package, which is the split the repository's
 * conventions ask for - by responsibility, not by line count.
 *
 * ## Seeding takes the account from the ViewModel, not from the caller
 *
 * It used to take a `userId` parameter that the one call site never passed, so the
 * "already offered" flag was never written and the offer came back on every launch.
 * The ViewModel is constructed with the signed-in account, so it already knows, and
 * a parameter that can only be wrong is not worth threading through a screen.
 */
@Composable
fun TierListScreen(
    tierListViewModel: TierListViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel = tierListViewModel

    // Which shelf of the library is showing. Saved across rotation because a
    // person who was looking at their manga lists should not come back to anime
    // after turning the phone; not stored because it is not a fact about the
    // lists, and a new visit may reasonably start on the first shelf.
    var section by rememberSaveable { mutableStateOf(TierMediaType.ANIME) }

    // This route is its own screen, so there is no profile screen to hand the
    // library over from - the ViewModel reads it itself, which is a cache hit
    // for anyone who has already opened their profile and costs no request.
    // Keyed on Unit rather than skipped: re-entering the screen must re-read,
    // because the whole point is to rank whatever the library holds now.
    LaunchedEffect(Unit) {
        viewModel.loadLibrary()
    }

    val library by viewModel.library.collectAsStateWithLifecycle()
    val opened by viewModel.opened.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val assignment by viewModel.liveAssignment.collectAsStateWithLifecycle()
    val orphaned by viewModel.orphanedCount.collectAsStateWithLifecycle()
    val animeCandidates by viewModel.animeCandidates.collectAsStateWithLifecycle()
    val mangaCandidates by viewModel.mangaCandidates.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()
    val isSeeding by viewModel.isSeeding.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val undoLabel by viewModel.undoLabel.collectAsStateWithLifecycle()
    val redoLabel by viewModel.redoLabel.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val isLoadingAnime by viewModel.isLoadingAnime.collectAsStateWithLifecycle()
    val animeLoadFailed by viewModel.animeLoadFailed.collectAsStateWithLifecycle()
    val isLoadingManga by viewModel.isLoadingManga.collectAsStateWithLifecycle()
    val mangaLoadFailed by viewModel.mangaLoadFailed.collectAsStateWithLifecycle()

    val document = opened
    val sectionDocuments = remember(library.documents, section) {
        library.documents.filter { it.mediaType == section }
    }

    fun poolCandidatesFor(mediaType: TierMediaType) = when (mediaType) {
        TierMediaType.ANIME -> animeCandidates
        TierMediaType.MANGA -> mangaCandidates
    }

    fun isPoolLoadingFor(mediaType: TierMediaType) = when (mediaType) {
        TierMediaType.ANIME -> isLoadingAnime
        TierMediaType.MANGA -> isLoadingManga
    }

    fun poolLoadFailedFor(mediaType: TierMediaType) = when (mediaType) {
        TierMediaType.ANIME -> animeLoadFailed
        TierMediaType.MANGA -> mangaLoadFailed
    }

    fun canLoadPoolFor(mediaType: TierMediaType) = when (mediaType) {
        TierMediaType.ANIME -> viewModel.canLoadAnime
        TierMediaType.MANGA -> viewModel.canLoadManga
    }

    fun retryPoolFor(mediaType: TierMediaType) {
        when (mediaType) {
            TierMediaType.ANIME -> viewModel.loadAnimeLibrary()
            TierMediaType.MANGA -> viewModel.loadMangaLibrary()
        }
    }

    // Fetch the pool for the shelf that is visible, and for a restored/open board
    // whose pool may not have arrived yet. Guarded in the ViewModel, so this is
    // safe to call on every recomposition of the effect.
    LaunchedEffect(section, document?.mediaType) {
        retryPoolFor(section)
        document?.mediaType?.takeIf { it != section }?.let(::retryPoolFor)
    }

    // The system back gesture has to reach the same place as the bar's arrow, or
    // the feature is reachable two ways and leaves one of them. Inside a list that
    // is the library; on the library it is wherever the shortcut was opened from.
    BackHandler {
        if (document == null) onNavigateBack() else viewModel.closeList()
    }

    // The switch between the shelf of lists and an open board is a state change
    // inside one route, so the route transition never sees it: without this it
    // was a hard cut in the middle of the destination. `contentKey` is the list
    // id, not the document, because the document is replaced on every edit - a
    // drag, a rename, an undo - and animating those would re-open the screen
    // under the finger.
    AnimatedContent(
        targetState = document,
        modifier = modifier.fillMaxSize(),
        contentKey = { it?.id },
        transitionSpec = { tierBoardTransition() },
        label = "tier_library_board"
    ) { openDocument ->
        if (openDocument == null) {
            val sectionCandidates = poolCandidatesFor(section)
            TierLibraryScreen(
                documents = sectionDocuments,
                recent = recent?.takeIf { it.mediaType == section },
                section = TierLibrarySection(
                    mediaType = section,
                    librarySize = sectionCandidates.orEmpty().size,
                    isLoaded = sectionCandidates != null,
                    isLoading = isPoolLoadingFor(section),
                    isUnavailable = !canLoadPoolFor(section),
                    loadFailed = poolLoadFailedFor(section)
                ),
                onSelectMediaType = { section = it },
                onRetryLoad = { retryPoolFor(section) },
                onOpen = { listId ->
                    library.documents.firstOrNull { it.id == listId }?.let {
                        section = it.mediaType
                    }
                    viewModel.openList(listId)
                },
                onCreate = { mediaType, scope ->
                    section = mediaType
                    viewModel.createList(mediaType, scope)
                },
                onRename = viewModel::renameList,
                onDelete = viewModel::deleteList,
                onNavigateBack = onNavigateBack,
                modifier = Modifier
            )
        } else {
            val boardType = openDocument.mediaType
            TierBoardScreen(
                document = openDocument,
                assignment = assignment,
                candidates = candidates,
                filter = filter,
                orphaned = orphaned,
                isSeeding = isSeeding,
                notice = notice,
                undoLabel = undoLabel,
                redoLabel = redoLabel,
                isPoolLoading = isPoolLoadingFor(boardType),
                poolLoadFailed = poolLoadFailedFor(boardType),
                isPoolLoaded = poolCandidatesFor(boardType) != null,
                onSeed = viewModel::seedFromScores,
                onMove = viewModel::moveTo,
                onClearPlacements = viewModel::clearPlacements,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onRenameTier = viewModel::renameTier,
                onAddTier = viewModel::addTier,
                onRemoveTier = viewModel::removeTier,
                onTierColor = viewModel::setTierColor,
                onTierScoreFloor = viewModel::setTierScoreFloor,
                onFilterChange = viewModel::setFilter,
                onDisplayChange = viewModel::setDisplay,
                // Names the list explicitly: the debounced flush can run after
                // `closeList()` has cleared the open id.
                onZoomChange = { zoom -> viewModel.setZoomFor(openDocument.id, zoom) },
                onDismissNotice = viewModel::dismissNotice,
                onLeave = viewModel::closeList,
                onRetryPoolLoad = { retryPoolFor(boardType) },
                modifier = Modifier
            )
        }
    }
}

/**
 * The shelf <-> board swap's motion, extracted from [TierListScreen] because
 * it changes for a different reason than the screen's wiring - and because
 * inlining its role branches in the composable pushed that function's
 * complexity past the limit CodeFactor enforces, which is a lint-shaped way
 * of saying the same thing: two jobs in one function.
 */
private fun AnimatedContentTransitionScope<*>.tierBoardTransition(): ContentTransform {
    val opening = targetState != null
    // Opening moves towards the left, closing towards the right: the same
    // direction language as a route push and pop, so the gesture reads
    // the same wherever the person is.
    val direction = if (opening) {
        AnimatedContentTransitionScope.SlideDirection.Left
    } else {
        AnimatedContentTransitionScope.SlideDirection.Right
    }
    // Roles swap on the way back, as they do for a route pop: the board
    // is the front page both ways (a sixth of the width, from 96%), the
    // shelf the under page (a twelfth, to 98%). This used to keep the
    // board's sixth-and-96% arrival on the close too, so returning to
    // the shelf read as the shelf being pushed in from the left rather
    // than uncovered under a board that was leaving.
    val enterTravelDivisor = if (opening) 6 else 12
    val enterInitialScale = if (opening) 0.96f else 0.98f
    val exitTravelDivisor = if (opening) 12 else 6
    val exitTargetScale = if (opening) 0.98f else 0.96f
    // `FastSpatialOffset`, not the calm `DefaultSpatialOffset` this used
    // to ride: that is the list-settle spring, slower than a second tap
    // on a list, so the next open landed while the first slide was
    // still travelling. The fast token is the one tab moves and chained
    // taps use for exactly that reason, and the fade follows it
    // (`FastEffects`, like the profile tabs) so the board is not still
    // fading in after its slide has landed.
    val enter = slideIntoContainer(
        direction,
        animationSpec = ExpressiveMotion.FastSpatialOffset,
        // A short travel rather than a whole page: the list expands out
        // of the shelf it was tapped on, and the shelf recedes under it.
        initialOffset = { fullWidth -> fullWidth / enterTravelDivisor }
    ) + fadeIn(ExpressiveMotion.FastEffects) + scaleIn(
        initialScale = enterInitialScale,
        // `SettleSpatial`, not the bouncy token this arrived on: the
        // board is full-screen, so overshoot carried it past the
        // display edge and back - the route-transition glitch, here.
        animationSpec = ExpressiveMotion.SettleSpatial
    )
    val exit = slideOutOfContainer(
        direction,
        animationSpec = ExpressiveMotion.FastSpatialOffset,
        targetOffset = { fullWidth -> fullWidth / exitTravelDivisor }
    ) + fadeOut(ExpressiveMotion.FastEffects) + scaleOut(
        targetScale = exitTargetScale,
        animationSpec = ExpressiveMotion.SettleSpatial
    )
    // `sizeTransform = null`: both sides are `fillMaxSize()`, so the
    // default transform measured both trees every frame to animate a
    // size that never changes - the waste the profile tabs, Settings
    // and `StateCrossfade` already dropped it for, and this swap, the
    // same shape, somehow kept. On a close the board also stays on
    // top while it leaves (`targetContentZIndex = -1` on the shelf),
    // so the shelf is uncovered rather than sliding over it.
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        targetContentZIndex = if (opening) 0f else -1f,
        sizeTransform = null
    )
}
