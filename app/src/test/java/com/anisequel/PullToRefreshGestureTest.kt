package com.anisequel

import com.anisequel.ui.components.refresh.isPullIntent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * When a downward drag counts as a pull-to-refresh the reader meant.
 *
 * ## Why a threshold of the app's own
 *
 * `PullToRefreshBox` ignores every pull while `isRefreshing` is true - its
 * nested-scroll node consumes nothing and never calls back - so the app
 * latches the gesture itself and replays it once the refresh settles. The
 * box would have applied its threshold to that gesture; the latch has to
 * apply one of its own, so the rule is pinned here: set it too low and
 * starting a list scrolling queues a second refresh, too high and the
 * reader who is trying to fix a list that has been stale for an hour is
 * never heard.
 *
 * Measured in the finger's pixels. The box's own bar is 80dp of *half* the
 * drag, so a pull it accepts is 160dp of finger travel; the latch's bar is
 * deliberately much lower than that, because the gesture it is watching is
 * the reader repeating a pull they were told would work, not a fresh pull
 * they may abandon.
 */
class PullToRefreshGestureTest {

    @Test
    fun `a drag shorter than the bar is not a pull`() {
        assertFalse(isPullIntent(downwardDragPx = 12f, dragThresholdPx = 56f))
        assertFalse(isPullIntent(downwardDragPx = 55.9f, dragThresholdPx = 56f))
    }

    @Test
    fun `a drag at or past the bar is a pull`() {
        assertTrue(isPullIntent(downwardDragPx = 56f, dragThresholdPx = 56f))
        assertTrue(isPullIntent(downwardDragPx = 240f, dragThresholdPx = 56f))
    }

    @Test
    fun `an upward drag is never a pull`() {
        assertFalse(
            "a drag back up cancels the one under way, it does not add to it",
            isPullIntent(downwardDragPx = -180f, dragThresholdPx = 56f)
        )
    }
}
