package com.anisequel

import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.ui.screens.tier.TIER_TRAY_ITEM_HEIGHT
import com.anisequel.ui.screens.tier.TIER_TRAY_ITEM_WIDTH
import com.anisequel.ui.screens.tier.tierBoardUnrankedCount
import com.anisequel.ui.screens.tier.trayItemAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Guards the two halves of "pick a poster up out of the unranked shelf": the
 * hit test that decides which tile the finger landed on, and the header count
 * that says how much of the pool is still unranked.
 *
 * The hit test is arithmetic over a scrolled LazyRow, so it is exactly the kind
 * of thing that looks right and is one slot off after the shelf has been
 * flicked sideways. It had no direct test before.
 */
class TierTrayDragTest {

    private val tileWidth = TIER_TRAY_ITEM_WIDTH.value
    private val tileHeight = TIER_TRAY_ITEM_HEIGHT.value
    private val gap = 8f
    private val padding = 12f
    private val stride = tileWidth + gap

    private fun hit(x: Float, y: Float = tileHeight / 2f, count: Int = 3) = trayItemAt(
        count = count,
        pointerX = x,
        pointerY = y,
        tileWidthPx = tileWidth,
        tileHeightPx = tileHeight,
        gapPx = gap,
        paddingPx = padding
    )

    @Test
    fun `the press picks the tile under the finger`() {
        assertEquals(0, hit(padding + 1f))
        assertEquals(1, hit(padding + stride + 1f))
        assertEquals(2, hit(padding + stride * 2 + 1f))
    }

    @Test
    fun `a press in the gap between posters starts no drag`() {
        assertNull(hit(padding + tileWidth + gap / 2f))
    }

    @Test
    fun `a scrolled shelf picks the poster now under the finger`() {
        // `firstVisibleItemScrollOffset` has moved the row left by one stride, so
        // the second poster is now where the first one used to be. Ignoring the
        // scroll used to pick up whichever poster sat at the unscrolled index.
        val scroll = stride
        assertEquals(1, hit(padding + 1f + scroll))
        assertEquals(2, hit(padding + stride + 1f + scroll))
    }

    @Test
    fun `a press outside the posters starts no drag`() {
        assertNull(hit(padding - 1f))
        assertNull(hit(padding + stride * 3))
        assertNull(hit(padding + 1f, y = -1f))
        assertNull(hit(padding + 1f, y = tileHeight + 1f))
    }

    // ---- The header's unranked count --------------------------------------

    @Test
    fun `the header counts unranked titles the filter hides`() {
        val candidates = listOf(
            TierCandidate(1, "One"),
            TierCandidate(2, "Two"),
            TierCandidate(3, "Three")
        )
        val assignment = TierAssignment(linkedMapOf(1 to "s"))

        // Two titles have no tier. The tray may show only one of them under a
        // filter, but the subtitle above it still has to say two.
        assertEquals(2, tierBoardUnrankedCount(candidates, assignment))
    }

    @Test
    fun `a placement the library no longer contains is not an unranked title`() {
        val candidates = listOf(TierCandidate(1, "One"), TierCandidate(2, "Two"))
        val assignment = TierAssignment(linkedMapOf(1 to "s", 99 to "a"))

        // Id 99 is still on the board as a placeholder, but it is not a title in
        // the pool, so it must not inflate "still unranked" either.
        assertEquals(1, tierBoardUnrankedCount(candidates, assignment))
    }
}