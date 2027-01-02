package com.anisequel.ui.screens.tier

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierItemBox
import com.anisequel.domain.tier.TierLayoutOptions
import com.anisequel.domain.tier.TierRowBox
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Pure, testable helpers.
//
// Everything the board decides that is not "draw a thing" lives here, in
// functions `TierScreenLogicTest` can call without a device. Each one records
// the failure it prevents.
//
// This file exists because the tier list screen had grown past 1,500 lines in
// one file: the drag maths, the geometry, and the screen chrome have different
// reasons to change and were being reviewed as one thing. The *package* is
// unchanged, so the tests still reach these by name.
// ---------------------------------------------------------------------------

/**
 * The tier row's fill, from the packed `0xAARRGGBB` long the domain stores.
 *
 * The conversion is written out rather than left to a constructor because
 * Compose offers several and they do not agree about what a `Long` holds:
 *
 *  - `Color(Int)` expects `0x00AARRGGBB` and shifts it into place itself, so
 *    handed `0xFFE5484D` it produces a *transparent* colour rather than an
 *    error. Six rows quietly rendering as nothing is the failure this stops.
 *  - `Color(Long)` masks to 32 bits first, which is what makes a value that has
 *    come back from DataStore as a negative `Long` (any colour whose top byte has
 *    the sign bit set) still work.
 *
 * The value class's primary constructor takes a `ULong` already in Compose's own
 * `0xAARRGGBB` layout - exactly the layout the domain uses - so all that is left
 * to do is mask off anything above the alpha byte and shift the 32-bit ARGB up to
 * where the value class keeps it. Masking rather than trusting the input is what
 * turns `0xFFFFFFFFFFFFFFFF` - which `TierListSvg.Palette` really does hold, for
 * white - into white rather than an out-of-range colour.
 */
internal fun tierRowColor(colorArgb: Long): Color =
    Color((colorArgb.toULong() and 0xFFFFFFFFUL) shl 32)

/**
 * Below this the captions stop being readable; above it a row holds one tile.
 *
 * The floor used to be 0.75, which made "whole list at a glance" impossible: a
 * 300-title board was still dozens of screens tall. It is 0.35 now - roughly
 * eleven tiles across a 360dp phone - and [TIER_CAPTION_MIN_ZOOM] is the
 * separate decision about when captions stop being drawn. The two are not the
 * same number on purpose: the board is still useful as a wall of covers well
 * below the size at which a caption can be read.
 */
internal const val TIER_MIN_ZOOM = 0.35f
internal const val TIER_MAX_ZOOM = 2.0f

/**
 * At or above this, tiles are big enough to carry a caption or a score badge.
 *
 * Below it the tile is under ~44dp wide, and the unscaled 11sp caption - which
 * does not shrink with the board because text has its own minimum legible size -
 * would either spill outside the tile or be clipped by the caption band. The
 * band is removed at the same threshold in `TierBoard`, so the rows close up
 * instead of leaving an empty strip under every cover.
 */
internal const val TIER_CAPTION_MIN_ZOOM = 0.6f

/**
 * One press of the board's zoom buttons.
 *
 * A fifth rather than a quarter: the range grew from 1.25 wide (0.75-2) to 1.65
 * (0.35-2), so a quarter would make the smallest steps coarser just as the range
 * made them more useful. Five presses cross from 100% to the floor, and a pinch
 * still gives every value in between.
 */
internal const val TIER_ZOOM_STEP = 0.2f

/**
 * Constrains a pinch to the range the board can actually render at.
 *
 * NaN is not hypothetical: a pinch's zoom factor is a ratio of the distance
 * between two pointers to the distance they started at, and two pointers that
 * momentarily coincide divide by zero. `coerceIn` is built on `<` and `>`
 * comparisons, both false for NaN, so it hands NaN straight back - and every
 * `offset()` downstream of a NaN scale produces a layout that never draws.
 * Swallowing it here means one bad frame of gesture maths cannot take the
 * screen with it.
 */
