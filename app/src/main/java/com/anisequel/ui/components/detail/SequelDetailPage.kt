package com.anisequel.ui.components.detail

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterUrl
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.comments.MediaCommentsPage
import com.anisequel.ui.components.detail.info.InfoPageArgs
import com.anisequel.ui.components.detail.info.InfoPageHost
import com.anisequel.ui.components.detail.info.DetailAppearanceLayer
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveNavigationBar
import com.anisequel.ui.components.expressive.NavigationDestination
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.immersiveDisplayInsets
import com.anisequel.ui.viewmodel.DantotsuCommentsStore
import com.anisequel.ui.viewmodel.QuickAddStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The page's own layer: scrim, surface, info page, capsule, entry overlay and
 * appearance editor. Extracted from [SequelDetailSheet] so the sheet keeps the
 * state, effects and window while this keeps the nested layout.
 */
@Composable
internal fun SequelDetailPage(
    subject: AnimeDetailSubject,
    onDismiss: () -> Unit,
    modifier: Modifier,
    entrance: Animatable<Float, AnimationVector1D>,
    coverFlight: DetailCoverFlightState,
    immersive: Boolean,
    isDetailLoading: Boolean,
    friends: List<MediaFriend>,
    isFriendsLoading: Boolean,
    canWriteToAniList: Boolean,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    onAddToPlanning: (MissedSequel) -> Unit,
    onAddToWatching: (MissedSequel) -> Unit,
    quickAddStatus: QuickAddStatus,
    onAddMediaToPlanning: (MediaNode) -> Unit,
    onAddMediaToWatching: (MediaNode) -> Unit,
    onOpenMedia: (MediaNode) -> Unit,
    onOpenStudio: (Int, String?) -> Unit,
    onOpenCharacter: ((Int) -> Unit)?,
    onOpenStaff: ((Int) -> Unit)?,
    onFindSimilar: ((MediaNode) -> Unit)?,
    onOpenPoster: ((MediaNode) -> Unit)? = null,
    themePreferences: ThemePreferences,
    themeSettings: ThemeSettings,
    entryEditor: EntryEditor?,
    editState: EntryEditState,
    quickEditState: NovaQuickEditState?,
    /** The viewer's favourite state for the page's title, or null while unknown. */
    isFavourite: Boolean? = null,
    isFavouriteBusy: Boolean = false,
    /** Null on a read-only or demo sheet, which removes the heart. */
    onToggleFavourite: (() -> Unit)? = null,
    showAppearance: Boolean,
    onShowAppearanceChange: (Boolean) -> Unit,
    showComments: Boolean = false,
    onShowCommentsChange: (Boolean) -> Unit = {},
    showWatchOrder: Boolean = false,
    onShowWatchOrderChange: (Boolean) -> Unit = {},
    commentsStore: DantotsuCommentsStore? = null,
    commentsListState: LazyListState = rememberLazyListState(),
    showEntrySheet: Boolean,
    onShowEntrySheetChange: (Boolean) -> Unit,
    onEditEntry: (() -> Unit)?,
    sheetOffset: Animatable<Float, AnimationVector1D>,
    sheetDragging: Boolean,
    onSheetDraggingChange: (Boolean) -> Unit,
    dragFraction: () -> Float,
    onDragFractionChange: (Float) -> Unit,
    closeEntrySheet: () -> Unit,
    scope: CoroutineScope,
    infoListState: LazyListState,
    posterUrl: String?
) {
    val media = subject.media
    Box(modifier = Modifier.fillMaxSize()) {
    SheetScrim(entrance)
    Surface(
        modifier = modifier
            .fillMaxSize()
            // The page does not scale or rise while a poster flies: the copy
            // lands on the poster's measured window rectangle, and moving the
            // page under it would move the target.
            .sheetEntrance(entrance, travels = !coverFlight.travels)
            .testTag("sequel_detail_sheet"),
        color = MaterialTheme.colorScheme.surface
    ) {
    // Info stays composed underneath My Entry. The editor is a real overlay,
    // not a second destination: its draft and the Info page's scroll state both
    // remain alive while the reader moves the sheet.
    // The Watch order switch lives on the Details appearance page; the capsule
    // and the overlay gate both take their cue from the same preference.
    val watchOrderEnabled =
        com.anisequel.ui.theme.LocalWatchOrderEnabled.current
    val destinations = detailDestinations(
        hasWatchOrder = watchOrderEnabled,
        hasComments = commentsStore != null,
        hasEditor = entryEditor != null
    )
    val selected = detailSelected(
        destinations = destinations,
        showEntrySheet = showEntrySheet,
        showComments = showComments,
        showWatchOrder = showWatchOrder && watchOrderEnabled
    )

    // The capsule's measured height is also the page's bottom clearance. It
    // travels to the sheet's top edge while My Entry is open, then settles back
    // into its normal dock position when the overlay closes.
    var dockHeightPx by remember { mutableStateOf(0) }
    val dockHeight = with(LocalDensity.current) { dockHeightPx.toDp() }
    val navigationInset = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val navClearance = detailNavClearance(
        // The dock always draws: with Watch Order off and no Comments or My
        // Entry behind their stores, destinations is just Info, and a bar that
        // vanished with a section would take the reader's place on the page
        // with it.
        hasDock = true,
        dockHeightPx = dockHeightPx,
        dockHeight = dockHeight,
        immersive = immersive,
        navigationInset = navigationInset
    )
    val pageStateHolder = rememberSaveableStateHolder()
    val visibleTab = when {
        showEntrySheet -> DetailPageTab.INFO
        showWatchOrder && watchOrderEnabled -> DetailPageTab.WATCH_ORDER
        showComments && commentsStore != null -> DetailPageTab.COMMENTS
        else -> DetailPageTab.INFO
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val density = LocalDensity.current
        val containerHeightPx = with(density) { maxHeight.toPx() }

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = visibleTab,
                transitionSpec = { detailTabTransition() },
                label = "detail_tab_transition",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                // AnimatedContent removes a page after it leaves. Preserve its
                // saveable disclosures and drafts under the title/tab pair so a
                // return does not rebuild a different-looking copy of that page.
                pageStateHolder.SaveableStateProvider("${media.namespaceKey}:${tab.name}") {
                    when (tab) {
                        DetailPageTab.INFO -> InfoPageHost(
                            args = InfoPageArgs(
                                subject = subject,
                                isDetailLoading = isDetailLoading,
                                isFriendsLoading = isFriendsLoading,
                                canWriteToAniList = canWriteToAniList,
                                holdDurationSeconds = holdDurationSeconds,
                                swipeEnabled = swipeEnabled,
                                onAddToPlanning = onAddToPlanning,
                                onAddToWatching = onAddToWatching,
                                quickAddStatus = quickAddStatus,
                                friends = friends,
                                onAddMediaToPlanning = onAddMediaToPlanning,
                                onAddMediaToWatching = onAddMediaToWatching,
                                entryEditor = entryEditor,
                                editState = editState,
                                quickEditState = quickEditState,
                                onClose = onDismiss,
                                onOpenMedia = onOpenMedia,
                                onOpenStudio = onOpenStudio,
                                onOpenCharacter = onOpenCharacter,
                                onOpenStaff = onOpenStaff,
                                onEditEntry = onEditEntry,
                                onFindSimilar = onFindSimilar,
                                onOpenPoster = onOpenPoster,
                                isFavourite = isFavourite,
                                isFavouriteBusy = isFavouriteBusy,
                                onToggleFavourite = onToggleFavourite
                            ),
                            onOpenAppearance = { onShowAppearanceChange(true) },
                            modifier = Modifier.fillMaxSize(),
                            listState = infoListState,
                            bottomContentPadding = navClearance,
                            infoBackdropSource = themeSettings.infoBackdropSource,
                            infoBackdropBlur = themeSettings.infoBackdropBlur,
                            infoBackdropTint = themeSettings.infoBackdropTint,
                            showInfoWatchTime = themeSettings.showInfoWatchTime
                        )

                        DetailPageTab.WATCH_ORDER ->
                            com.anisequel.ui.components.detail.info.WatchOrderPage(
                                subject = media,
                                // The destination is title-scoped. Let the new title
                                // choose its own default tab while this one keeps its
                                // Watch Order selection for the return trip.
                                onOpenMedia = onOpenMedia,
                                onClose = { onShowWatchOrderChange(false) },
                                entryEditor = entryEditor,
                                immersive = immersive,
                                bottomContentPadding = navClearance,
                                modifier = Modifier.fillMaxSize()
                            )

                        DetailPageTab.COMMENTS -> MediaCommentsPage(
                            store = commentsStore,
                            mediaTitle = media.displayName,
                            immersive = immersive,
                            bottomContentPadding = navClearance,
                            onClose = { onShowCommentsChange(false) },
                            listState = commentsListState,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            SequelDetailDock(
                destinations = destinations,
                selected = selected,
                showEntrySheet = showEntrySheet,
                sheetDragging = sheetDragging,
                dragFraction = dragFraction,
                sheetOffset = sheetOffset,
                containerHeightPx = containerHeightPx,
                dockHeightPx = dockHeightPx,
                immersive = immersive,
                onDockHeightChange = { dockHeightPx = it },
                onSelectInfo = {
                    if (showEntrySheet) closeEntrySheet()
                    onShowCommentsChange(false)
                    onShowWatchOrderChange(false)
                },
                onSelectWatchOrder = {
                    if (showEntrySheet) closeEntrySheet()
                    onShowCommentsChange(false)
                    onShowWatchOrderChange(true)
                },
                onSelectComments = {
                    if (showEntrySheet) closeEntrySheet()
                    onShowWatchOrderChange(false)
                    onShowCommentsChange(true)
                },
                // My Entry is a tab beside Comments, not a second layer over it. This
                // used to leave showComments true, so tapping My Entry from the
                // thread drew the editor over a still-composed Comments page, and
                // dismissing the editor uncovered that page again even though the
                // reader had moved on. Close it first, the same way selecting Info
                // does.
                onEditEntry = {
                    onShowCommentsChange(false)
                    onShowWatchOrderChange(false)
                    onShowEntrySheetChange(true)
                }
            )

            SequelDetailEntryOverlay(
                media = media,
                showEntrySheet = showEntrySheet,
                entryEditor = entryEditor,
                editState = editState,
                immersive = immersive,
                containerHeightPx = containerHeightPx,
                sheetOffset = sheetOffset,
                sheetDragging = sheetDragging,
                dragFraction = dragFraction,
                onDragFractionChange = onDragFractionChange,
                onSheetDraggingChange = onSheetDraggingChange,
                closeEntrySheet = closeEntrySheet,
                onHide = { onShowEntrySheetChange(false) },
                scope = scope
            )
        }
    }

        // Last, so it covers the capsule as well as the page: while the
        // appearance editor is open there is one way back, and a bar that
        // still switched pages underneath it would be a second.
        //
        // The editor writes the same preferences the page reads, so moving a
        // chip changes the entire page behind this overlay and the miniature
        // in front of it at the same time. That is the live preview: it is
        // the page, not a copy of it.
        if (showAppearance) {
            DetailAppearanceLayer(
                media = media,
                preferences = themePreferences,
                settings = themeSettings,
                onClose = { onShowAppearanceChange(false) }
            )
        }
    }
        // Last child of the root Box, so the copy is drawn above the page
        // and its scrim and is never clipped by either.
        coverFlight.Overlay(posterUrl.orEmpty())
    }
}



/**
 * The page's own destinations, in capsule order.
 *
 * Watch order sits second, directly after Info, because it is reached from the
 * info page's franchise cards and is the second question a reader asks about a
 * series ("what exists", then "in what order"); Comments and My Entry follow
 * when their stores back them. Watch order appears only while its Details-page
 * visibility switch is on - the Details page stays reachable from Info either
 * way, which is how it is brought back.
 */
private fun detailDestinations(
    hasWatchOrder: Boolean,
    hasComments: Boolean,
    hasEditor: Boolean
): List<NavigationDestination> = buildList {
    add(NavigationDestination("Info", AppVectorIcons.Info, DETAIL_TAB_INFO))
    if (hasWatchOrder) {
        add(NavigationDestination("Watch Order", AppVectorIcons.List, DETAIL_TAB_WATCH_ORDER))
    }
    if (hasComments) {
        add(NavigationDestination("Comments", AppVectorIcons.ActivityReplies, DETAIL_TAB_COMMENTS))
    }
    if (hasEditor) {
        add(NavigationDestination("My Entry", AppVectorIcons.EditEntry, DETAIL_TAB_EDIT))
    }
}

/**
 * The selected destination on the detail capsule, found by tag.
 *
 * It used to be arithmetic on store presence (Info 0, Watch order 1, Comments
 * 2, My Entry last), which silently broke the moment a destination became
 * conditional for a second reason - the watch-order toggle made every index
 * after it conditional on a preference as well as a store. Tag lookup cannot
 * drift that way: whatever the list holds, the open overlay names its slot.
 */
private fun detailSelected(
    destinations: List<NavigationDestination>,
    showEntrySheet: Boolean,
    showComments: Boolean,
    showWatchOrder: Boolean
): Int {
    val tag = when {
        showEntrySheet -> DETAIL_TAB_EDIT
        showComments -> DETAIL_TAB_COMMENTS
        showWatchOrder -> DETAIL_TAB_WATCH_ORDER
        else -> DETAIL_TAB_INFO
    }
    val index = destinations.indexOfFirst { it.testTag == tag }
    return if (index >= 0) index else 0
}

/**
 * How fast a release flees downward, in sheet-heights per second, before the
 * entry overlay's settle stops asking where the finger let go and just closes.
 * A flick covers the rest of the travel in the time the finger is already gone;
 * deciding it by release fraction alone snapped hard flicks back open.
 */
private const val ENTRY_SHEET_FLING_PER_SECOND = 1.5f

/**
 * How long a velocity sample stays believable. Drag events stop while the
 * finger holds still, so a sample from before a pause describes a drag that
 * is no longer happening; past this gap the release is a placement again.
 */
private const val ENTRY_SHEET_VELOCITY_STALE_MILLIS = 100L

private const val DETAIL_TAB_INFO = "detail_tab_info"
private const val DETAIL_TAB_WATCH_ORDER = "detail_tab_watch_order"
private const val DETAIL_TAB_COMMENTS = "detail_tab_comments"
private const val DETAIL_TAB_EDIT = "detail_tab_edit"

/** The page's bottom clearance: the capsule's measured height, or the nav bar. */
private fun detailNavClearance(
    hasDock: Boolean,
    dockHeightPx: Int,
    dockHeight: Dp,
    immersive: Boolean,
    navigationInset: Dp
): Dp {
    val immersiveLift = if (immersive) 12.dp else 0.dp
    return if (hasDock) {
        (if (dockHeightPx > 0) dockHeight else 112.dp) + DOCK_GAP + immersiveLift
    } else {
        navigationInset + 28.dp + immersiveLift
    }
}

/**
 * The floating capsule. It travels with My Entry and fades as the sheet covers
 * it; the page owns the measured dock height because it is also the page's
 * bottom clearance.
 */
@Composable
private fun BoxScope.SequelDetailDock(
    destinations: List<NavigationDestination>,
    selected: Int,
    showEntrySheet: Boolean,
    sheetDragging: Boolean,
    dragFraction: () -> Float,
    sheetOffset: Animatable<Float, AnimationVector1D>,
    containerHeightPx: Float,
    dockHeightPx: Int,
    immersive: Boolean,
    onDockHeightChange: (Int) -> Unit,
    onSelectInfo: () -> Unit,
    onSelectWatchOrder: () -> Unit,
    onSelectComments: () -> Unit,
    onEditEntry: () -> Unit
) {
    // Always drawn, even with a single destination: a bar that vanished with a
    // section would take the reader's place on the page with it. Selection is
    // resolved by tag, never by position - see `detailSelected` for why position
    // arithmetic broke here.
    //
    // The trailing eye that used to sit here is gone: showing and hiding the
    // Watch Order section is a Details-page switch now, beside the backdrop and
    // the watch-time line, because a settings toggle among navigation pills read
    // as a sixth destination that acted on nothing visible.
    ExpressiveNavigationBar(
        destinations = destinations,
        selectedIndex = selected,
        onSelect = { index ->
            when (destinations[index].testTag) {
                DETAIL_TAB_INFO -> onSelectInfo()
                DETAIL_TAB_WATCH_ORDER -> onSelectWatchOrder()
                DETAIL_TAB_COMMENTS -> onSelectComments()
                DETAIL_TAB_EDIT -> onEditEntry()
            }
        },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .onSizeChanged { onDockHeightChange(it.height) }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = if (immersive) 12.dp else 0.dp)
            .graphicsLayer {
                if (showEntrySheet) {
                    // Read the live offset here so the capsule follows
                    // the finger during a drag instead of only
                    // catching up when the sheet settles.
                    val hidden = if (sheetDragging) {
                        dragFraction()
                    } else {
                        sheetOffset.value
                    }
                    translationY = -(
                        (1f - hidden) * containerHeightPx +
                            dockHeightPx + 12.dp.toPx()
                        )
                    alpha = (hidden / 0.4f).coerceIn(0f, 1f)
                }
            }
    )
}

/**
 * The entry sheet's release-velocity sampling, split out of the overlay so
 * the sampling rules stay in one small place — and the overlay's own
 * complexity stays under the ceiling CodeFactor enforces.
 *
 * Samples arrive per drag event (fraction of sheet height per second,
 * exponentially smoothed), because `detectVerticalDragGestures` reports no
 * velocity of its own. A sample after a pause *replaces* rather than blends:
 * drag events stop while the finger holds still, so the pre-pause velocity
 * is not part of the movement that follows. [releaseVelocity] reads 0 once
 * the last sample is stale, so a held-then-released finger is a placement,
 * never a fling from rest.
 */
private class EntrySheetDragTracker {
    private var dragVelocity = 0f
    private var lastSampleMillis = 0L

    fun onDragStart() {
        dragVelocity = 0f
        lastSampleMillis = 0L
    }

    fun sample(dragAmountPx: Float, containerHeightPx: Float, nowMillis: Long) {
        if (lastSampleMillis > 0L && nowMillis > lastSampleMillis) {
            val instant = dragAmountPx / containerHeightPx *
                1000f / (nowMillis - lastSampleMillis)
            dragVelocity = if (
                nowMillis - lastSampleMillis > ENTRY_SHEET_VELOCITY_STALE_MILLIS
            ) {
                instant
            } else {
                dragVelocity * 0.6f + instant * 0.4f
            }
        }
        lastSampleMillis = nowMillis
    }

    fun releaseVelocity(nowMillis: Long): Float =
        if (
            lastSampleMillis > 0L &&
            nowMillis - lastSampleMillis > ENTRY_SHEET_VELOCITY_STALE_MILLIS
        ) {
            0f
        } else {
            dragVelocity
        }
}

/**
 * Where a released entry-sheet drag settles: a flick decides by velocity, a
 * placement by position. Without the velocity arm a hard downward flick
 * released above the peek band snapped back open, and one released just past
 * it animated back *up* to the peek.
 */
private fun entrySheetSettleTarget(settled: Float, releaseVelocity: Float): Float = when {
    releaseVelocity > ENTRY_SHEET_FLING_PER_SECOND -> 1f
    releaseVelocity < -ENTRY_SHEET_FLING_PER_SECOND -> 0f
    settled < 0.18f -> 0f
    settled < 0.62f -> 0.4f
    else -> 1f
}

/**
 * The "My Entry" overlay: a full-height sheet translated from below, with its
 * own drag handle and header. Extracted from [SequelDetailPage] so the page's
 * layout does not also carry the drag gesture and its three settle stops.
 */
@Composable
private fun BoxScope.SequelDetailEntryOverlay(
    media: MediaNode,
    showEntrySheet: Boolean,
    entryEditor: EntryEditor?,
    editState: EntryEditState,
    immersive: Boolean,
    containerHeightPx: Float,
    sheetOffset: Animatable<Float, AnimationVector1D>,
    sheetDragging: Boolean,
    dragFraction: () -> Float,
    onDragFractionChange: (Float) -> Unit,
    onSheetDraggingChange: (Boolean) -> Unit,
    closeEntrySheet: () -> Unit,
    onHide: () -> Unit,
    scope: CoroutineScope
) {
    if (showEntrySheet && entryEditor != null) {
        // The sheet opens at the full height of the window and is
        // translated down from there. Its three stops are the open
        // position, the 60% peek its handle drags to, and closed;
        // it used to *open* on the peek, which is why the form looked
        // cut down to its first three rows.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The full height is laid out once and the sheet is moved
                // in the draw phase. Sizing it to `1f - offset` made every
                // frame of the open animation re-measure and re-flow the
                // form: the rows squashed while the sheet rose, and the
                // pinned Save bar slid under the reader's thumb.
                .fillMaxHeight()
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    val hidden = if (sheetDragging) {
                        dragFraction()
                    } else {
                        sheetOffset.value
                    }
                    translationY = hidden * containerHeightPx
                }
                .background(
                    MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(topStart = ExpressiveShapes.ExtraLargeCorner, topEnd = ExpressiveShapes.ExtraLargeCorner)
                )
                // Claim the overlay's own area. A Column has no pointer
                // handler of its own, so a tap on the sheet's padding was
                // hit-tested straight through to the Info page composed
                // underneath it - opening a relation card or scrolling the
                // synopsis behind the editor. One handler here is enough
                // to make the sheet the hit target for every point it
                // covers; it consumes nothing, so the fields inside it
                // still receive their own events.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
                .statusBarsPadding()
                .immersiveDisplayInsets(immersive)
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 24.dp)
                .testTag("detail_my_entry_sheet")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(containerHeightPx, showEntrySheet) {
                        // Velocity sampling lives in the tracker below the
                        // overlay: folded inline it pushed this composable's
                        // complexity past the lint ceiling, and the sampling
                        // rules (staleness, smoothing) are its own job.
                        val dragTracker = EntrySheetDragTracker()
                        // The stop the last settle chose (open, on first
                        // composition) — where a cancelled drag returns to,
                        // instead of forgetting a peek it was resting at.
                        var restingStop = 0f
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragTracker.onDragStart()
                                // Start from wherever the sheet actually
                                // is, so grabbing it mid-spring does not
                                // jump it back to its resting offset.
                                onDragFractionChange(sheetOffset.value)
                                onSheetDraggingChange(true)
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                if (containerHeightPx > 0f) {
                                    onDragFractionChange(
                                        (dragFraction() + dragAmount / containerHeightPx)
                                            .coerceIn(0f, 1f)
                                    )
                                    dragTracker.sample(
                                        dragAmount,
                                        containerHeightPx,
                                        change.uptimeMillis
                                    )
                                }
                            },
                            onDragEnd = {
                                // Three stops: open, the 60% peek, and
                                // closed. The peek is the resting height
                                // the 2.4 sheet documented; the sheet now
                                // *opens* past it, so reaching it is a
                                // choice rather than the first thing the
                                // reader has to undo.
                                // A flick decides by velocity, a placement by
                                // position — see `entrySheetSettleTarget`. A
                                // finger that held still before letting go
                                // placed the sheet; the tracker's release
                                // velocity already reads 0 for that case.
                                val target = entrySheetSettleTarget(
                                    settled = dragFraction(),
                                    releaseVelocity = dragTracker.releaseVelocity(
                                        SystemClock.uptimeMillis()
                                    )
                                )
                                restingStop = target
                                scope.launch {
                                    // Hand the drag's last position to the
                                    // animatable before the gesture state
                                    // stops drawing from it, or the sheet
                                    // snaps back for one frame.
                                    sheetOffset.snapTo(dragFraction())
                                    onSheetDraggingChange(false)
                                    if (target >= 1f) {
                                        sheetOffset.animateTo(
                                            1f,
                                            ExpressiveMotion.SettleSpatial
                                        )
                                        onHide()
                                    } else {
                                        sheetOffset.animateTo(
                                            target,
                                            ExpressiveMotion.DefaultSpatial
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    sheetOffset.snapTo(dragFraction())
                                    onSheetDraggingChange(false)
                                    // Back to the stop this drag started
                                    // from — cancelling at the peek used to
                                    // reopen the sheet fully, as if the peek
                                    // had never been chosen.
                                    sheetOffset.animateTo(
                                        restingStop,
                                        ExpressiveMotion.SettleSpatial
                                    )
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp),
                    // The grab handle is the only affordance saying the
                    // sheet can be dragged: at 1.9:1 it was a smudge.
                    color = AniSequelTheme.emphasis.muted,
                    shape = ExpressiveShapes.full
                ) {}
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "My Entry",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOfNotNull(
                            media.displayName,
                            editState.draft?.status?.let {
                                ListStatuses.label(it, media.isManga)
                            }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("detail_edit_subtitle")
                    )
                }
                IconButton(
                    onClick = closeEntrySheet,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            androidx.compose.foundation.shape.CircleShape
                        )
                        .testTag("detail_edit_close")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Close My Entry"
                    )
                }
            }
            // `weight(1f)`, not the default `fillMaxSize()`. A
            // Column measures non-weighted children against an
            // unbounded height, so the tab's own `weight(1f)` scroll
            // area and its pinned action bar were being measured
            // against infinity: the fields drew wherever they landed
            // and the bar sat directly under the third row, which is
            // exactly the cut-down form in the report. Weighting it
            // hands the tab the space between the header and the
            // bottom of the sheet, which is what makes the full form
            // - dates, private switch, notes and the action bar -
            // scroll inside a bounded box.
            DetailEditTab(
                media = media,
                editor = entryEditor,
                state = editState,
                scope = scope,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * The gap between the floating capsule and the last card that can scroll under it.
 *
 * Not zero: the capsule has a 6dp shadow and the page's cards have their own
 * elevation, so a card that stopped exactly at the bar's top edge looked welded to
 * it. 16dp is the same rhythm the cards use between themselves.
 */
private val DOCK_GAP = 16.dp
