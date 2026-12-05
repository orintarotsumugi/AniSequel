package com.anisequel.nextup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.NextUpPreferences
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.NextUpDocument
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The disk boundary: account isolation, type isolation and a corrupt file.
 *
 * Every test uses its own account and type ids. Robolectric gives the class one
 * application context and this store lives on disk, so a test that reused an id
 * would pass or fail depending on JUnit's method order.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NextUpPreferencesTest {

    private fun preferences(): NextUpPreferences =
        NextUpPreferences(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `decisions and filters come back for the account and type that wrote them`() = runTest {
        val store = preferences()
        val account = 910_001
        val document = NextUpDocument()
            .withDecision(anime(1), DiscoveryCollection.SAVED, now = 1)
            .recordPick(anime(1).key)

        store.save(account, DiscoveryMediaType.ANIME, document)
        val loaded = store.load(account, DiscoveryMediaType.ANIME)

        assertEquals(listOf(1), loaded.saved.map { it.key.mediaId })
        assertEquals(listOf(anime(1).key), loaded.picked)
        assertEquals(anime(1).key, loaded.lastPicked)
    }

    @Test
    fun `one account cannot see another account's saved titles`() = runTest {
        val store = preferences()
        store.save(
            910_002,
            DiscoveryMediaType.ANIME,
            NextUpDocument().withDecision(anime(1), DiscoveryCollection.SAVED, now = 1)
        )
        store.save(
            910_003,
            DiscoveryMediaType.ANIME,
            NextUpDocument().withDecision(anime(2), DiscoveryCollection.QUEUE, now = 1)
        )

        assertTrue(store.load(910_004, DiscoveryMediaType.ANIME).saved.isEmpty())
        assertEquals(listOf(1), store.load(910_002, DiscoveryMediaType.ANIME).saved.map { it.key.mediaId })
        assertEquals(listOf(2), store.load(910_003, DiscoveryMediaType.ANIME).queue.map { it.key.mediaId })
    }

    @Test
    fun `anime and manga documents are separate even for one account`() = runTest {
        val store = preferences()
        val account = 910_005
        store.save(
            account,
            DiscoveryMediaType.ANIME,
            NextUpDocument().withDecision(anime(1), DiscoveryCollection.SAVED, now = 1)
        )
        store.save(
            account,
            DiscoveryMediaType.MANGA,
            NextUpDocument().withDecision(manga(1), DiscoveryCollection.QUEUE, now = 1)
        )

        assertEquals(
            listOf(DiscoveryMediaType.ANIME),
            store.load(account, DiscoveryMediaType.ANIME).saved.map { it.key.mediaType }
        )
        assertTrue(store.load(account, DiscoveryMediaType.ANIME).queue.isEmpty())
        assertEquals(listOf(1), store.load(account, DiscoveryMediaType.MANGA).queue.map { it.key.mediaId })
        assertTrue(store.load(account, DiscoveryMediaType.MANGA).saved.isEmpty())
    }

    @Test
    fun `the last media type is remembered per account`() = runTest {
        val store = preferences()
        assertNull(store.lastMediaType(910_006))
        store.saveLastMediaType(910_006, DiscoveryMediaType.MANGA)
        assertEquals(DiscoveryMediaType.MANGA, store.lastMediaType(910_006))
        assertNull(store.lastMediaType(910_007))
    }

    @Test
    fun `a corrupt document falls back to empty instead of throwing`() = runTest {
        val store = preferences()
        assertTrue(store.decode("{not json", DiscoveryMediaType.ANIME).saved.isEmpty())
        assertTrue(
            store.decode(
                """{"saved":[{"key":{"mediaType":"MANGA","mediaId":1},"title":"x"}]}""",
                DiscoveryMediaType.ANIME
            ).saved.isEmpty()
        )
    }

    @Test
    fun `a title that left Planning keeps its decision when the pool no longer contains it`() = runTest {
        val store = preferences()
        val account = 910_008
        val saved = NextUpDocument().withDecision(anime(42), DiscoveryCollection.SAVED, now = 7)
        store.save(account, DiscoveryMediaType.ANIME, saved)

        val loaded = store.load(account, DiscoveryMediaType.ANIME)
        assertEquals("Anime 42", loaded.saved.single().title)
        assertEquals(7L, loaded.saved.single().decidedAt)
    }
}
