package com.anisequel

import com.anisequel.ui.screens.tier.tierZoomAnchorScrollDelta
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Guards the scroll compensation that keeps a pixel under the fingers or the
 * viewport centre across a zoom change.
 */
class TierZoomAnchorTest {

    @Test
    fun `zooming in scrolls down by the scaled distance below the board top`() {
        val delta = tierZoomAnchorScrollDelta(
            focalY = 300f,
            boardTop = 100f,
            oldZoom = 1f,
            newZoom = 2f
        )

        assertEquals(200f, delta, 0.001f)
    }

    @Test
    fun `zooming out scrolls up by the scaled distance`() {
        val delta = tierZoomAnchorScrollDelta(
            focalY = 500f,
            boardTop = 100f,
            oldZoom = 2f,
            newZoom = 1f
        )

        assertEquals(-200f, delta, 0.001f)
    }

    @Test
    fun `the same zoom needs no scroll`() {
        assertEquals(
            0f,
            tierZoomAnchorScrollDelta(320f, 120f, 1.5f, 1.5f),
            0.001f
        )
    }

    @Test
    fun `a focal point at or above the board top does not scroll`() {
        assertEquals(0f, tierZoomAnchorScrollDelta(100f, 100f, 1f, 2f), 0.001f)
        assertEquals(0f, tierZoomAnchorScrollDelta(40f, 100f, 1f, 2f), 0.001f)
    }

    @Test
    fun `unusable measurements and zoom values return zero`() {
        assertEquals(0f, tierZoomAnchorScrollDelta(Float.NaN, 0f, 1f, 2f), 0.001f)
        assertEquals(0f, tierZoomAnchorScrollDelta(100f, Float.NaN, 1f, 2f), 0.001f)
        assertEquals(0f, tierZoomAnchorScrollDelta(100f, 0f, 0f, 2f), 0.001f)
        assertEquals(0f, tierZoomAnchorScrollDelta(100f, 0f, 1f, Float.POSITIVE_INFINITY), 0.001f)
    }
}
