package com.anisequel

import com.anisequel.data.backup.copyStreamBounded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * The restore copy's size bound, enforced while writing.
 *
 * The bound used to be checked after the entry reached disk, so a single
 * oversized entry filled the cache partition before anything refused it.
 * The copy now refuses the chunk that crosses the cap before writing it:
 * the destination holds at most the cap, never the whole entry.
 */
class BackupBoundedCopyTest {

    @Test
    fun `a copy within the bound lands whole`() {
        val output = ByteArrayOutputStream()

        val copied = copyStreamBounded(
            ByteArrayInputStream(ByteArray(100)),
            output,
            maxBytes = 100
        )

        assertEquals(100L, copied)
        assertEquals(100, output.size())
    }

    @Test
    fun `a copy past the bound stops at the cap instead of writing through it`() {
        val output = ByteArrayOutputStream()

        assertThrows(IOException::class.java) {
            copyStreamBounded(
                ByteArrayInputStream(ByteArray(1_000)),
                output,
                maxBytes = 100
            )
        }

        // At most one buffer past nothing: the crossing chunk is refused
        // unwritten, so a 1,000-byte entry against a 100-byte allowance
        // leaves the destination empty rather than holding the entry.
        assertEquals(0, output.size())
    }

    @Test
    fun `an exact-boundary copy is accepted`() {
        val output = ByteArrayOutputStream()

        val copied = copyStreamBounded(
            ByteArrayInputStream(ByteArray(16_384)),
            output,
            maxBytes = 16_384
        )

        assertEquals(16_384L, copied)
        assertEquals(16_384, output.size())
    }
}
