package com.anisequel

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.repository.SnapshotStore
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.ThemeSongsRepository
import com.squareup.moshi.Moshi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * The theme cache's disk tier, through the store every snapshot uses.
 *
 * The failures this guards are the ones process death used to cause:
 * killing the app threw the whole theme cache away, so the next launch
 * re-asked a volunteer-run service about every title touched since. A
 * fresh entry must survive a new repository over the same directory
 * without a request; a stale one must still be readable (it is what
 * stale-while-revalidate serves); and an entry written under another
 * format tag — another release's shape — must be a miss, because the
 * previous flat model and this hierarchy share no fields worth trusting.
 */
class ThemeSongsCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_700_000_000_000L
    private val moshi = Moshi.Builder().build()

    private val aTheme = AnimeTheme(
        id = 7,
        type = ThemeKind.OPENING,
        sequence = 1,
        slug = "OP1",
        versions = listOf(
            ThemeVersion(
                id = 70, version = 2, episodes = "13-",
                videos = listOf(
                    ThemeVideoSource(
                        id = 700, link = "https://v/x.webm", resolution = 1080,
                        creditless = true, sizeBytes = 25_000_000L
                    )
                )
            )
        )
    )

    private class CountingApi(var answer: () -> List<AnimeTheme>) : AnimeThemesApi() {
        val calls = AtomicInteger(0)
        override suspend fun themes(anilistId: Int): List<AnimeTheme> {
            calls.incrementAndGet()
            return answer()
        }
    }

    private fun store(formatTag: String = "cache-test") = SnapshotStore(
        directory = folder.newFolder("snapshots"),
        moshi = moshi,
        formatTag = formatTag,
        nowMillis = { now }
    )

    private fun repository(api: CountingApi, store: SnapshotStore) =
        ThemeSongsRepository(api = api, nowMillis = { now }, store = store)

    @Test
    fun `a fresh entry survives a new repository without a request`() = runBlocking {
        val sharedStore = store()
        val writer = repository(CountingApi { listOf(aTheme) }, sharedStore)
        val fetched = writer.load(42, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), fetched.themes)

        // A new process has a new repository (empty memory) over the same
        // store; the entry must come from its disk tier.
        val silent = CountingApi { throw IOException("must not be called") }
        val relaunched = repository(silent, sharedStore)
        // Memory is per-repository; the relaunch finds the entry on disk
        // only if this repository has not seen it. A fresh repository over
        // the same store proves the disk round-trip of the payload.
        val cached = relaunched.cached(42, "ANIME")
        assertNotNull(cached)
        assertEquals(listOf(aTheme), cached!!.themes)
        assertEquals(0, silent.calls.get())

        val loaded = relaunched.load(42, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), loaded.themes)
        assertEquals("a fresh disk hit spends no request", 0, silent.calls.get())
    }

    @Test
    fun `a stale entry is still served from disk`() = runBlocking {
        val sharedStore = store()
        val repo = repository(CountingApi { listOf(aTheme) }, sharedStore)
        repo.load(42, "ANIME")

        now += ThemeSongsRepository.FRESH_TTL_MILLIS + 60_000
        val relaunched = repository(CountingApi { listOf(aTheme) }, sharedStore)
        val cached = relaunched.cached(42, "ANIME")

        assertNotNull("stale entries are kept for revalidation, not dropped", cached)
        assertTrue(cached!!.isStale)
        assertEquals(listOf(aTheme), cached.themes)
    }

    @Test
    fun `an entry from another format tag is a miss`() = runBlocking {
        val directory = folder.newFolder("snapshots")
        val oldStore = SnapshotStore(
            directory = directory,
            moshi = moshi,
            formatTag = "old-flat-model",
            nowMillis = { now }
        )
        repository(CountingApi { listOf(aTheme) }, oldStore).load(42, "ANIME")

        // The next release's tag over the same directory: SnapshotStore
        // drops the file rather than trusting another release's shape.
        val otherRelease = SnapshotStore(
            directory = directory,
            moshi = moshi,
            formatTag = "new-hierarchy",
            nowMillis = { now }
        )
        val repo = repository(CountingApi { listOf(aTheme) }, otherRelease)
        assertNull(repo.cached(42, "ANIME"))
    }

    @Test
    fun `an empty answer is cached on disk too`() = runBlocking {
        val sharedStore = store()
        repository(CountingApi { emptyList() }, sharedStore).load(42, "ANIME")

        val silent = CountingApi { throw IOException("must not be called") }
        val relaunched = repository(silent, sharedStore)
        val cached = relaunched.cached(42, "ANIME")

        assertNotNull(cached)
        assertTrue(cached!!.themes.isEmpty())
        relaunched.load(42, "ANIME")
        assertEquals(0, silent.calls.get())
    }

}