internal fun clampTierZoom(value: Float): Float =
    if (value.isNaN()) TIER_MIN_ZOOM else value.coerceIn(TIER_MIN_ZOOM, TIER_MAX_ZOOM)

/**
 * How far to scroll so the board point under [focalY] stays there across a zoom.
 *
 * The board is laid out at `screenWidth / zoom` and then each box is placed at
 * `y * zoom`, with the board's own top at [boardTop]. A point `d` below that top
 * is at `d * newZoom / oldZoom` after the zoom, so to cancel the difference the
 * scroll offset has to grow by `d * (newZoom / oldZoom - 1)`. Positive means
 * scrolling down (the content moves up): zooming in pushes a point below the top
 * downward and the viewport has to follow it.
 *
 * Returns zero for unusable inputs - an unmeasured board, a non-positive zoom or a
 * non-finite focal point - because a NaN delta fed to `dispatchRawDelta` would
 * poison the scroll offset for the rest of the visit. A focal point above the
 * board is pinned to the board's top rather than scrolling it the other way.
 */
internal fun tierZoomAnchorScrollDelta(
    focalY: Float,
    boardTop: Float,
    oldZoom: Float,
    newZoom: Float
): Float {
    if (!focalY.isFinite() || !boardTop.isFinite()) return 0f
    if (!oldZoom.isFinite() || !newZoom.isFinite()) return 0f
    if (oldZoom <= 0f || newZoom <= 0f) return 0f
    val focalInBoard = (focalY - boardTop).coerceAtLeast(0f)
    return focalInBoard * (newZoom / oldZoom - 1f)
}

/**
 * The width in pixels a board poster is decoded at, for a tile drawn [drawnPx] wide.
 *
 * ## Why the decode size is not the drawn size
 *
 * `AsyncImage` asks Coil for exactly the constraints it is laid out at, so every
 * frame of a pinch was a new size and therefore a new request. Each request
 * cancelled the one before it, and `AsyncImagePainter` keeps the last successful
 * bitmap while the next one loads - so for the whole of a pinch the cover on screen
 * was the one decoded at the *previous* size, drawn stretched. Pinching in from the
 * 35% overview therefore looked like a wall of blurred covers that sharpened only
 * after the fingers stopped.
 *
 * Rounding the request up to a geometric ladder fixes both halves of that:
 *
 *  - the size is constant between rungs, so a pinch across 35%-200% is about five
 *    requests instead of one per frame, and the ones in between are not cancelled;
 *  - the decoded bitmap is always at least as large as the tile it is drawn into,
 *    so a settled zoom never shows an upscaled cover.
 *
 * The rungs are 1.4x apart, so the waste is at most 40% more pixels than the tile
 * needs - and at the overview zoom, where forty covers are on screen at once, that
 * 40% is 40% of a thumbnail rather than of a poster.
 */
internal fun tierCoverDecodePx(drawnPx: Int): Int {
    val drawn = drawnPx.coerceAtLeast(1)
    var rung = MIN_COVER_DECODE_PX
    while (rung < drawn) {
        rung = (rung * COVER_DECODE_STEP).roundToInt()
    }
    return rung
}

/** The smallest rung: below this a poster is a thumbnail whatever is asked for. */
private const val MIN_COVER_DECODE_PX = 64

/** How much wider each rung is than the one below it. */
private const val COVER_DECODE_STEP = 1.4f

/**
 * How far outside a row a drop still counts as "on" that row.
 *
 * Measured from the row's *edge*, not its centre. Rows are ~128dp tall, so a
 * centre-referenced slop would have to be enormous to bridge an 8dp gap - large
 * enough that it would also swallow the empty canvas above the first row and turn
 * a drop on the heading into a placement.
 */
internal const val TIER_DROP_SNAP_SLOP = 16f

/**
 * On-screen geometry.
 *
 * The exporter's defaults (72-unit tiles, a 24-unit frame, a 480-unit floor) are
 * sized for a 1080-unit export canvas, not for a phone: at `itemWidth = 72` a
 * 360dp screen fits three tiles and the captions are unreadable. `headerHeight`
 * is 0 because this screen draws the heading itself, above the board; leaving the
 * layout's own header band set would reserve a band of space for a heading that
 * is not inside it.
 */
