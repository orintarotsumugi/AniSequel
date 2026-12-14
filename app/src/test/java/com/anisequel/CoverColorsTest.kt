package com.anisequel

import androidx.compose.ui.graphics.Color
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.theme.CoverColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The session cache keyed by poster URL. */
class CoverColorsTest {

    /**
     * The AniList cover parse is the shared [com.anisequel.domain.color.ArgbHex],
     * not a six-digit copy: an eight-digit or padded spelling round-trips through
     * the preference layer and used to read as "no colour" on every card.
     */
    @Test
    fun `the cover parse accepts every spelling ArgbHex accepts`() {
        assertEquals(Color(0xFF6750A4.toInt()), "#6750A4".toCoverColorOrNull())
        assertEquals(Color(0xFF6750A4.toInt()), "#6750a4".toCoverColorOrNull())
        assertEquals(Color(0xFF6750A4.toInt()), "6750A4".toCoverColorOrNull())
        assertEquals(Color(0xFF6750A4.toInt()), "  #6750A4  ".toCoverColorOrNull())
        assertEquals(Color(0x806750A4.toInt()), "#806750A4".toCoverColorOrNull())
        assertEquals(Color(0xFF6750A4.toInt()), "#FF6750A4".toCoverColorOrNull())
        assertNull("not-a-colour".toCoverColorOrNull())
        assertNull((null as String?).toCoverColorOrNull())
    }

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
