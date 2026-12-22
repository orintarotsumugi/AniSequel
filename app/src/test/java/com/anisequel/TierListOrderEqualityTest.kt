package com.anisequel

import com.anisequel.domain.tier.TierAssignment
import com.anisequel.domain.tier.withPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Guards that a same-row reorder is a real change, not a no-op.
 *
 * [TierAssignment] wraps a map whose iteration order is the row order, but
 * `Map.equals` ignores order. The store's `changed == current` and the ViewModel's
 * edit guard therefore rejected a reorder that changed nothing but positions, so
 * the change never persisted and never entered undo history.
 */
class TierListOrderEqualityTest {

    private fun assignment() = TierAssignment(
        linkedMapOf(1 to "s", 2 to "s", 3 to "s")
    )

    @Test
    fun `reordering within a row produces an unequal assignment`() {
        val original = assignment()

        val reordered = original.withPlacement(mediaId = 3, tierId = "s", beforeMediaId = 1)

        assertEquals(listOf(3, 1, 2), reordered.membersOf("s"))
        assertNotEquals(original, reordered)
        assertNotEquals(original.hashCode(), reordered.hashCode())
    }

    @Test
    fun `the same entries in the same order still compare equal`() {
        val first = assignment()
        val second = TierAssignment(linkedMapOf(1 to "s", 2 to "s", 3 to "s"))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun `different entries in the same slot order are unequal`() {
        val first = assignment()
        val second = TierAssignment(linkedMapOf(1 to "s", 2 to "a", 3 to "s"))

        assertNotEquals(first, second)
    }

    @Test
    fun `dropping onto the tile's own slot returns the same instance`() {
        val original = assignment()

        assertSame(original, original.withPlacement(1, "s", beforeMediaId = 1))
    }
}
