package com.anisequel.ui.screens.tier

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.tierTileCornerRadius
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveCountBadge
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import kotlinx.coroutines.isActive

// ---------------------------------------------------------------------------
// The pool, drawn as a shelf under the board.
//
// ## Why this is not part of `layoutTierList`
//
// The board's geometry is computed once in the domain and drawn twice - by Compose
// and by the SVG exporter - which is what stops an exported file disagreeing with
// the screen it came from. The tray is deliberately **not** in that layout, and the
// reason is the same one seen from the other side: the tray is not part of the
// artifact.
//
// A tier list is its rows. The pool of unranked titles is the workspace you rank
// them *from*, and it has no business in a file somebody posts to the internet.
// Putting it in the shared layout would have bought nothing and cost the export a
// row of titles nobody asked to publish.
//
// ## Why a drag starts here rather than on the board
//
// Filing a title used to need three taps: tap the poster, a sheet opens, pick a
// tier. Ranking forty of them is a hundred and twenty taps. Long-pressing a tray
// poster and dropping it on a row is one gesture, and it is the gesture a tier list
// is actually made of.
//
// ## Why the drop is resolved in window space
//
// The tray sits below a scrolling column and the board scrolls inside it, so the
// two have different origins and neither is the one a drop should be resolved
// against. The board publishes the only window-to-drop mapping it has -
// `TierBoardViewport.dropResolver`, derived from the same layout its own drag
// resolves against - and the tray calls it at release. Nothing here converts
// between coordinate spaces, and a drop cannot land in the wrong place because
// two origins disagreed about zero - nor can it land at the end of a row when
// the finger was over the seam between two posters.
// ---------------------------------------------------------------------------

/**
 * The in-flight tray drag, hoisted so the ghost can be drawn over the board.
 *
 * A holder rather than three `remember`s in the screen because the tray writes it
 * and the screen's overlay reads it, and those are different composables: the
 * ghost has to be a *sibling* of the board, not a child of the tray, or the tray's
 * `Surface` would clip it away for the entire part of the gesture that matters.
 *
 * [windowX] and [windowY] are the finger; [liftedY] is the poster's top edge. The
 * two Y values are separate because the ghost keeps the exact grip it was picked
 * up with: a press near the top of a tile does not make the poster jump upward,
 * and a press near the bottom does not drop it below the finger. The old half-height
 * offset centred the poster on the finger, which only looked right when the press
 * happened to land in the middle.
 */
@Stable
internal class TierTrayDrag {
    var mediaId by mutableStateOf<Int?>(null)
    var windowX by mutableFloatStateOf(0f)
    var windowY by mutableFloatStateOf(0f)
    var liftedY by mutableFloatStateOf(0f)

    /**
     * Where in the tile the finger landed, in px, horizontally.
     *
     * Held so the ghost keeps the same grip the finger has rather than snapping to
     * the tile's left edge. The poster used to be tracked on Y alone, so a drag
     * pinned the ghost to the screen's left edge and the thing under the finger and
     * the thing being dragged were two hundred dp apart.
     */
    var grabOffsetX by mutableFloatStateOf(0f)

    /** The poster's left edge, in window px. */
    val posterX: Float get() = windowX - grabOffsetX
}

/** Height the tray occupies at the bottom of the screen.
 *
 * The screen reserves this plus the floating toolbar as the board's bottom
 * padding. The three parts have to add up exactly:
 * [TIER_TRAY_HEADER_HEIGHT] for the label row, [TIER_TRAY_ITEM_HEIGHT] for the
 * posters, and [TIER_TRAY_BOTTOM_GAP] under them. A tray declared taller than its
 * content leaves the board reserving dead space; a tray declared shorter clips its
 * posters, and then the hit test in `trayItemAt` is aimed at a poster that is not
 * drawn where it thinks. The sum is asserted by `TierBoardRedesignTest`.
 */
internal val TIER_TRAY_HEADER_HEIGHT: Dp = 40.dp
internal val TIER_TRAY_ITEM_WIDTH: Dp = 64.dp

