package com.anisequel.ui.components.refresh

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Whether a downward drag is far enough to count as a pull-to-refresh
 * request made by the reader, rather than the start of an ordinary scroll.
 *
 * `PullToRefreshBox` never sees this distinction itself - it applies the
 * gesture's own threshold before it would fire. This is a gesture the box
 * is not listening for at all (it is refreshing), so the bar is the intent,
 * not the trigger: a short drag - the kind that starts a list scrolling back
 * up - must not queue anything, and a long one must not be missed.
 */
internal fun isPullIntent(
    downwardDragPx: Float,
    dragThresholdPx: Float
): Boolean = downwardDragPx >= dragThresholdPx

/**
 * Catches a pull made while a refresh is already running.
 *
 * Placed *before* `PullToRefreshBox` in the modifier chain so the
 * un-consumed downward offset every scroll tries first reaches this
 * connection before the box's own does. While refreshing the box's node
 * ignores it (see the container's KDoc), so this reads it and counts one
 * pull off [onPullIntent] once per gesture.
 *
 * It only observes: the offset is deliberately not consumed, so nothing
 * downstream behaves differently and a scroll with no pull intent is a
 * scroll. The once-per-gesture latch resets when the finger lifts (the
 * pre-fling pass), so holding one long pull cannot tick the latch over and
 * over. A pull that starts with the list already scrolled up is a scroll
 * down, not a refresh: every frame of it arrives here as offset the list
 * consumed, and the pull only counts what was left over at its top - which
 * is exactly what the box weighs for a normal pull too.
 */
@Composable
internal fun Modifier.pullWhileRefreshing(
    onPullIntent: () -> Unit
): Modifier {
    val latestOnPull by rememberUpdatedState(onPullIntent)
    val threshold = with(LocalDensity.current) { PULL_INTENT_DP.dp.toPx() }
    val connection = remember(threshold) { PullCatcher(thresholdPx = threshold) { latestOnPull() } }
    return this.nestedScroll(connection)
}

/**
 * Measured in the finger's own pixels, not the list's, because the box's
 * threshold is applied to the *halved* drag distance: a threshold of one
 * box-height is two indicator-heights of finger travel. The pull gesture
 * itself is what the reader is repeating, so the bar is a thumb's travel.
 */
private const val PULL_INTENT_DP = 56f

private class PullCatcher(
    private val thresholdPx: Float,
    private val onPullIntent: () -> Unit
) : NestedScrollConnection {

    private var draggingDown = false
    private var draggedPx = 0f

    /** Once per gesture, after the reader has actually travelled far enough. */
    private var fired = false

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        if (source != NestedScrollSource.UserInput) {
            // Not a finger: a fling, an animation or a relocation. The finger
            // is still down, so the gesture this connection is counting has
            // not ended - resetting here would let a list that started
            // scrolling fling away a pull the reader is still making.
            return Offset.Zero
        }
        if (available.y > 0f) {
            draggingDown = true
        } else if (available.y < 0f) {
            // Pulled back up past where the finger started: no intent.
            draggingDown = false
        }
        draggedPx = if (draggingDown) draggedPx + available.y else 0f
        if (!fired && isPullIntent(draggedPx, thresholdPx)) {
            fired = true
            onPullIntent()
        }
        return Offset.Zero
    }

    /** The finger left the screen: that gesture is over. */
    override suspend fun onPreFling(available: Velocity): Velocity {
        draggingDown = false
        draggedPx = 0f
        fired = false
        return Velocity.Zero
    }
}
