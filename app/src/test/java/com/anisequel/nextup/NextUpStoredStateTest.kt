package com.anisequel.nextup

import com.anisequel.data.model.StoredNextUpEntry
import com.anisequel.data.model.StoredNextUpKey
import com.anisequel.data.model.StoredNextUpRange
import com.anisequel.data.model.StoredNextUpState
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.NextUpDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextUpStoredStateTest {

    @Test
    fun `a document survives the stored round trip`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(DiscoveryFilterId.GENRE to setOf("Action", "Comedy")),
            ranges = mapOf(
                DiscoveryFilterId.YEAR to 2010..2020,
                DiscoveryFilterId.START_DATE to 15_000..16_000
            ),
            genreMatch = GenreMatchMode.ALL,
            includeUnknown = true
        )
        val document = NextUpDocument()
            .withDecision(anime(1), DiscoveryCollection.SAVED, now = 11)
            .withDecision(manga(2), DiscoveryCollection.QUEUE, now = 12)
            .withFilters(filters)
            .recordPick(manga(2).key)
        // The store is per type, so this mixed document is what a hand-edited
        // file could look like; the anime half must survive alone.
        val stored = StoredNextUpState.from(document)

        val anime = stored.toDocument(DiscoveryMediaType.ANIME)
        assertEquals(listOf(1), anime.saved.map { it.key.mediaId })
        assertTrue(anime.queue.isEmpty())
        assertEquals(filters, anime.filters)
        assertTrue(anime.picked.isEmpty())

        val mangaDocument = stored.toDocument(DiscoveryMediaType.MANGA)
        assertEquals(listOf(2), mangaDocument.queue.map { it.key.mediaId })
        assertEquals(manga(2).key, mangaDocument.lastPicked)
    }

    @Test
    fun `a bad range is dropped rather than becoming an impossible filter`() {
        val stored = StoredNextUpState(
            filters = com.anisequel.data.model.StoredNextUpFilters(
                ranges = mapOf("YEAR" to StoredNextUpRange(min = 2024, max = 2000))
            )
        )
        assertNull(stored.toDocument(DiscoveryMediaType.ANIME).filters.range(DiscoveryFilterId.YEAR))
    }

    @Test
    fun `unknown filter ids and wrong-type entries are ignored`() {
        val stored = StoredNextUpState(
            saved = listOf(
                StoredNextUpEntry(
                    key = StoredNextUpKey("MANGA", 4),
                    title = "A book"
                ),
                StoredNextUpEntry(
                    key = StoredNextUpKey(null, 5),
                    title = "No namespace"
                ),
                StoredNextUpEntry(
                    key = StoredNextUpKey("ANIME", 6),
                    title = " "
                )
            ),
            filters = com.anisequel.data.model.StoredNextUpFilters(
                choices = mapOf(
                    "SERIALIZATION" to listOf("magazine"),
                    "GENRE" to listOf("Action")
                )
            )
        )
        val document = stored.toDocument(DiscoveryMediaType.ANIME)
        assertTrue(document.saved.isEmpty())
        assertEquals(setOf("Action"), document.filters.choices(DiscoveryFilterId.GENRE))
        assertTrue(DiscoveryFilterId.entries.none { it.name == "SERIALIZATION" })
    }

    @Test
    fun `an invalid undo target is not restored`() {
        val original = NextUpDocument().withDecision(
            anime(1),
            DiscoveryCollection.SAVED,
            now = 1
        )
        val stored = StoredNextUpState.from(original)
            .copy(undo = StoredNextUpState.from(original).undo?.copy(collection = "NOT_A_COLLECTION"))
        assertNull(stored.toDocument(DiscoveryMediaType.ANIME).undo)
    }
}