/** The poster's height, a constant so the hit test and the tile cannot disagree. */
internal val TIER_TRAY_ITEM_HEIGHT: Dp = TIER_TRAY_ITEM_WIDTH * 1.5f
internal val TIER_TRAY_BOTTOM_GAP: Dp = 8.dp
internal val TIER_TRAY_HEIGHT: Dp =
    TIER_TRAY_HEADER_HEIGHT + TIER_TRAY_ITEM_HEIGHT + TIER_TRAY_BOTTOM_GAP

/**
 * The tray collapsed to its header: the handle and the count, nothing else.
 *
 * Exactly the header's own height, because the handle pill is drawn over the
 * header row's top edge rather than in a band of its own - the row is where a
 * collapsed tray is grabbed to open again, and it keeps the same target it had
 * when open.
 */
internal val TIER_TRAY_COLLAPSED_HEIGHT: Dp = TIER_TRAY_HEADER_HEIGHT

/**
 * The air between the floating tray and the bottom of the screen.
 *
 * The tray floats inset from the edges now (its own rounded card rather than a
 * shelf welded to the bottom), so the board's bottom inset and the drop
 * occlusion are this gap taller than the tray itself: both are measured from
 * the wrapper the screen lays out, which includes this padding, and the lift
 * arithmetic in `TierBoardScreen` starts from the same named value so the
 * controls, the inset and the occlusion cannot drift apart by it.
 */
internal val TIER_TRAY_FLOAT_GAP: Dp = 12.dp

private val TRAY_ITEM_GAP = 8.dp
private val TRAY_PADDING = 12.dp

/**
 * The pool of unranked titles, under the board, each one draggable into a tier.
 *
 * Pinned to the bottom of the screen rather than placed after the last row, for two
 * reasons. It has to be reachable the whole time - a tray that scrolls out of view
 * is a tray you cannot drag *from* - and a fixed height is what lets the screen
 * reserve exactly that much padding under the board, so the last tier row can
 * always be scrolled clear of it instead of being covered by it.
 *
 * [onDrop] is handed the release point in *window* coordinates rather than a tier
 * id: the board owns the only window-to-placement mapping, and the release has to
 * be resolved when it happens - not from whatever the last recomposition saw - so
 * the screen asks the board with the tray's live position. See
 * `TierBoardViewport.dropResolver`.
 *
 * The header is a full-width tap target that opens the picker. The tray is a
 * sideways row, so the two-hundredth unranked title is a lot of swiping away; the
 * sheet is where you go when you know the title's name rather than its poster.
 *
 * [enabled] is the board's lock. While it is false the shelf is still drawn - the
 * count is part of what the board is showing - but nothing in it starts a drag or
 * opens a sheet, and its header says so instead of offering "Browse all" to a
 * board that will ignore the tap. A drag already in flight is cancelled when the
 * lock lands, because the pointer handler is removed underneath it and its
 * `onDragCancel` would otherwise never run.
 */
