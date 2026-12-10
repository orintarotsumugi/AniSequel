package com.anisequel

import com.anisequel.ui.theme.CoverColors
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The session cache keyed by poster URL. */
class CoverColorsTest {

    @Test
    fun `an accent is kept only for a url that has a seed`() {
        CoverColors.clear()
        CoverColors.putAccent("no-seed", 0xFF7FA9D4.toInt())

        assertNull(
            "an accent-only URL used to take a place in the eviction order and " +
                "could push a real seed out of a full cache",
            CoverColors.accent("no-seed")
        )

        CoverColors.put("with-seed", 0xFFD64B4B.toInt())
        CoverColors.putAccent("with-seed", 0xFF7FA9D4.toInt())
        assertNotNull(CoverColors.color("with-seed"))
        assertNotNull(CoverColors.accent("with-seed"))
        CoverColors.clear()
    }

    @Test
    fun `reputting the same seed makes its entry the newest again`() {
        CoverColors.clear()
        CoverColors.put("seed-a", 0xFFD64B4B.toInt())
        repeat(95) { index -> CoverColors.put("filler-$index", 0xFF7FA9D4.toInt()) }

        CoverColors.put("seed-a", 0xFFD64B4B.toInt())
        CoverColors.put("seed-new", 0xFF4BA86B.toInt())

        assertNotNull(
            "the title just reopened must not be the entry evicted for the next one",
            CoverColors.color("seed-a")
        )
        assertNull(CoverColors.color("filler-0"))
        CoverColors.clear()
    }

    @Test
    fun `a new seed drops the accent that belonged to the old one`() {
        CoverColors.clear()
        CoverColors.put("paired", 0xFFD64B4B.toInt())
        CoverColors.putAccent("paired", 0xFF7FA9D4.toInt())
        assertNotNull(CoverColors.accent("paired"))

        CoverColors.put("paired", 0xFF4BA86B.toInt())

        assertNull(
            "an accent is sampled beside its seed, so replacing the seed must not " +
                "leave the previous artwork's second hue paired with it",
            CoverColors.accent("paired")
        )
        CoverColors.clear()
    }
}
