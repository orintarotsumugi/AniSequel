package com.anisequel.ui.screens.tier

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierDisplay
import com.anisequel.domain.tier.TierFilter
import com.anisequel.domain.tier.TierListDocument
import com.anisequel.domain.tier.onlyFor
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The open list: its rows, its posters, and the edits to both.
 *
 * Stateless in the sense that matters - it is handed a document and it hands
 * decisions back - so the one thing it owns is what a *visit* owns: which sheet is
 * open, the scroll position, the zoom, and what the finger is currently over.
 * Everything that outlives the screen is already in the store by the time it is
 * drawn, which is why leaving this screen cannot lose anything.
 *
 * ## Filters change what is drawn, not what is stored
 *
 * The assignment handed in is the whole list. This screen derives a *visible*
 * assignment and a *visible* pool from it, and the board is built from those: a
 * hidden title that still held a slot would leave a poster-shaped hole in its row,
 * and a tray that still offered it would invite the person to rank something the
 * filter says they are not looking at. The counts in the header stay totals, so
 * hiding never looks like losing.
 *
 * ## Lock is view-only
 *
 * The lock used to switch off the drag gesture and nothing else, so a "locked"
 * board still opened its placement sheet on a tap and still accepted a drag out
 * of the unranked tray. It is a mode now: no drag, no tap-to-place, no tray drag,
 * and the pool says so instead of offering actions that do nothing. Scrolling and
 * pinching stay available, because those are how a locked board is read rather
 * than edited.
 *
 * ## The drag hint is pinned to the screen, not to the board
 *
 * It used to be a pill at the board's top edge, which was fine while the board
 * never moved. It moves now: a drag near the edge scrolls the screen underneath the
 * finger, so a hint drawn inside the scrolling content scrolls away exactly when
 * auto-scrolling has made the drop hard to aim - the one moment it is being read.
 * It is a sibling of the scrolling column instead, so it stays where it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TierBoardScreen(
    document: TierListDocument,
    assignment: TierAssignment,
    candidates: List<TierCandidate>,
    filter: TierFilter,
    orphaned: Int,
    isSeeding: Boolean,
    notice: String?,
    undoLabel: String?,
    redoLabel: String?,
    isPoolLoading: Boolean = false,
    poolLoadFailed: Boolean = false,
    isPoolLoaded: Boolean = false,
    onSeed: () -> Unit,
    onMove: (mediaId: Int, tierId: String?, beforeMediaId: Int?) -> Unit,
    onClearPlacements: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRenameTier: (String, String) -> Unit,
    onAddTier: () -> Unit,
    onRemoveTier: (String) -> Unit,
    onTierColor: (String, Long) -> Unit,
    onTierScoreFloor: (String, Int?) -> Unit,
    onFilterChange: (TierFilter) -> Unit,
    onRetryPoolLoad: () -> Unit = {},
    onDisplayChange: (TierDisplay) -> Unit,
    onZoomChange: (Float) -> Unit,
    onDismissNotice: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tiers = document.tiers
    val display = document.display
    val scrollState = rememberScrollState()
    val viewport = remember { TierBoardViewport() }

    val sheets = rememberTierBoardSheetState()
    var dragHint by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current

    // The board's zoom is a *local* value between gestures so a pinch does not
    // write to DataStore on every frame; the stored value is the starting point
    // and [TierBoardZoomPersistence] owns the mirroring, the debounced write and
    // the flush on the way out. `rememberSaveable` keyed on the list id means
    // switching lists starts from that list's own zoom rather than carrying the
    // previous one across.
    //
    // A holder, not a `var` here: this page passed the number on to the board, the
    // stepper and the sheets, so reading it in this body subscribed all three (and
    // this screen) to every frame of a pinch. Only the board and the stepper read
    // `value` now, and they are the only things a pinch changes.
    val zoom = rememberSaveable(document.id, saver = TierZoomState.Saver) {
        TierZoomState(display.zoom)
    }
    TierBoardZoomPersistence(
        documentId = document.id,
        zoom = zoom,
        storedZoom = display.zoom,
        onLocalZoomChanged = { zoom.set(it) },
        onZoomChange = onZoomChange
    )

    // Button and reset changes keep the viewport centre over the same board point,
    // the same way a pinch keeps the fingers' centroid fixed. Pinch anchors itself
    // in the board's pointer handler, so the board's callback stays a plain set and
    // does not get the adjustment twice.
    val applyAnchoredZoom: (Float) -> Unit = remember(zoom, scrollState, viewport) {
        { target ->
            val oldZoom = zoom.value
            val newZoom = clampTierZoom(target)
            if (newZoom != oldZoom) {
                val focalY = viewport.viewportTop + viewport.viewportHeight / 2f
                val delta = tierZoomAnchorScrollDelta(
                    focalY = focalY,
                    boardTop = viewport.boardTop,
                    oldZoom = oldZoom,
                    newZoom = newZoom
                )
                zoom.set(newZoom)
                if (delta != 0f) scrollState.dispatchRawDelta(delta)
            }
        }
    }

    // Whether the board is in view-only mode. Remembered across rotation, but
    // never written to the store: it exists for the length of one look at the
    // board, not as a display preference, and persisting it would silently leave
    // a board that cannot be ranked after the next launch. It is not keyed on the
    // list because switching lists is not a reason to unlock a board the person
    // just locked.
    //
    // It used to switch off *dragging only*. Tapping a poster still opened the
    // placement sheet, so a locked board was still editable one tap at a time -
    // the opposite of what the lock said. It is view-only now: no drag, no tap,
    // no tray drag, and a one-finger scroll that the pinch detector no longer
    // eats. Everything that changes the ranking goes through the same check.
    var boardLocked by rememberSaveable { mutableStateOf(false) }

    val setLocked: (Boolean) -> Unit = { locked ->
        boardLocked = locked
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // One question for every edit entry point on the screen. The lock is a mode,
    // so a tap, a drop and a browse must agree with the tile's own disabled state;
    // four separate `if (!boardLocked)` checks is four places for a new edit path
    // to be forgotten.
    val whenEditable: (() -> Unit) -> Unit = { action ->
        if (!boardLocked) action()
    }

    // The pool's drag, hoisted above both the tray that writes it and the overlay
    // below that draws its ghost. The ghost has to be a sibling of the board rather
    // than a child of the tray, because the tray's own surface clips its content -
    // and a ghost clipped to the tray is invisible for the whole gesture.
    val trayDrag = remember { TierTrayDrag() }

    // The pool's drag scrolls the board exactly like the board's own. It used not
    // to: auto-scroll ran only for drags that started on the board, so carrying a
    // pool poster towards a row that was off-screen scrolled nothing - the one
    // gesture the auto-scroll exists for could not be completed from where most
    // titles start.
    TierEdgeAutoScroll(
        active = trayDrag.mediaId != null,
        pointerY = { trayDrag.windowY },
        viewport = viewport,
        scrollState = scrollState,
        density = LocalDensity.current.density
    )

    // What a release at the pool poster's current position would file into, used
    // for the row highlight, the caret and the hint while it is in the air.
    val trayDrop = rememberTierTrayDrop(trayDrag, viewport)

    val ranked = assignment.tierIdByMediaId.size
    val visibleCandidates = remember(candidates, filter) {
        candidates.filter(filter::allows)
    }
    val visibleIds = remember(visibleCandidates) {
        visibleCandidates.mapTo(HashSet()) { it.mediaId }
    }
    // Placements the library has no entry for: a title removed from the viewer's
    // list, or a library that has not loaded yet. The filter has no status to judge
    // those by, so they are kept rather than hidden - and they are not counted as
    // "hidden by filters" either, which is why the board does not show a filter
    // notice over a list that is merely still loading.
    val libraryIds = remember(candidates) { candidates.mapTo(HashSet()) { it.mediaId } }
    val unplaceableIds = remember(assignment, libraryIds) {
        assignment.tierIdByMediaId.keys.filterNotTo(HashSet()) { it in libraryIds }
    }
    val visibleAssignment = remember(assignment, visibleIds, unplaceableIds) {
        assignment.onlyFor(visibleIds, unplaceableIds)
    }
    val hiddenRanked = ranked - visibleAssignment.tierIdByMediaId.size
    val hiddenTotal = candidates.size - visibleCandidates.size
    // Read from the two values the screen already has rather than asked of the
    // ViewModel, which would mean a third collection of the same data and a
    // recomposition of this screen every time the pool or the assignment moved.
    val unranked = remember(visibleCandidates, assignment) {
        visibleCandidates.filter { it.mediaId !in assignment.tierIdByMediaId }
    }
    // The header is a total, the tray is the filtered surface. See
    // `tierBoardUnrankedCount` for why those two counts must not be the same one.
    val unrankedTotal = remember(candidates, assignment) {
        tierBoardUnrankedCount(candidates, assignment)
    }

    ClearStaleTrayDrag(unranked, trayDrag)

    // The floating toolbar sits above the tray, or above the screen edge when the
    // tray is empty. The board reserves that whole strip as bottom padding: the
    // legend is the last thing in the scrolling column, and chrome floating over
    // the one row that explains the gestures is worse than a little empty space.
    val trayVisible = unranked.isNotEmpty()
    // The tray can fold to its header - a person's choice about how much of the
    // screen the pool takes, so it survives rotation like the lock does. It
    // does not survive leaving the list: a collapsed tray on return is a tray
    // somebody forgot, and the pool returning collapsed reads as missing.
    var trayCollapsed by rememberSaveable(document.id) { mutableStateOf(false) }
    // The occlusion below is the tray wrapper's *measured* height - the card,
    // its float gap and its collapse included - rather than a constant sum.
    // A constant goes stale the moment the tray's dress changes (it did: the
    // floating card added a gap the sum knew nothing about, and drops started
    // landing in the strip the card covers). Measuring what is drawn cannot
    // drift from what is drawn.
    // Read outside the remember below: its calculation lambda is not a
    // composable context, so LocalDensity.current cannot be read inside it.
    val trayDensity = LocalDensity.current
    var measuredTrayHeightPx by remember(document.id, trayDensity) {
        // Seeded with the open tray's whole total rather than 0: until the
        // wrapper's first layout reports, an occlusion of nothing would let a
        // drop land in the strip the card covers. The seed overstates a
        // collapsed tray for that first frame, which errs toward refusing a
        // drop under the card - the safe direction - and the first layout
        // replaces it before a finger can be down.
        mutableFloatStateOf(
            with(trayDensity) { (TIER_TRAY_HEIGHT + TIER_TRAY_FLOAT_GAP).toPx() }
        )
    }
    SideEffect {
        viewport.bottomOcclusionPx = if (trayVisible) measuredTrayHeightPx else 0f
    }
    val controlsBottom = tierBoardControlsBottom(trayVisible)
    val boardBottomInset = controlsBottom + TIER_CONTROLS_HEIGHT + 8.dp

    // The tray expands when the pool becomes non-empty, so the buttons above it
    // cannot keep a `bottom` padding that flips with the boolean: that is a
    // layout pass on every frame of the expansion, and the buttons would jump a
    // tray's height in one frame while the tray was still growing under them.
    // They are laid out in the resting position and lifted in the draw phase by
    // however much of the tray is showing.
    val trayLiftPx = with(LocalDensity.current) {
        (TIER_TRAY_HEIGHT + TIER_TRAY_FLOAT_GAP + TIER_CONTROLS_GAP -
            CONTROLS_RESTING_GAP).toPx()
    }
    // How far the controls ride up for a collapsed tray, as a fraction of the
    // full lift: the collapsed card's own total over the open one's, so the
    // controls settle just above the header strip instead of at the height the
    // full tray would have put them.
    val trayCollapsedFraction =
        (TIER_TRAY_COLLAPSED_HEIGHT + TIER_TRAY_FLOAT_GAP + TIER_CONTROLS_GAP -
            CONTROLS_RESTING_GAP) /
            (TIER_TRAY_HEIGHT + TIER_TRAY_FLOAT_GAP + TIER_CONTROLS_GAP -
                CONTROLS_RESTING_GAP)
    val trayPresence: State<Float> = animateFloatAsState(
        targetValue = when {
            !trayVisible -> 0f
            trayCollapsed -> trayCollapsedFraction
            else -> 1f
        },
        // The same physics the tray's own expansion uses, so the buttons and the
        // surface they sit on settle at the same moment rather than one chasing
        // the other.
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "tier_tray_presence"
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("tier_list_screen"),
        topBar = {
            TierBoardTopBar(
                title = document.name,
                filterActive = !filter.isDefault,
                onLeave = onLeave,
                // Search is a way into the placement sheet, so a locked board
                // does not open it either: "view only" would otherwise mean
                // "view only unless you found the title by name".
                onSearch = { whenEditable { sheets.searching = true } },
                onFilter = { sheets.filtering = true },
                onDisplay = { sheets.displaying = true },
                // Gated like every other edit path: the manage sheet can empty a
                // tier, remove one or add one, and a "View only" board that still
                // offers those from its top bar is a lock that says one thing and
                // does another.
                onManage = { whenEditable { sheets.managingTiers = true } }
            )
        }
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                // Measured on the *parent* of the scrolling column rather than on
                // the column itself. This box is the viewport: it fills the area
                // below the app bar and the column inside it is the same size. The
                // column's own node is a scrolling one, so asking it for its size
                // answers with the content - which is exactly the wrong number here,
                // because the edge test is about the screen. A pointer's position on
                // screen is this box's top plus the drag's own offset.
                // `localToWindow(Offset.Zero)` is the current spelling of
                // `positionInWindow()`, which Compose UI has removed.
                .onGloballyPositioned { coordinates ->
                    val window = coordinates.localToWindow(Offset.Zero)
                    viewport.viewportTop = window.y
                    viewport.viewportLeft = window.x
                    viewport.viewportHeight = coordinates.size.height.toFloat()
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    // The tray's height plus the floating toolbar, so the last
                    // tier row and the legend can always be scrolled clear of
                    // both. Without this the tray covers whichever row happens to
                    // be at the bottom, and a drop onto a row the finger is not
                    // over looks like a dropped gesture.
                    .padding(bottom = boardBottomInset)
            ) {
                TierBoardHeader(
                    ranked = ranked,
                    total = candidates.size,
                    unranked = unrankedTotal,
                    mediaType = document.mediaType,
                    undoLabel = undoLabel,
                    isPoolLoading = isPoolLoading,
                    poolLoadFailed = poolLoadFailed,
                    isPoolLoaded = isPoolLoaded,
                    editable = !boardLocked,
                    onAddTitles = { sheets.addingTitles = true }
                )

                TierBoardNotices(
                    hiddenTotal = hiddenTotal,
                    assignmentEmpty = assignment.isEmpty,
                    visibleAssignmentEmpty = visibleAssignment.isEmpty,
                    filteredEmpty = assignment.isEmpty &&
                        visibleCandidates.isEmpty() &&
                        candidates.isNotEmpty(),
                    onOpenFilters = { sheets.filtering = true },
                    notice = notice,
                    onDismissNotice = onDismissNotice,
                    orphaned = orphaned
                )

                when {
                    // Nothing ranked at all, and there is something to rank: the
                    // first-run state with both routes into the feature.
                    assignment.isEmpty && (visibleCandidates.isNotEmpty() || candidates.isEmpty()) -> {
                        TierEmptyState(
                            candidates = visibleCandidates,
                            unrankedCount = unranked.size,
                            isSeeding = isSeeding,
                            isPoolLoading = isPoolLoading,
                            poolLoadFailed = poolLoadFailed,
                            editable = !boardLocked,
                            mediaType = document.mediaType,
                            // Seeding ranks titles, so it is an edit like the rest.
                            onSeed = { whenEditable(onSeed) },
                            onAddTitles = { whenEditable { sheets.addingTitles = true } },
                            onRetryPoolLoad = onRetryPoolLoad
                        )
                    }

                    // Ranked titles exist but the filters hide every one of them.
                    // Not the empty state: seeding here would offer to overwrite a
                    // list the person already built.
                    visibleAssignment.isEmpty -> {
                        TierFilteredEmptyState(
                            hiddenCount = if (assignment.isEmpty) hiddenTotal else hiddenRanked,
                            onOpenFilters = { sheets.filtering = true },
                            onShowAll = {
                                // The reset has to keep the board's pool: a bare
                                // `ShowEverything` is an anime filter, and on a
                                // manga board it would empty the board instead of
                                // clearing the statuses.
                                onFilterChange(
                                    TierFilter.ShowEverything.forMediaType(document.mediaType)
                                )
                            }
                        )
                    }

                    else -> {
                        TierBoardHost(
                            listName = document.name,
                            tiers = tiers,
                            assignment = visibleAssignment,
                            candidates = visibleCandidates,
                            display = display,
                            zoom = zoom,
                            onZoomChange = { value -> zoom.set(value) },
                            viewport = viewport,
                            scrollState = scrollState,
                            dragEnabled = !boardLocked,
                            editable = !boardLocked,
                            onMove = onMove,
                            onItemTap = { mediaId ->
                                whenEditable { sheets.placingMediaId = mediaId }
                            },
                            onDragHintChanged = { hint -> dragHint = hint },
                            // Through the provider so the screen is not rebuilt
                            // every time the drop moves between two seams; only
                            // the board reads it, and only the board redraws.
                            externalDragging = trayDrag.mediaId != null,
                            externalDrop = { trayDrop.value }
                        )
                        TierBoardLegend(locked = boardLocked)
                    }
                }
            }

            TierBoardDragHint(
                hint = dragHint,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
            )

            TierBoardLockBanner(
                visible = boardLocked,
                onUnlock = { setLocked(false) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
            )

            // The board's own controls, floating over the bottom-end of the board
            // and above the tray. One row rather than a column so it covers the
            // smallest possible strip of the last tier.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = CONTROLS_RESTING_GAP
                    )
                    .graphicsLayer {
                        // Translation, not padding: the buttons ride the tray up
                        // as it opens, and riding it costs a repaint.
                        translationY = -trayLiftPx * trayPresence.value
                    }
                    .testTag("tier_board_controls"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TierHistoryControls(
                    canUndo = undoLabel != null,
                    canRedo = redoLabel != null,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onExport = { sheets.exporting = true }
                )
                TierZoomControls(
                    zoom = zoom,
                    locked = boardLocked,
                    onToggleLock = { setLocked(!boardLocked) },
                    onZoomOut = { applyAnchoredZoom(zoom.value - TIER_ZOOM_STEP) },
                    onZoomIn = { applyAnchoredZoom(zoom.value + TIER_ZOOM_STEP) },
                    onResetZoom = { applyAnchoredZoom(1f) }
                )
            }

            // The pool, pinned over the bottom of the scroll, and the ghost it
            // drags. Both are siblings of the scrolling column on purpose: the tray
            // has to stay put while the board scrolls under it, and the ghost has to
            // be able to leave it.
            //
            // The tray expands rather than appearing, because it arrives in the
            // middle of an edit: undoing a placement, or opening a list with
            // unranked titles. `TierTray` draws nothing for an empty pool, so the
            // exit has nothing to shrink - the controls settling back down is what
            // carries "the pool is empty now".
            AnimatedVisibility(
                visible = trayVisible,
                // The floating card: inset from both edges, lifted by its float
                // gap, and measured here - outside the padding, so the measured
                // height the occlusion reads is the whole wrapper's, gap and
                // card together, at whatever collapse state it is in.
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onGloballyPositioned { coordinates ->
                        measuredTrayHeightPx = coordinates.size.height.toFloat()
                    }
                    .padding(horizontal = 12.dp)
                    .padding(bottom = TIER_TRAY_FLOAT_GAP),
                enter = expandVertically(
                    animationSpec = ExpressiveMotion.FastSpatialSize,
                    expandFrom = Alignment.Bottom
                ) + fadeIn(ExpressiveMotion.FastEffects),
                exit = shrinkVertically(
                    animationSpec = ExpressiveMotion.FastSpatialSize,
                    shrinkTowards = Alignment.Bottom
                ) + fadeOut(ExpressiveMotion.FastEffects)
            ) {
                TierTray(
                    candidates = unranked,
                    drag = trayDrag,
                    enabled = !boardLocked,
                    collapsed = trayCollapsed,
                    onToggleCollapsed = { trayCollapsed = !trayCollapsed },
                    // Resolved at the release, with the live pointer, through the
                    // board's own window-space layout - the same answer that drew
                    // the caret. A null tier id is the instruction to un-file, and
                    // dropping a poster back into the pool is exactly that, so a
                    // mis-drop is undone by dropping it where it started.
                    onDrop = { mediaId, windowX, windowY ->
                        whenEditable {
                            val target = viewport.dropResolver?.invoke(windowX, windowY)
                            if (target?.tierId != null) {
                                // The release that commits: the confirm tick the
                                // board's own drops get, from the tray's side.
                                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            }
                            onMove(mediaId, target?.tierId, target?.beforeMediaId)
                        }
                    },
                    onItemTap = { mediaId ->
                        whenEditable { sheets.placingMediaId = mediaId }
                    },
                    onBrowse = { whenEditable { sheets.addingTitles = true } }
                )
            }

            // Outside the visibility container: the tray's expansion clips its
            // children, and a ghost clipped to a shrinking tray would be cut off
            // mid-gesture. The ghost is only non-null while a drag is live, so
            // this costs nothing when the pool is empty.
            TierTrayGhostOverlay(
                trayDrag = trayDrag,
                unranked = unranked,
                viewport = viewport
            )
        }
    }

    TierBoardSheetsHost(
        state = sheets,
        data = TierBoardSheetData(
            listName = document.name,
            mediaType = document.mediaType,
            tiers = tiers,
            assignment = assignment,
            candidates = candidates,
            visibleAssignment = visibleAssignment,
            visibleCandidates = visibleCandidates,
            unranked = unranked,
            ranked = ranked,
            filter = filter,
            display = display,
            zoom = zoom,
            boardLocked = boardLocked
        ),
        actions = TierBoardSheetActions(
            onMove = onMove,
            onRenameTier = onRenameTier,
            onAddTier = onAddTier,
            onRemoveTier = onRemoveTier,
            onTierColor = onTierColor,
            onTierScoreFloor = onTierScoreFloor,
            onFilterChange = onFilterChange,
            onDisplayChange = onDisplayChange,
            // Through the local value the stepper writes, so reset cannot lose a
            // race with the debounced write of the zoom it replaced.
            onResetZoom = { applyAnchoredZoom(1f) },
            onClearPlacements = onClearPlacements
        )
    )
}