internal val ScreenTierOptions = TierLayoutOptions(
    width = 360f,
    labelGutter = 56f,
    padding = 12f,
    // 72dp rather than 64dp: at 64 the caption under a cover was two lines of
    // 11sp in a 32dp band, which is the size at which a title stops being
    // readable on a phone and starts being a texture. Three tiles still fit a
    // 360dp screen, and the row keeps the same shape at 411dp.
    itemWidth = 72f,
    itemGap = 8f,
    rowGap = 10f,
    captionHeight = 34f,
    headerHeight = 0f,
    // Tall enough for the label and its count. An empty row is a drop target,
    // so it has to read as a row rather than as a hairline between two others.
    minRowHeight = 64f,
    minCanvasHeight = 200f
)

/**
 * Where a drop lands: which tier, and which tile the dragged one goes above.
 *
 * Two fields rather than one because they are two answers. The tier is the row
 * under the finger; [beforeMediaId] is the *position inside it*, which is the
 * difference between "put it in S" - which used to send the tile to wherever its
 * media id happened to sit in the map - and "put it here, between these two".
 *
 * A null [tierId] is not an error, it is the instruction to take the title out of
 * the list. A null [beforeMediaId] with a tier means the end of that row.
 */
internal data class TierDrop(val tierId: String?, val beforeMediaId: Int?) {
    val clears: Boolean get() = tierId == null
}

/**
 * Which tier a drag released at ([x], [y]) belongs to, or null for "no tier".
 *
 * Null is not an error case, it is the *instruction*: the ViewModel's `moveTo`
 * takes a nullable tier id and files nothing when given one, so a release over
 * the heading or past the bottom of the board un-files the title. That is the
 * only way to empty a row by hand - deleting the row would delete the tier.
 *
 * The two-step resolution exists because the two ways of missing a row are not
 * the same mistake. Landing in the 8dp *gap* between two rows is a near miss with
 * one obvious answer, and refusing it would make dropping feel broken, so the gap
 * snaps to whichever edge is nearer. Landing on the heading, or a hundred dp
 * below the last row, is a deliberate miss: those coordinates are nowhere near
 * any row, and quietly picking the closest one would file a title under a
 * judgement the person never made - which is the exact thing this whole feature
 * refuses to do anywhere else.
 */
internal fun tierDropTarget(
    rows: List<TierRowBox>,
    x: Float,
    y: Float,
    snapSlop: Float = TIER_DROP_SNAP_SLOP
): String? {
    if (rows.isEmpty()) return null

    rows.firstOrNull { row -> x >= row.x && x <= row.right && y >= row.y && y <= row.bottom }
        ?.let { return it.tierId }

    val nearest = rows.minByOrNull { row -> edgeDistance(y, row) } ?: return null
    val closeEnough = edgeDistance(y, nearest) <= snapSlop
    val horizontallyInside = x >= nearest.x && x <= nearest.right
    return if (closeEnough && horizontallyInside) nearest.tierId else null
}

/** How far [y] is from the nearest edge of [row]; zero when it is inside. */
private fun edgeDistance(y: Float, row: TierRowBox): Float = when {
    y < row.y -> row.y - y
    y > row.bottom -> y - row.bottom
    else -> 0f
}

/**
 * The full drop: the row under the finger, and the tile the dragged one lands above.
 *
 * [skipMediaId] is the tile being dragged, and it is excluded from the anchor
 * candidates for a reason that shows up as a bug rather than a glitch: while the
 * finger is still over the tile's own slot, that slot is the tile whose centre is
 * nearest the pointer, so it would be named as the anchor, and the drop would
 * reorder the row under a finger that never moved.
 *
 * The anchor is chosen within the *line* the finger is on, so a two-line row can
 * be dropped into the middle of its second line rather than only at its ends. A
 * finger over the blank space to the right of a line names the first tile of the
 * next line, which is what "after this line" means when the only thing a placement
 * can say is "before that one".
 */