@Composable
internal fun TierTray(
    candidates: List<TierCandidate>,
    drag: TierTrayDrag,
    onDrop: (mediaId: Int, windowX: Float, windowY: Float) -> Unit,
    onItemTap: (Int) -> Unit,
    onBrowse: () -> Unit,
    enabled: Boolean = true,
    collapsed: Boolean = false,
    onToggleCollapsed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (candidates.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    // State objects rather than delegated vars: the drag handler reads them
    // from its pointer-input coroutine, which outlives recomposition.
    val trayWindowX = remember { mutableFloatStateOf(0f) }
    val trayWindowY = remember { mutableFloatStateOf(0f) }
    val trayWidthPx = remember { mutableFloatStateOf(0f) }
    val trayHeightPx = remember { mutableFloatStateOf(0f) }
    // Read through a State rather than keyed into `pointerInput`: an in-flight
    // gesture must survive the pool changing under it, or the handler is replaced
    // without delivering `onDragCancel` and the ghost stays frozen.
    val latestCandidates = rememberUpdatedState(candidates)
    // Read through `rememberUpdatedState` for the same reason: an in-flight drag
    // must not call the callback from the composition that installed the handler,
    // which may have captured a lock state or a parent callback that has since
    // changed.
    val latestOnDrop = rememberUpdatedState(onDrop)

    LaunchedEffect(enabled, collapsed) {
        // Both locking and collapsing remove the pointer handler underneath a live
        // gesture; without this the drag would outlive the handler that was going
        // to clear it.
        if (!enabled || collapsed) drag.mediaId = null
    }

    // Dimmed rather than hidden: dimming says "still yours, just not editable",
    // and the same shelf comes back at full strength when the lock goes off.
    val posterAlpha: State<Float> = animateFloatAsState(
        targetValue = if (enabled) 1f else 0.55f,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_tray_alpha"
    )

    // The tray's own collapse: header-only rather than gone, so the pool stays
    // one tap away while the board underneath gets its bottom rows back. The
    // height is animated (and read here, in composition) because it is layout:
    // the posters below the header clip away as it shrinks instead of the whole
    // shelf vanishing in a frame. The screen's occlusion follows the wrapper's
    // measured height, so a collapsed tray honestly occludes less.
    val trayHeight by animateDpAsState(
        targetValue = if (collapsed) TIER_TRAY_COLLAPSED_HEIGHT else TIER_TRAY_HEIGHT,
        animationSpec = ExpressiveMotion.FastSpatialDp,
        label = "tier_tray_height"
    )
    val showPosters = trayHeight > TIER_TRAY_HEADER_HEIGHT + 4.dp

    TierTrayEdgeAutoScroll(
        mediaId = drag.mediaId,
        windowX = { drag.windowX },
        windowY = { drag.windowY },
        trayLeft = { trayWindowX.floatValue },
        trayTop = { trayWindowY.floatValue },
        trayBottom = { trayWindowY.floatValue + trayHeightPx.floatValue },
        trayWidthPx = { trayWidthPx.floatValue },
        listState = listState,
        density = density.density
    )

    // Whether the row can travel each way, read in the draw phase by the edge
    // fades below. The fades used to be unconditional, so at the start of the
    // pool the left band dimmed the first poster under a gradient that had
    // nothing to fade into.
    val canScrollBack = remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    val canScrollForward = remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }

    val trayShape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)
    // The card's height is animated (fold and unfold) and the poster row is
    // taller than the card while it is still growing: unclipped, the row draws
    // straight past the card's bottom edge onto the board for the length of the
    // animation. Clipping to the card's own shape is what makes the fold read
    // as the card folding rather than the posters sliding out of it.
    Surface(
        shape = trayShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(trayHeight)
            .clip(trayShape)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                trayShape
            )
            .testTag("tier_tray")
            .onGloballyPositioned { coordinates ->
                val window = coordinates.localToWindow(Offset.Zero)
                trayWindowX.floatValue = window.x
                trayWindowY.floatValue = window.y
                trayWidthPx.floatValue = coordinates.size.width.toFloat()
                trayHeightPx.floatValue = coordinates.size.height.toFloat()
            }
            .tierTrayDragHandler(
                drag = drag,
                listState = listState,
                enabled = enabled,
                collapsed = collapsed,
                haptics = haptics,
                pxPerDp = density.density,
                candidatesState = latestCandidates,
                onDropState = latestOnDrop,
                trayX = trayWindowX,
                trayY = trayWindowY
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TierTrayHeader(
                    count = candidates.size,
                    enabled = enabled,
                    collapsed = collapsed,
                    onBrowse = onBrowse,
                    onToggleCollapsed = onToggleCollapsed
                )

                if (showPosters) {
                    TierTrayPosterRow(
                        listState = listState,
                        candidates = candidates,
                        enabled = enabled,
                        posterAlpha = posterAlpha,
                        canScrollBack = canScrollBack,
                        canScrollForward = canScrollForward,
                        onItemTap = onItemTap
                    )
                }

                Spacer(modifier = Modifier.height(TIER_TRAY_BOTTOM_GAP))
            }
            // The handle: drawn over the header row's top edge, in the empty
            // middle of it, so the collapsed tray can be grabbed back open at
            // the same place a sheet's handle sits. It is decoration only - the
            // chevron and the header itself are the targets.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    .testTag("tier_tray_handle")
            )
        }
    }
}


/**
 * The sideways poster row and its edge fades, split from [TierTray] so the
 * tray body stays a composition of the header, the row and the handle rather
 * than one function holding the drag gesture, the list and the chrome.
 */
