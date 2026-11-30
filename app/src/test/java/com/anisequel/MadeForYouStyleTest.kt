package com.anisequel

import com.anisequel.domain.ui.MadeForYouStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Home rail style is persisted by name, not by ordinal.
 *
 * An inserted style must not turn a saved "rows" into "compact", and a value
 * written by a newer build must not crash an older one.
 */
class MadeForYouStyleTest {

    @Test
    fun `an unknown or missing value falls back to compact`() {
        assertEquals(MadeForYouStyle.COMPACT, MadeForYouStyle.fromStorage(null))
        assertEquals(MadeForYouStyle.COMPACT, MadeForYouStyle.fromStorage(""))
        assertEquals(MadeForYouStyle.COMPACT, MadeForYouStyle.fromStorage("banner"))
    }

    @Test
    fun `every style round-trips through its stored name`() {
        MadeForYouStyle.entries.forEach { style ->
            assertEquals(style, MadeForYouStyle.fromStorage(style.storageValue))
        }
    }

    @Test
    fun `stored names are unique and never blank`() {
        val stored = MadeForYouStyle.entries.map { it.storageValue }
        assertEquals(stored.size, stored.toSet().size)
        MadeForYouStyle.entries.forEach { style ->
            assertTrue(style.storageValue.isNotBlank())
            assertTrue(style.displayName.isNotBlank())
            assertTrue(style.blurb.isNotBlank())
        }
    }
}
