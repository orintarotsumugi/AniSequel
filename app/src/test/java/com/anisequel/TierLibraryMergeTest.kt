package com.anisequel

import com.anisequel.domain.tier.TierListDocument
import com.anisequel.domain.tier.mergeTierLibraries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TierLibraryMergeTest {

    private fun document(id: String, name: String, updatedAt: Long) =
        TierListDocument(id = id, name = name, updatedAt = updatedAt)

    @Test
    fun `a local list made after the backup survives the restore`() {
        val local = document("local", "Made after backup", updatedAt = 20)
        val backup = document("backup", "From backup", updatedAt = 10)

        val merged = mergeTierLibraries(
            current = listOf(local),
            restored = listOf(backup),
            deletedIds = emptySet(),
            currentLastOpenedId = "local",
            restoredLastOpenedId = "backup"
        )

        assertEquals(listOf("local", "backup"), merged.documents.map { it.id })
        assertEquals("local", merged.lastOpenedId)
    }

    @Test
    fun `the newer edit of a shared list wins`() {
        val local = document("shared", "Local", updatedAt = 20)
        val backup = document("shared", "Backup", updatedAt = 30)

        val merged = mergeTierLibraries(
            current = listOf(local),
            restored = listOf(backup),
            deletedIds = emptySet(),
            currentLastOpenedId = null,
            restoredLastOpenedId = null
        )

        assertEquals(listOf("Backup"), merged.documents.map { it.name })
    }

    @Test
    fun `a deleted list is not resurrected from an older backup`() {
        val deleted = document("deleted", "Deleted on purpose", updatedAt = 40)

        val merged = mergeTierLibraries(
            current = emptyList(),
            restored = listOf(deleted),
            deletedIds = setOf("deleted"),
            currentLastOpenedId = null,
            restoredLastOpenedId = "deleted"
        )

        assertEquals(emptyList<TierListDocument>(), merged.documents)
        assertNull(merged.lastOpenedId)
    }
}