internal fun tierDropPlacement(
    rows: List<TierRowBox>,
    items: List<TierItemBox>,
    x: Float,
    y: Float,
    skipMediaId: Int? = null,
    snapSlop: Float = TIER_DROP_SNAP_SLOP
): TierDrop {
    val tierId = tierDropTarget(rows, x, y, snapSlop) ?: return TierDrop(null, null)
    val row = rows.firstOrNull { it.tierId == tierId } ?: return TierDrop(tierId, null)
    val inRow = items.filter { item ->
        item.mediaId != skipMediaId && item.y >= row.y && item.bottom <= row.bottom
    }
    if (inRow.isEmpty()) return TierDrop(tierId, null)

    val line = inRow.filter { y >= it.y && y <= it.bottom }
    if (line.isEmpty()) {
        // In the gap between two lines, or below the last one: the first tile of
        // the next line is the honest answer, and null - the end of the row -
        // when there is no next line.
        return TierDrop(tierId, inRow.firstOrNull { it.y > y }?.mediaId)
    }
    val nextLine = inRow.firstOrNull { it.y > line.last().y }?.mediaId
    val before = line.firstOrNull { x < (it.x + it.right) / 2f }?.mediaId ?: nextLine
    return TierDrop(tierId, before)
}

/** The width of the "it lands here" caret, in layout units. */
internal const val TIER_CARET_WIDTH = 3f

/** Where the caret that shows the landing position is drawn. */
internal data class TierCaret(val x: Float, val y: Float, val height: Float)

/**
 * The caret for a drop, or null when there is nothing to point at.
 *
 * A drop that clears the list has no position, and drawing a caret for it would
 * promise a slot the release is not going to use - the hint says "take it out of
 * the list" instead. An empty row needs a caret of its own, because "the first
 * poster in this row" has no tile to sit beside: it goes just inside the label
 * gutter, which is where the first tile will appear.
 */
internal fun tierDropCaret(
    drop: TierDrop,
    rows: List<TierRowBox>,
    items: List<TierItemBox>,
    options: TierLayoutOptions,
    skipMediaId: Int? = null
): TierCaret? {
    val tierId = drop.tierId ?: return null
    val row = rows.firstOrNull { it.tierId == tierId } ?: return null
    // The dragged tile is excluded here for the same reason [tierDropPlacement]
    // excludes it, and it used not to be - so the two disagreed about which tiles
    // existed mid-drag. Drag the *last* poster of a row to "the end of that row"
    // and the placement correctly answered `TierDrop(tier, null)`, while the caret
    // fell through to its `anchor == null` branch and used `inRow.last()` - the
    // dragged tile. The "it lands here" mark was then drawn at the ghost's own edge,
    // which is the one case where the indicator for "at the end" disappears.
    val inRow = items.filter {
        it.mediaId != skipMediaId && it.y >= row.y && it.bottom <= row.bottom
    }
    if (inRow.isEmpty()) {
        return TierCaret(x = row.x + options.labelGutter, y = row.y, height = row.height)
    }

    val anchor = drop.beforeMediaId?.let { wanted -> inRow.firstOrNull { it.mediaId == wanted } }
    return if (anchor != null) {
        TierCaret(
            x = anchor.x - options.itemGap / 2f,
            y = anchor.y,
            height = anchor.height
        )
    } else {
        val last = inRow.last()
        TierCaret(
            x = last.right + options.itemGap / 2f,
            y = last.y,
            height = last.height
        )
    }
}

/**
 * The item under a press, or null for "not a poster".
 *
 * Scans in layout order and keeps the *last* hit, so a press on the seam between
 * two rows takes the lower one - which is what the finger was over, and the order
 * the tiles are stacked in.
 */
internal fun tierItemAt(items: List<TierItemBox>, x: Float, y: Float): Int? =
    items.lastOrNull {
        x >= it.x && x <= it.right && y >= it.y && y <= it.bottom
    }?.mediaId

