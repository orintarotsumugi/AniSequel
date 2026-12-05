package com.anisequel.nextup

import com.anisequel.ui.screens.nextup.NextUpSwipe
import com.anisequel.ui.screens.nextup.nextUpDragRotation
import com.anisequel.ui.screens.nextup.nextUpSwipeDecision
import com.anisequel.ui.screens.nextup.nextUpSwipeProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class NextUpSwipeTest {

    private val threshold = 100f

    @Test
    fun `left saves, right rejects and up queues`() {
        assertEquals(NextUpSwipe.SAVE, nextUpSwipeDecision(-120f, 0f, threshold))
        assertEquals(NextUpSwipe.REJECT, nextUpSwipeDecision(120f, 0f, threshold))
        assertEquals(NextUpSwipe.QUEUE, nextUpSwipeDecision(0f, -120f, threshold))
    }

    @Test
    fun `down is a cancel, not a fourth destructive action`() {
        assertEquals(
            NextUpSwipe.NONE,
            nextUpSwipeDecision(0f, 400f, threshold)
        )
    }

    @Test
    fun `below the threshold nothing happens`() {
        assertEquals(NextUpSwipe.NONE, nextUpSwipeDecision(70f, 70f, threshold))
    }

    @Test
    fun `the dominant axis wins on a diagonal drag`() {
        assertEquals(
            "80 right and 120 up is a queue, even though right is also past half",
            NextUpSwipe.QUEUE,
            nextUpSwipeDecision(80f, -120f, threshold)
        )
        assertEquals(
            NextUpSwipe.REJECT,
            nextUpSwipeDecision(150f, -90f, threshold)
        )
    }

    @Test
    fun `a non-positive threshold is inert rather than matching everything`() {
        assertEquals(NextUpSwipe.NONE, nextUpSwipeDecision(1000f, 0f, 0f))
        assertEquals(0f, nextUpDragRotation(100f, 0f))
    }

    @Test
    fun `rotation is proportional and clamped`() {
        assertEquals(6f, nextUpDragRotation(50f, 100f))
        assertEquals(12f, nextUpDragRotation(1000f, 100f))
        assertEquals(-12f, nextUpDragRotation(-1000f, 100f))
    }

    @Test
    fun `progress reaches one at the threshold and stays bounded`() {
        assertEquals(0f, nextUpSwipeProgress(0f, 0f, threshold))
        assertEquals(0.5f, nextUpSwipeProgress(-50f, 0f, threshold))
        assertEquals(1f, nextUpSwipeProgress(-500f, 0f, threshold))
    }
}
