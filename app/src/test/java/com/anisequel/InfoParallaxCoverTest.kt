package com.anisequel

import com.anisequel.ui.components.detail.info.parallaxCoverScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parallax cover scale, pinned against the geometry that broke it.
 *
 * Both parallax layers scale about their centre and translate down as the page
 * collapses, so the top edge is covered only while half the over-cover excess
 * exceeds the shift. The hero's fixed 1.06 against a 34dp shift on a 430dp box
 * covered 13dp - past roughly 40% collapse a flat strip of the hero's
 * background opened along the top edge. The backdrop's 1.01 on a full-screen
 * box covered a few pixels against a 38dp shift, so the same band opened at
 * the top of the page itself.
 */
class InfoParallaxCoverTest {

    @Test
    fun `at rest the base scale stands`() {
        assertEquals(1.06f, parallaxCoverScale(1.06f, shiftPx = 0f, heightPx = 430f), 0f)
        assertEquals(1.01f, parallaxCoverScale(1.01f, shiftPx = 0f, heightPx = 800f), 0f)
    }

    @Test
    fun `the scale grows until the top over-cover equals the shift`() {
        // Hero at full collapse: 34dp of shift on a 430dp box needs
        // 1 + 2 * 34 / 430, well past the old fixed 1.06.
        val hero = parallaxCoverScale(1.06f, shiftPx = 34f, heightPx = 430f)
        assertEquals(1f + 2f * 34f / 430f, hero, 0.0001f)
        // And the covered amount above the top edge is exactly the shift.
        assertEquals(34f, (hero - 1f) / 2f * 430f, 0.001f)

        // Backdrop at full collapse: 38dp of shift on an 800dp box.
        val backdrop = parallaxCoverScale(1.01f, shiftPx = 38f, heightPx = 800f)
        assertEquals(1f + 2f * 38f / 800f, backdrop, 0.0001f)
        assertEquals(38f, (backdrop - 1f) / 2f * 800f, 0.001f)
    }

    @Test
    fun `a small shift keeps the base scale and its rounding row`() {
        // The base is the floor: one pixel of rounding cover is worth more
        // than the shift needs, and the scale must never shrink below it.
        assertEquals(1.06f, parallaxCoverScale(1.06f, shiftPx = 1f, heightPx = 430f), 0f)
        assertTrue(parallaxCoverScale(1.01f, shiftPx = 4f, heightPx = 800f) >= 1.01f)
    }

    @Test
    fun `an unmeasured box falls back to the base scale`() {
        assertEquals(1.06f, parallaxCoverScale(1.06f, shiftPx = 34f, heightPx = 0f), 0f)
    }
}