/**
 * The tiles the board draws, given the one currently lifted under a finger.
 *
 * The dragged tile is drawn as a ghost that follows the pointer, not in the place
 * it started, so it must not be emitted as a child of the layout. Leaving it in
 * its old slot would draw a second copy underneath the ghost - the release would
 * then read as landing on a tile that never moved.
 *
 * A named function rather than an inline `filterNot` because **both** the content
 * lambda and the slot list have to apply the exact same rule. The measure policy
 * asserts the two stayed in step, so applying the skip to one and not the other is
 * not a cosmetic glitch: it is an exception that takes the screen down. It was
 * precisely that - the skip lived only in the content lambda, so the first
 * long-press threw `TierGeometry emitted N children for N+1 slots` and killed the
 * tier list the moment a drag began.
 */
internal fun visibleTierItems(
    items: List<TierItemBox>,
    skipMediaId: Int?
): List<TierItemBox> =
    if (skipMediaId == null) items else items.filterNot { it.mediaId == skipMediaId }

// ---------------------------------------------------------------------------
// Only the slab of the board near the viewport is composed
// ---------------------------------------------------------------------------

/**
 * A horizontal slab of the board, in the layout's own dp units.
 *
 * A range rather than a list of visible ids: the layout is absolute and every
 * tile's box is known, so "is this poster within this band" is two comparisons
 * and needs no bookkeeping that could go stale against an edit.
 */
internal data class TierDrawWindow(val top: Float, val bottom: Float) {
    /** Whether a box spanning [top]..[bottom] intersects this slab. */
    fun intersects(top: Float, bottom: Float): Boolean =
        bottom >= this.top && top <= this.bottom
}

/**
 * How coarsely the window is quantised, in layout dp.
 *
 * The window has to change as the board scrolls, but it must not change on every
 * frame of a fling: writing the window invalidates the board's content, and a
 * window that followed the scroll pixel for pixel would put a recomposition on
 * every frame of the one gesture this optimisation exists to make smooth. Rounded
 * up and down to this grid, the window changes once per ~640dp of travel, which is
 * a few rows rather than a few frames.
 */
internal const val TIER_DRAW_BUCKET_DP = 640f

/**
 * How far past the visible band a tile is still composed, in layout dp.
 *
 * Slack at both ends so a row that is half on screen is already built when it
 * finishes arriving, and so Coil starts the cover before the poster is needed
 * rather than the moment it appears. Roughly three rows above and below.
 */
internal const val TIER_DRAW_BUFFER_DP = 384f

/**
 * The band the board composes before its viewport has been measured.
 *
 * The board is entered at the top of the list (its scroll state is not restored),
 * and this covers about a phone screen and a half at 100%, or a screen at the 35%
 * overview. It is a seed, not a limit: the first measured frame replaces it before
 * the reader can have moved anywhere.
 */
internal const val TIER_DRAW_SEED_DP = 2400f

/**
 * The slab of a board worth composing at the current scroll position, or null when
 * the measurements are not usable and the caller should draw everything.
 *
 * ## Why the board needs this at all
 *
 * The rows live in a plain `Layout`, not a lazy list: the geometry has to be the
 * same arrangement the SVG exporter reads, and a lazy row could not agree with it
 * about where the fourth poster of a wrapped row begins. The price was that every
 * poster existed as a composed node - a three-hundred-title board built three
 * hundred `AsyncImage`s and asked Coil for three hundred covers, for a screen that
 * shows at most about forty. A title-ranked board is usually a few hundred titles,
 * so this was the feature's largest cost and it was paid before the first frame
 * settled.
 *
 * Positions are not affected: the layout still places the whole arrangement and
 * still reports its full height, so scrollbars, drop hit-testing and the export are
 * unchanged. Only the children that are nowhere near the viewport are not built.
 *
 * [zoom] divides the layout's width rather than scaling a finished canvas, so the
 * visible band in layout units is the viewport in layout units divided by the
 * zoomed pixel scale - zooming out widens the window, which is why the overview
 * still shows the wall of covers it promises.
 */