@Composable
private fun TierTrayPosterRow(
    listState: LazyListState,
    candidates: List<TierCandidate>,
    enabled: Boolean,
    posterAlpha: State<Float>,
    canScrollBack: State<Boolean>,
    canScrollForward: State<Boolean>,
    onItemTap: (Int) -> Unit
) {
    // The posters, with a fade at each end: a sideways row clipped by the
    // card's edge reads as cut off; dissolving into the card surface read
    // as continuing. The fades are paint, not layout, and sit after the
    // row so they draw over its ends without touching its hit test.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(TIER_TRAY_ITEM_HEIGHT)
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = TRAY_PADDING),
            horizontalArrangement = Arrangement.spacedBy(TRAY_ITEM_GAP),
            modifier = Modifier
                .fillMaxSize()
                // Read in the draw phase, so flipping the lock fades the
                // shelf without re-measuring every poster in it.
                .graphicsLayer { alpha = posterAlpha.value }
        ) {
            items(candidates, key = { it.mediaId }) { candidate ->
                TierTrayTile(
                    candidate = candidate,
                    enabled = enabled,
                    onTap = { onItemTap(candidate.mediaId) },
                    // Placement, so placing or removing a poster slides its
                    // neighbours into the gap instead of teleporting them.
                    // A drag in flight changes no list, so this stays out of
                    // the gesture's way.
                    modifier = Modifier.animateItem(
                        placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                        fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                        fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                    )
                )
            }
        }
        val fadeColor = MaterialTheme.colorScheme.surfaceContainer
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(20.dp)
                // Read in the draw phase: scrolling the row invalidates the
                // layer rather than recomposing the tray on every frame.
                .graphicsLayer { alpha = if (canScrollBack.value) 1f else 0f }
                .background(
                    Brush.horizontalGradient(listOf(fadeColor, fadeColor.copy(alpha = 0f)))
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(20.dp)
                .graphicsLayer { alpha = if (canScrollForward.value) 1f else 0f }
                .background(
                    Brush.horizontalGradient(
                        listOf(fadeColor.copy(alpha = 0f), fadeColor)
                    )
                )
        )
    }
}

private fun Modifier.tierTrayDragHandler(
    drag: TierTrayDrag,
    listState: LazyListState,
    enabled: Boolean,
    collapsed: Boolean,
    haptics: HapticFeedback,
    pxPerDp: Float,
    candidatesState: State<List<TierCandidate>>,
    onDropState: State<(mediaId: Int, windowX: Float, windowY: Float) -> Unit>,
    trayX: MutableFloatState,
    trayY: MutableFloatState
): Modifier = pointerInput(listState, enabled, collapsed) {
    if (!enabled || collapsed) return@pointerInput
    val tileWidthPx = TIER_TRAY_ITEM_WIDTH.value * pxPerDp
    val tileHeightPx = TIER_TRAY_ITEM_HEIGHT.value * pxPerDp
    val gapPx = TRAY_ITEM_GAP.value * pxPerDp
    val paddingPx = TRAY_PADDING.value * pxPerDp
    val postersTopPx = TIER_TRAY_HEADER_HEIGHT.value * pxPerDp

    detectDragGesturesAfterLongPress(
        onDragStart = { offset ->
            // The LazyRow's own scroll is part of where a poster is. It used
            // to be ignored, so after scrolling the pool sideways a
            // long-press picked up whichever poster was that many slots from
            // the *unscrolled* position - or nothing at all, past the end of
            // the unscrolled row - and then filed that wrong title into the
            // tier the drop landed on.
            val scroll = listState.firstVisibleItemIndex * (tileWidthPx + gapPx) +
                listState.firstVisibleItemScrollOffset
            val pool = candidatesState.value
            val slot = trayItemAt(
                count = pool.size,
                pointerX = offset.x + scroll,
                pointerY = offset.y - postersTopPx,
                tileWidthPx = tileWidthPx,
                tileHeightPx = tileHeightPx,
                gapPx = gapPx,
                paddingPx = paddingPx
            )
            if (slot == null) return@detectDragGesturesAfterLongPress

            drag.mediaId = pool[slot].mediaId
            drag.windowX = trayX.floatValue + offset.x
            drag.windowY = trayY.floatValue + offset.y
            // The tile's own top edge, not half a poster above the finger:
            // the grip is preserved for the whole gesture, and the ghost
            // starts exactly where the poster was drawn.
            drag.liftedY = trayY.floatValue + postersTopPx
            drag.grabOffsetX = offset.x -
                (paddingPx + slot * (tileWidthPx + gapPx) - scroll)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        },
        onDrag = { change, amount ->
            change.consume()
            // Both axes. amount.x used to be discarded, which is what pinned
            // the ghost to the left edge for the whole gesture.
            drag.windowX += amount.x
            drag.windowY += amount.y
            drag.liftedY += amount.y
        },
        onDragEnd = {
            val mediaId = drag.mediaId
            if (mediaId != null) {
                // The live drag position rather than whatever the last
                // composition saw: the final pointer move is not required to
                // have recomposed anything, and a drop that lands a frame
                // behind the finger is a drop into the wrong row.
                onDropState.value(mediaId, drag.windowX, drag.windowY)
            }
            drag.mediaId = null
        },
        onDragCancel = { drag.mediaId = null }
    )
}

