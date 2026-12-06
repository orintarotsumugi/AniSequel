package com.anisequel.nextup

import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.NextUpDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextUpDocumentTest {

    private val a = anime(1)
    private val b = anime(2)
    private val c = anime(3)

    @Test
    fun `a title lands in exactly one collection and the undo captures the old arrangement`() {
        val base = NextUpDocument()
            .withDecision(a, DiscoveryCollection.SAVED, now = 1)
            .withDecision(b, DiscoveryCollection.QUEUE, now = 2)

        val queuedA = base.withDecision(a, DiscoveryCollection.QUEUE, now = 3)
        assertEquals(listOf(b.key, a.key), queuedA.queue.map { it.key })
        assertTrue(queuedA.saved.isEmpty())
        assertTrue(
            "moving between collections must not leave a duplicate",
            queuedA.decidedKeys().size == 2
        )

        val restored = queuedA.undoLastDecision()!!
        assertEquals(
            "undo restores the whole prior collection arrangement, including order",
            listOf(a.key),
            restored.saved.map { it.key }
        )
        assertEquals(listOf(b.key), restored.queue.map { it.key })
        assertNull(restored.undo)
    }

    @Test
    fun `saved and not-interested are newest first while the queue appends`() {
        val document = NextUpDocument()
            .withDecision(a, DiscoveryCollection.SAVED, now = 1)
            .withDecision(b, DiscoveryCollection.SAVED, now = 2)
            .withDecision(c, DiscoveryCollection.QUEUE, now = 3)
            .withDecision(a.copy(node = a.node.copy(id = 4)), DiscoveryCollection.QUEUE, now = 4)

        assertEquals(listOf(2), document.saved.map { it.key.mediaId })
        assertEquals(listOf(3, 1), document.queue.map { it.key.mediaId })
        assertTrue(document.notInterested.isEmpty())
    }

    @Test
    fun `a manual move or reorder clears the one-step undo`() {
        val document = NextUpDocument()
            .withDecision(a, DiscoveryCollection.QUEUE, now = 1)
            .withDecision(b, DiscoveryCollection.QUEUE, now = 2)

        val moved = document.moved(a.key, DiscoveryCollection.NOT_INTERESTED)
        assertNull(moved.undo)
        assertTrue(moved.notInterested.any { it.key == a.key })

        val reordered = document.reorderQueue(b.key, -1)
        assertEquals(listOf(b.key, a.key), reordered.queue.map { it.key })
    }

    @Test
    fun `queue reorder is clamped and does not wrap`() {
        val document = NextUpDocument()
            .withDecision(a, DiscoveryCollection.QUEUE, now = 1)
            .withDecision(b, DiscoveryCollection.QUEUE, now = 2)
            .withDecision(c, DiscoveryCollection.QUEUE, now = 3)

        assertEquals(listOf(b.key, a.key, c.key), document.reorderQueue(a.key, 1).queue.map { it.key })
        assertEquals(document, document.reorderQueue(a.key, -1))
        assertEquals(document, document.reorderQueue(c.key, 1))
    }

    @Test
    fun `sanitize drops the other media type from every collection and the undo`() {
        val animeKey = a.key
        val mangaKey = manga(9).key
        val mixed = NextUpDocument(
            saved = listOf(a.toEntry(1), manga(9).toEntry(2)),
            queue = listOf(
                b.toEntry(3),
                com.anisequel.domain.discovery.NextUpEntry(mangaKey, "Manga 9")
            ),
            notInterested = listOf(
                com.anisequel.domain.discovery.NextUpEntry(animeKey, "Anime 1")
            ),
            picked = listOf(animeKey, mangaKey),
            lastPicked = mangaKey,
            undo = com.anisequel.domain.discovery.NextUpUndo(
                saved = listOf(a.toEntry(1)),
                queue = listOf(
                    com.anisequel.domain.discovery.NextUpEntry(mangaKey, "Manga 9")
                ),
                notInterested = emptyList(),
                picked = listOf(mangaKey),
                lastPicked = mangaKey,
                entry = a.toEntry(1),
                collection = DiscoveryCollection.SAVED
            )
        ).sanitizedFor(DiscoveryMediaType.ANIME)

        assertEquals(listOf(1), mixed.saved.map { it.key.mediaId })
        assertEquals(listOf(2), mixed.queue.map { it.key.mediaId })
        assertEquals(listOf(1), mixed.notInterested.map { it.key.mediaId })
        assertEquals(listOf(animeKey), mixed.picked)
        assertNull(mixed.lastPicked)
        assertEquals(listOf(1), mixed.undo?.saved?.map { it.key.mediaId })
        assertTrue(mixed.undo?.queue?.isEmpty() == true)
        assertNull(mixed.undo?.lastPicked)
    }

    @Test
    fun `a pick session records distinct keys and can be cleared without touching decisions`() {
        val document = NextUpDocument()
            .withDecision(a, DiscoveryCollection.SAVED, now = 1)
            .recordPick(a.key)
            .recordPick(a.key)
            .recordPick(b.key)
        assertEquals(listOf(a.key, b.key), document.picked)
        assertEquals(b.key, document.lastPicked)

        val cleared = document.clearPickSession()
        assertTrue(cleared.picked.isEmpty())
        assertEquals(
            "start over must not re-deal the title the reader just saw",
            b.key,
            cleared.lastPicked
        )
        assertEquals(document.saved, cleared.saved)
    }

    @Test
    fun `filters survive a decision and are not a collection`() {
        val filters = DiscoveryFilterState(
            choices = mapOf(DiscoveryFilterId.GENRE to setOf("Action"))
        )
        val document = NextUpDocument()
            .withFilters(filters)
            .withDecision(a, DiscoveryCollection.QUEUE, now = 1)
        assertEquals(filters, document.filters)
        assertTrue(document.saved.isEmpty())
    }

    @Test
    fun `returning a title to discovery clears its no-repeat history`() {
        val document = NextUpDocument()
            .withDecision(a, DiscoveryCollection.NOT_INTERESTED, now = 1)
            .recordPick(a.key)
        val restored = document.withoutDecision(a.key)
        assertTrue(restored.picked.isEmpty())
        assertNull(restored.lastPicked)

        val reset = NextUpDocument()
            .withDecision(a, DiscoveryCollection.NOT_INTERESTED, now = 1)
            .withDecision(b, DiscoveryCollection.NOT_INTERESTED, now = 2)
            .recordPick(a.key)
            .recordPick(b.key)
            .clearNotInterested()
        assertTrue(reset.picked.isEmpty())
        assertNull(reset.lastPicked)
        assertTrue(reset.notInterested.isEmpty())
    }

    @Test
    fun `contains is namespaced by media type`() {
        val document = NextUpDocument().withDecision(a, DiscoveryCollection.SAVED, now = 1)
        assertTrue(document.contains(a.key))
        assertFalse(document.contains(DiscoveryKey(DiscoveryMediaType.MANGA, a.key.mediaId)))
    }

    @Test
    fun `a discovery key has a bundle-safe string form that stays namespaced`() {
        val animeKey = DiscoveryKey(DiscoveryMediaType.ANIME, 151806)
        val mangaKey = DiscoveryKey(DiscoveryMediaType.MANGA, 151806)
        assertEquals("ANIME_151806", animeKey.saveableKey)
        assertEquals("MANGA_151806", mangaKey.saveableKey)
        assertFalse(
            "the same AniList id is two different titles",
            animeKey.saveableKey == mangaKey.saveableKey
        )
    }
}