internal fun tierDrawWindow(
    boardTopPx: Float,
    viewportTopPx: Float,
    viewportBottomPx: Float,
    boardHeightDp: Float,
    density: Float,
    zoom: Float
): TierDrawWindow? {
    if (boardHeightDp <= 0f || density <= 0f || zoom <= 0f) return null
    if (!viewportBottomPx.isFinite() || viewportBottomPx <= viewportTopPx) return null

    val scale = density * zoom
    val top = (viewportTopPx - boardTopPx) / scale
    val bottom = (viewportBottomPx - boardTopPx) / scale

    // The board is entirely above or below the viewport. An inverted band is the
    // empty window: no tile box has a negative top, so nothing intersects it.
    // Returning null here would mean "not measured yet" and compose the whole
    // board, which is the cost being removed.
    if (bottom < 0f || top > boardHeightDp) return TierDrawWindow(0f, -1f)

    val from = (floor(top / TIER_DRAW_BUCKET_DP) * TIER_DRAW_BUCKET_DP - TIER_DRAW_BUFFER_DP)
        .coerceIn(0f, boardHeightDp)
    val to = (ceil(bottom / TIER_DRAW_BUCKET_DP) * TIER_DRAW_BUCKET_DP + TIER_DRAW_BUFFER_DP)
        .coerceIn(0f, boardHeightDp)
    return TierDrawWindow(from, to)
}

// ---------------------------------------------------------------------------
// Dragging near the edge of the screen
// ---------------------------------------------------------------------------

/**
 * How close to the top or bottom of the visible area a drag starts scrolling.
 *
 * A board is taller than the screen the moment somebody ranks fifty titles, which
 * is the whole point of ranking them, and the row they want is usually not the row
 * they picked the tile up from. Without this, reaching it means letting go,
 * scrolling, and picking the tile up again - and the tile is then filed by a drag
 * that started from the wrong row, which is how a list ends up subtly wrong rather
 * than obviously unfinished.
 */
internal const val TIER_DRAG_EDGE_DP = 72f

/** The fastest auto-scroll, in dp per frame, reached at the very edge. */
internal const val TIER_DRAG_MAX_SCROLL_DP = 9f

/**
 * How fast to scroll while a drag is held near an edge, signed: negative up.
 *
 * A *strength* rather than a distance, so the caller owns the frame rate and a
 * device at 120Hz scrolls at the same speed as one at 60Hz instead of twice as
 * fast. Zero in the middle of the screen and past the far edge band, and clamped to
 * full speed when the finger is dragged outside the visible area entirely - which
 * happens constantly, because a finger near the edge is usually over the app bar or
 * the navigation bar.
 */
internal fun tierDragScrollStrength(
    pointerY: Float,
    viewportTop: Float,
    viewportBottom: Float,
    edge: Float,
    /**
     * Where the board stops being visible - above the unranked tray, when it is
     * out. The band hugs this line instead of the viewport's own bottom, and a
     * finger over the tray scrolls nothing: those rows are already behind chrome,
     * and carrying a poster over the shelf is the gesture for leaving it there.
     */
    bottomLimit: Float = viewportBottom
): Float {
    if (edge <= 0f || viewportBottom <= viewportTop) return 0f
    val bottom = bottomLimit.coerceAtMost(viewportBottom)
    if (bottom < viewportBottom && pointerY > bottom) return 0f
    val fromTop = pointerY - viewportTop
    val fromBottom = bottom - pointerY
    return when {
        fromTop < edge -> -((edge - fromTop) / edge).coerceIn(0f, 1f)
        fromBottom < edge -> ((edge - fromBottom) / edge).coerceIn(0f, 1f)
        else -> 0f
    }
}