/**
 * The tray's header row: title, count, the one command (browse, view-only note,
 * or nothing while collapsed) and the fold chevron. Extracted from the tray body
 * so the drag handling and the poster row - the parts with reasons to change
 * independently - do not share a function with the header's presentation logic.
 */
@Composable
private fun TierTrayHeader(
    count: Int,
    enabled: Boolean,
    collapsed: Boolean,
    onBrowse: () -> Unit,
    onToggleCollapsed: () -> Unit
) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TIER_TRAY_HEADER_HEIGHT)
                // Collapsed, the whole header is the way back open; open and
                // enabled, it is still the browse shortcut it always was.
                .clickable(
                    enabled = collapsed || enabled,
                    onClick = { if (collapsed) onToggleCollapsed() else onBrowse() }
                )
                .padding(horizontal = TRAY_PADDING)
                .testTag("tier_tray_browse"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Unranked",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveCountBadge(count = count)
            Spacer(modifier = Modifier.weight(1f))
            AnimatedContent(
                targetState = trayHeaderAction(enabled, collapsed),
                transitionSpec = {
                    fadeIn(ExpressiveMotion.FastEffects) togetherWith
                        fadeOut(ExpressiveMotion.FastEffects)
                },
                label = "tier_tray_action"
            ) { action ->
                when (action) {
                    TierTrayHeaderAction.BROWSE -> {
                        // A tonal pill rather than bare text: browse is the
                        // tray's one command, and a command should look like
                        // something pressable at the size of a thumb.
                        Row(
                            modifier = Modifier
                                .clip(ExpressiveShapes.pill)
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Browse all",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = AppVectorIcons.SequelArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    TierTrayHeaderAction.VIEW_ONLY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = AppVectorIcons.Privacy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "View only",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TierTrayHeaderAction.COLLAPSED -> Unit
                }
            }
            // One chevron rotated by the collapse state rather than two glyphs
            // swapped in a frame: the fold is an animated height, and an icon
            // that flipped instantly read as a different control arriving.
            val chevronRotation: State<Float> = animateFloatAsState(
                targetValue = if (collapsed) 0f else 180f,
                animationSpec = ExpressiveMotion.FastSpatial,
                label = "tier_tray_chevron"
            )
            IconButton(
                onClick = onToggleCollapsed,
                modifier = Modifier.testTag("tier_tray_toggle")
            ) {
                Icon(
                    imageVector = AppVectorIcons.ExpandMore,
                    contentDescription = if (collapsed) {
                        "Expand the unranked tray"
                    } else {
                        "Collapse the unranked tray"
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer {
                        rotationZ = chevronRotation.value
                    }
                )
            }
        }
}

/**
 * Which poster slot a long-press landed on, or null for the tray's empty space.
 *
 * An *index* rather than a media id, because the caller already holds the ordered
 * candidate list: an index into it cannot go stale, where a media id captured in a
 * gesture closure outlives the list that referred to it.
 *
 * Arithmetic rather than a scan, because a horizontal run of equal slots can only
 * be hit by at most one - there is no overlap to resolve and so no reason to walk.
 * A miss means "start no drag", the same answer the board gives for the same
 * reason: the tray is wider than its contents on most screens, and the space to
 * the right of the last poster is not a poster.
 *
 * `internal` rather than private so `TierBoardRedesignTest` can pin it against the
 * same constants the tray lays its posters out with. The two drifting apart is not
 * a cosmetic bug: the drag picks up the poster next to the one under the finger.
 */
internal fun trayItemAt(
    count: Int,
    pointerX: Float,
    pointerY: Float,
    tileWidthPx: Float,
    tileHeightPx: Float,
    gapPx: Float,
    paddingPx: Float
): Int? {
    if (pointerY < 0f || pointerY > tileHeightPx) return null
    val index = ((pointerX - paddingPx) / (tileWidthPx + gapPx)).toInt()
    if (index < 0 || index >= count) return null
    val left = paddingPx + index * (tileWidthPx + gapPx)
    return if (pointerX >= left && pointerX <= left + tileWidthPx) index else null
}

/** What the tray header's trailing slot shows, in priority order. */
internal enum class TierTrayHeaderAction {
    /** Collapsed: the chevron alone, nothing to read. */
    COLLAPSED,
    /** Open and editable: the browse pill. */
    BROWSE,
    /** Open and locked: the tray is a shelf to look at, not to take from. */
    VIEW_ONLY
}

/**
 * The header slot for a tray state: collapse hides the command (the chevron is
 * the command then), an open locked tray says so, an open editable one offers
 * the browse pill.
 */
internal fun trayHeaderAction(enabled: Boolean, collapsed: Boolean): TierTrayHeaderAction =
    when {
        collapsed -> TierTrayHeaderAction.COLLAPSED
        enabled -> TierTrayHeaderAction.BROWSE
        else -> TierTrayHeaderAction.VIEW_ONLY
    }

/**
 * Edge auto-scroll while a poster is dragged: hold it near a tray end and the
 * row travels under it, paced by the frame clock.
 *
 * The strength is the dragged poster's distance into a 56dp edge band, and the
 * step is [tierAutoScrollDeltaPx]'s rate * strength * frame time - the same
 * figure the board's own auto-scroll uses, so both surfaces travel at the
 * speed a finger expects. Running off `drag.mediaId` means the loop exists
 * only while a drag is alive, and the reads go through lambdas because the
 * pointer position is motion state: reading it in composition would set up a
 * layout-reading loop the draw-phase discipline exists to avoid.
 */
@Composable
private fun TierTrayEdgeAutoScroll(
    mediaId: Int?,
    windowX: () -> Float,
    windowY: () -> Float,
    trayLeft: () -> Float,
    trayTop: () -> Float,
    trayBottom: () -> Float,
    trayWidthPx: () -> Float,
    listState: LazyListState,
    density: Float
) {
    val edgeBandPx = remember(density) { 56.dp.value * density }
    LaunchedEffect(mediaId) {
        if (mediaId == null) return@LaunchedEffect
        val maxStepPx = TIER_DRAG_MAX_SCROLL_DP * density
        var lastFrameNanos = 0L
        while (isActive) {
            val frameNanos = withFrameNanos { it }
            // Nanoseconds, as `tierAutoScrollDeltaPx` takes them: converting to
            // milliseconds here was a type error CI caught and the local syntax
            // scan could not (it has no classpath to type-check against).
            val elapsedNanos = if (lastFrameNanos == 0L) {
                0L
            } else {
                frameNanos - lastFrameNanos
            }
            lastFrameNanos = frameNanos
            val widthPx = trayWidthPx()
            val y = windowY()
            // Only while the finger is inside the tray vertically: once the poster
            // is carried up over the board the horizontal shelf should not keep
            // sliding under it.
            val withinTray = y >= trayTop() && y <= trayBottom()
            if (withinTray && widthPx > 0f && edgeBandPx > 0f) {
                val left = trayLeft()
                val x = windowX()
                // Signed: the left band scrolls back towards the start, the
                // right band forward. Both bands used to return the same positive
                // strength, so holding a poster at the left edge scrolled the
                // shelf away from the content the finger was asking for.
                val strength = when {
                    x < left + edgeBandPx ->
                        -((left + edgeBandPx - x) / edgeBandPx).coerceIn(0f, 1f)
                    x > left + widthPx - edgeBandPx ->
                        ((x - (left + widthPx - edgeBandPx)) / edgeBandPx).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (strength != 0f) {
                    val delta = tierAutoScrollDeltaPx(strength, maxStepPx, elapsedNanos)
                    // Raw delta rather than `scroll { scrollBy(...) }`: launching a
                    // scroll coroutine per frame queued behind the previous one and
                    // kept scrolling after the finger stopped. `dispatchRawDelta`
                    // applies immediately and stops when the caller stops asking.
                    if (delta != 0f) listState.dispatchRawDelta(delta)
                }
            }
        }
    }
}

/** One unranked poster in the tray. */
@Composable
private fun TierTrayTile(
    candidate: TierCandidate,
    enabled: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val placeholder = rememberVectorPainter(AppVectorIcons.List)
    val coverRequest = rememberTierCoverRequest(
        coverUrl = candidate.coverUrl,
        widthDp = TIER_TRAY_ITEM_WIDTH.value,
        heightDp = TIER_TRAY_ITEM_HEIGHT.value
    )
    val shape = remember {
        RoundedCornerShape(tierTileCornerRadius(TIER_TRAY_ITEM_WIDTH.value).dp)
    }

    Column(
        modifier = modifier
            .width(TIER_TRAY_ITEM_WIDTH)
            // One interaction source, shared with the clickable below it. Sharing
            // is what cancels the press spring the moment the gesture becomes a
            // drag instead of leaving the tile squashed under a finger that has
            // already picked it up. Neither is installed while the board is
            // locked - the shelf is being looked at, not ranked from.
            .then(
                if (enabled) {
                    Modifier
                        .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
                        .clickable(interactionSource = interactionSource, onClick = onTap)
                } else {
                    Modifier
                }
            )
            .testTag("tier_tray_tile")
    ) {
        AsyncImage(
            model = coverRequest,
            contentDescription = candidate.title,
            modifier = Modifier
                .width(TIER_TRAY_ITEM_WIDTH)
                .height(TIER_TRAY_ITEM_HEIGHT)
                .clip(shape)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentScale = ContentScale.Crop,
            placeholder = placeholder,
            error = placeholder,
            fallback = placeholder
        )
    }
}

/**
 * The poster being dragged out of the tray, drawn over everything else.
 *
 * A sibling of the board rather than a child of the tray: the tray's `Surface`
 * clips its content, so a ghost drawn inside it would vanish the instant it left
 * the tray - which is the whole gesture.
 *
 * No caption and no score badge, matching the board's own ghost: this is a shape
 * being carried across a screen, not a card somebody is reading, and a caption
 * under a moving poster is unreadable at every speed it moves at.
 */
@Composable
internal fun TierTrayGhost(candidate: TierCandidate, modifier: Modifier = Modifier) {
    val placeholder = rememberVectorPainter(AppVectorIcons.List)
    val coverRequest = rememberTierCoverRequest(
        coverUrl = candidate.coverUrl,
        widthDp = TIER_TRAY_ITEM_WIDTH.value,
        heightDp = TIER_TRAY_ITEM_HEIGHT.value
    )
    val shape = remember {
        RoundedCornerShape(tierTileCornerRadius(TIER_TRAY_ITEM_WIDTH.value).dp)
    }
    // The board's ghost pops as it is lifted; this one used to be born at its
    // final scale, so the same gesture produced a tile that grew under the finger
    // on the board and a tray poster that merely appeared. One motion, both
    // places: an `Animatable` to grow from 1, read in the draw phase.
    val lift = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        lift.animateTo(1.12f, ExpressiveMotion.BouncySpatial)
    }

    Box(
        modifier = modifier
            .width(TIER_TRAY_ITEM_WIDTH)
            .height(TIER_TRAY_ITEM_HEIGHT)
            // Transformed in the draw phase, so the lift costs a repaint rather
            // than a recomposition - the rule AGENTS.md section 3 asks for.
            .graphicsLayer {
                scaleX = lift.value
                scaleY = lift.value
                // Pixels, not dp: `shadowElevation` is a raw px value, so the bare
                // 16 drew 16px - 5.8dp on a 2.75x device and 8dp on a 2x one, a
                // different shadow on every phone. The board ghost used 18f for the
                // same reason and had the same drift.
                shadowElevation = 8.dp.toPx()
                this.shape = shape
            }
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .testTag("tier_tray_ghost")
    ) {
        AsyncImage(
            model = coverRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            placeholder = placeholder,
            error = placeholder,
            fallback = placeholder
        )
    }
}
