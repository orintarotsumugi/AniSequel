package com.anisequel

import com.anisequel.domain.color.Hct
import com.anisequel.domain.color.NeutralCorrection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page's neutral correction.
 *
 * It used to be an sRGB blend toward the standing scheme, which is why the hue
 * assertion below matters: a correction that keeps the cover's tone but not its
 * hue is the bug the HCT version removes. Fourteen percent of the chroma is the
 * one number carried over from the old blend, so it is pinned here rather than
 * left to the constant.
 */
class NeutralCorrectionTest {

    private val warmCoverNeutral = 0xFF8A6A5E.toInt()

    @Test
    fun `the correction keeps the cover's tone and hue`() {
        val before = Hct.fromInt(warmCoverNeutral)
        val after = Hct.fromInt(NeutralCorrection.corrected(warmCoverNeutral))

        assertEquals("tone is contrast; it may not move", before.tone, after.tone, 1.0)
        assertEquals("a warm page has to stay warm", before.hue, after.hue, 2.0)
    }

    @Test
    fun `it removes fourteen percent of the chroma`() {
        val before = Hct.fromInt(warmCoverNeutral)
        val after = Hct.fromInt(NeutralCorrection.corrected(warmCoverNeutral))

        assertEquals(
            "the correction is the same 14% as the old blend, on the chroma axis",
            before.chroma * NeutralCorrection.KEPT_CHROMA,
            after.chroma,
            2.0
        )
        assertTrue("and it has to actually reduce", after.chroma < before.chroma)
    }

    @Test
    fun `a grey has nothing to correct and is returned exactly`() {
        val grey = 0xFF808080.toInt()

        assertEquals(grey, NeutralCorrection.corrected(grey))
    }

    @Test
    fun `alpha survives the round trip through HCT`() {
        val translucent = 0x80FF0000.toInt()

        assertEquals(
            "the correction changes a colour, not its opacity",
            0x80,
            NeutralCorrection.corrected(translucent) ushr 24
        )
    }

    @Test
    fun `a dark surface stays at the same tone`() {
        val surface = 0xFF2A211E.toInt()
        val before = Hct.fromInt(surface)
        val after = Hct.fromInt(NeutralCorrection.corrected(surface))

        assertEquals(before.tone, after.tone, 1.0)
        assertEquals(before.hue, after.hue, 5.0)
    }
}