/**
 * Where the visible part of the screen is, and where the board sits inside it.
 *
 * Both halves are needed and neither can be derived from the other: the board
 * scrolls, the finger does not. A pointer's position *in the window* is what the
 * auto-scroll edge test is about, and it is `boardTop + the drag's own offset` -
 * so a board that has scrolled up by a hundred dp has moved the pointer a hundred
 * dp down the board without the finger moving at all.
 *
 * A plain holder of mutable state rather than three `rememberSaveable` values in
 * the screen, because these are read once per frame by a coroutine that must see
 * the *current* value and never re-subscribe to it.
 */
@Stable
internal class TierBoardViewport {
    /** Window-space top of the scrolling viewport, in px. */
    var viewportTop by mutableFloatStateOf(0f)
    var viewportHeight by mutableFloatStateOf(0f)

    /**
     * Window-space left of the viewport, in px.
     *
     * Published beside [viewportTop] because both are read by the same thing - the
     * tray's ghost, which is positioned relative to the viewport's own origin - and
     * reading one without the other would put the poster under the finger on a
     * screen with a display cutout along one edge.
     */
    var viewportLeft by mutableFloatStateOf(0f)

    /** Window-space top of the board, in px. Moves as the board scrolls. */
    var boardTop by mutableFloatStateOf(0f)

    /** Window-space left of the board, in px. Needed for the same reason as [boardTop]. */
    var boardLeft by mutableFloatStateOf(0f)

    /** Window-space width of the board, in px. Pairs with [boardLeft] as a span. */
    var boardWidth by mutableFloatStateOf(0f)

    /**
     * Window-space height of the strip along the bottom of the viewport that
     * floating chrome covers - the unranked tray while it is on screen.
     *
     * The board scrolls *behind* the tray, so rows in this strip are drawn but
     * cannot be seen. A release over them used to be resolved like any other
     * drop: the title vanished into a tier hidden under the shelf, or - for a
     * tray poster put back where it came from - looked like nothing happened
     * because the tile was filed into a row nobody could see. Both drop paths
     * and the bottom auto-scroll band stop at this line instead.
     */
    var bottomOcclusionPx by mutableFloatStateOf(0f)

    /** Window-space bottom of the part of the board a drop can honestly name. */
    val visibleBottom: Float get() = viewportBottom - bottomOcclusionPx

    /**
     * Answers "what would a release at this *window* position file into?".
     *
     * Published by the board rather than recomputed by the tray because the board
     * is the only thing that knows the answer: the drop comes from
     * `layoutTierList` in layout dp, then gets scaled by the zoom and offset by
     * wherever the board has been scrolled to, and a tray that worked it out for
     * itself would be holding a second opinion about the same geometry - which is
     * exactly the class of bug the shared layout exists to prevent. It used to be
     * a list of row bands, and that second opinion could name a row but not a
     * *seam*: a tray drop always appended to the end of the row it landed on,
     * while the board's own drag could place between two posters.
     *
     * Null until the board has composed, so a drop in that first frame resolves to
     * no tier and un-files rather than filing under a guess.
     */
    // Snapshot state rather than a plain var: the tray's drop preview is a
    // `derivedStateOf`, which only re-runs when something it read changes. A
    // resolver swapped by a zoom or a list edit mid-drag now invalidates the
    // preview instead of leaving it pointing through the old layout until the
    // next pointer move.
    var dropResolver by mutableStateOf<((windowX: Float, windowY: Float) -> TierDrop)?>(null)

    val viewportBottom: Float get() = viewportTop + viewportHeight
}

/**
 * The hint pill's text for the row under the finger, or null when nothing is picked up.
 *
 * [fromTray] picks the wording of the no-row case only: a board poster released
 * off every row is being taken out of the list, while a tray poster released off
 * every row is already out and is simply staying where it came from. One string
 * for both told a tray drag it was about to change the ranking when it was not.
 */
internal fun tierDragHint(
    tiers: List<TierDefinition>,
    tierId: String?,
    fromTray: Boolean = false
): String = when {
    tierId != null -> {
        val label = tiers.firstOrNull { it.id == tierId }?.label ?: tierId
        "Release to file under $label"
    }
    fromTray -> "Release to leave it in the pool"
    else -> "Release here to take it out of the list"
}