/**
 * The preview of where a release at the pool poster's current position would
 * file. The release itself asks the resolver again with the live pointer; both
 * come from the board's own layout so they agree.
 */
@Composable
private fun rememberTierTrayDrop(
    trayDrag: TierTrayDrag,
    viewport: TierBoardViewport
): State<TierDrop?> = remember(trayDrag, viewport) {
    derivedStateOf {
        if (trayDrag.mediaId == null) {
            null
        } else {
            viewport.dropResolver?.invoke(trayDrag.windowX, trayDrag.windowY)
        }
    }
}

/** The controls' resting bottom inset, lifted when the tray is showing. */
private fun tierBoardControlsBottom(trayVisible: Boolean) =
    if (trayVisible) {
        TIER_TRAY_HEIGHT + TIER_TRAY_FLOAT_GAP + TIER_CONTROLS_GAP
    } else {
        CONTROLS_RESTING_GAP
    }

/**
 * The pill that follows a drag near the screen's top edge. Kept outside the
 * scrolling column so auto-scrolling the board cannot carry the hint away
 * while the finger is still aiming.
 */
@Composable
private fun TierBoardDragHint(
    hint: String?,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = hint,
        transitionSpec = {
            // Infix `togetherWith` binds looser than `+`, so the two
            // enter/exit pairs group without parentheses around each side.
            fadeIn(ExpressiveMotion.FastEffects) + scaleIn(
                initialScale = 0.92f,
                animationSpec = ExpressiveMotion.FastSpatial
            ) togetherWith
                fadeOut(ExpressiveMotion.FastEffects) + scaleOut(
                    targetScale = 0.92f,
                    animationSpec = ExpressiveMotion.FastSpatial
                )
        },
        modifier = modifier,
        label = "tier_drag_hint"
    ) { currentHint ->
        if (currentHint != null) {
            Box(
                modifier = Modifier
                    .clip(ExpressiveShapes.pill)
                    .background(MaterialTheme.colorScheme.inverseSurface)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
                    .testTag("tier_drag_hint")
            ) {
                Text(
                    text = currentHint,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Cancels a tray drag whose title has left the visible pool.
 *
 * A tray drag can outlive the pointer handler that started it. Replacing the
 * handler when the pool changes, or removing it when the pool empties, can
 * leave `mediaId` set; the ghost and `TierEdgeAutoScroll` then keep running
 * for a title the tray no longer contains. Clearing it here covers every
 * handler replacement with one observer.
 */
@Composable
private fun ClearStaleTrayDrag(
    unranked: List<TierCandidate>,
    trayDrag: TierTrayDrag
) {
    LaunchedEffect(unranked) {
        val dragging = trayDrag.mediaId ?: return@LaunchedEffect
        if (unranked.none { it.mediaId == dragging }) trayDrag.mediaId = null
    }
}


/**
 * The pool poster that follows the finger.
 *
 * A sibling of the tray rather than a child, because the tray clips its content
 * while it expands. The drag position is read in the draw phase, so moving the
 * ghost costs a repaint instead of a recomposition of the board.
 */
@Composable
private fun BoxScope.TierTrayGhostOverlay(
    trayDrag: TierTrayDrag,
    unranked: List<TierCandidate>,
    viewport: TierBoardViewport
) {
    val ghostCandidate = unranked.firstOrNull { it.mediaId == trayDrag.mediaId }
    if (ghostCandidate != null) {
        TierTrayGhost(
            candidate = ghostCandidate,
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer {
                    translationX = trayDrag.posterX - viewport.viewportLeft
                    translationY = trayDrag.liftedY - viewport.viewportTop
                }
        )
    }
}

/**
 * The view-only pill: what the board is doing, and the way out of it.
 *
 * The lock is a mode, and a mode that only exists as a tinted icon on a small
 * floating button is a mode nobody notices they are in - which is why this pill
 * says it out loud and is itself the unlock. It sits where the drag hint appears;
 * the two can never be on screen together, because a locked board starts no drag.
 *
 * A composable rather than a block inside [TierBoardScreen] so its enter/exit
 * transition does not add branches to the screen's already-large body.
 */
@Composable
private fun TierBoardLockBanner(
    visible: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(ExpressiveMotion.FastEffects) + scaleIn(
            initialScale = 0.88f,
            animationSpec = ExpressiveMotion.FastSpatial
        ),
        exit = fadeOut(ExpressiveMotion.FastEffects) + scaleOut(
            targetScale = 0.88f,
            animationSpec = ExpressiveMotion.FastSpatial
        )
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                // The whole pill is the way out, not just the words: a target the
                // finger already knows the position of.
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Unlock board",
                    onClick = onUnlock
                )
                .padding(horizontal = 14.dp, vertical = 9.dp)
                .testTag("tier_lock_banner"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppVectorIcons.Privacy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "View only",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Tap to unlock",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
            )
        }
    }
}

/**
 * How far the floating controls sit from the bottom edge when the tray is away.
 *
 * A named value because the drawer's lift is the difference between this and the
 * tray's own height: two literals that had to agree, in two files, would drift.
 */
private val CONTROLS_RESTING_GAP = 16.dp
