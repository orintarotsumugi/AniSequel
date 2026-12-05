package com.anisequel.ui.screens.nextup

import kotlin.math.abs

/** What a completed drag asks the deck to do. */
enum class NextUpSwipe { SAVE, QUEUE, REJECT, NONE }

/**
 * The swipe decision, kept pure so the threshold is testable without a device.
 *
 * Left is Saved for Later, up is Next Queue, right is Not Interested, and down
 * is deliberately a cancel: the card is dragged down to put it back, which is
 * the gesture readers try when they change their mind mid-drag. Treating down as
 * a fourth action would make that reflex destructive.
 *
 * The dominant axis wins. A diagonal drag that travels 80 px right and 120 px up
 * is a queue, not a rejection - comparing each axis against the threshold
 * independently would fire whichever test happened to be written first.
 */
fun nextUpSwipeDecision(
    dx: Float,
    dy: Float,
    thresholdPx: Float
): NextUpSwipe {
    if (thresholdPx <= 0f) return NextUpSwipe.NONE
    val horizontal = abs(dx) > abs(dy)
    return when {
        horizontal && abs(dx) >= thresholdPx ->
            if (dx < 0f) NextUpSwipe.SAVE else NextUpSwipe.REJECT

        !horizontal && -dy >= thresholdPx -> NextUpSwipe.QUEUE
        else -> NextUpSwipe.NONE
    }
}

/** How far a card may lean while dragged, in degrees, at full threshold. */
fun nextUpDragRotation(dx: Float, widthPx: Float): Float {
    if (widthPx <= 0f) return 0f
    return (dx / widthPx * 12f).coerceIn(-12f, 12f)
}

/** 0..1 progress toward an action, used to fade its stamp in. */
fun nextUpSwipeProgress(dx: Float, dy: Float, thresholdPx: Float): Float {
    if (thresholdPx <= 0f) return 0f
    val travel = if (abs(dx) > abs(dy)) {
        abs(dx)
    } else if (dy < 0f) {
        -dy
    } else {
        0f
    }
    return (travel / thresholdPx).coerceIn(0f, 1f)
}
