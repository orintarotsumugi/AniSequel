package com.anisequel

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.network.AnimeThemesAnswer
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.repository.SnapshotStore
import com.anisequel.data.repository.ThemeSongsCacheEntry
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.ThemeSongsRepository
import com.anisequel.data.repository.isFreshAt
import com.squareup.moshi.Moshi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        override suspend fun themes(anilistId: Int): AnimeThemesAnswer {
            calls.incrementAndGet()
            return AnimeThemesAnswer.Complete(answer())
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
        // Persistence trails the answer now; the test joins it explicitly
        // where it needs the file, not the memory, to hold the entry.
        writer.awaitPendingWrites()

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
        repo.awaitPendingWrites()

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
        val oldRepo = repository(CountingApi { listOf(aTheme) }, oldStore)
        oldRepo.load(42, "ANIME")
        oldRepo.awaitPendingWrites()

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

    /**
     * The relaunched-repository tests above share one [SnapshotStore]
     * instance, whose in-memory file map would hide a persist that never
     * reached disk. This one builds a second store over the same
     * directory - the actual restart - after joining the writer's
     * trailing persistence, and finds the entry in the file.
     */
    @Test
    fun `a persisted entry survives a genuinely new store over the same directory`() = runBlocking {
        val directory = folder.newFolder("snapshots")
        val writerStore = SnapshotStore(
            directory = directory, moshi = moshi, formatTag = "cache-test", nowMillis = { now }
        )
        val writer = repository(CountingApi { listOf(aTheme) }, writerStore)
        writer.load(42, "ANIME")
        writer.awaitPendingWrites()

        val relaunchedStore = SnapshotStore(
            directory = directory, moshi = moshi, formatTag = "cache-test", nowMillis = { now }
        )
        val silent = CountingApi { throw IOException("must not be called") }
        val relaunched = repository(silent, relaunchedStore)
        val cached = relaunched.cached(42, "ANIME")

        assertNotNull("the file, not the writer's memory, holds the entry", cached)
        assertEquals(listOf(aTheme), cached!!.themes)
        assertEquals(0, silent.calls.get())
    }

    /**
     * The disk tier is keyed by the same normalised identity as memory: an
     * entry filed from a null-typed summary is found by the ANIME-typed
     * detail after a restart, and vice versa. Before the normalisation
     * the null spelling filed under `UNSPECIFIED` and the two never met.
     */
    @Test
    fun `a null-type disk entry is found under ANIME and the reverse`() = runBlocking {
        val sharedStore = store()
        val writer = repository(CountingApi { listOf(aTheme) }, sharedStore)
        writer.load(42, null)
        writer.awaitPendingWrites()

        val relaunched = repository(CountingApi { throw IOException("must not be called") }, sharedStore)
        assertEquals(listOf(aTheme), relaunched.cached(42, "ANIME")?.themes)

        val otherRepo = repository(CountingApi { listOf(aTheme) }, sharedStore)
        otherRepo.load(77, "ANIME")
        otherRepo.awaitPendingWrites()
        assertEquals(listOf(aTheme), otherRepo.cached(77, null)?.themes)
    }

    /**
     * Persistence trailing the answer must never reach backwards and fail
     * it: a store whose adapter refuses the entry still leaves the
     * network answer standing, in memory, where the reader can see it.
     * (The store's own IO failures were already swallowed inside
     * [SnapshotStore]; this is the repository's half - the write is off
     * the success path entirely now.)
     */
    @Test
    fun `a failed persistent write does not hide a successful answer`() = runBlocking {
        val refusingMoshi = Moshi.Builder()
            .add(object : com.squareup.moshi.JsonAdapter.Factory {
                override fun create(
                    type: java.lang.reflect.Type,
                    annotations: MutableSet<out Annotation>,
                    moshi: Moshi
                ): com.squareup.moshi.JsonAdapter<*>? {
                    if (type == ThemeSongsCacheEntry::class.java) {
                        throw IllegalStateException("no adapter for the entry")
                    }
                    return null
                }
            })
            .build()
        val brokenStore = SnapshotStore(
            directory = folder.newFolder("broken"),
            moshi = refusingMoshi,
            formatTag = "cache-test",
            nowMillis = { now }
        )
        val repo = repository(CountingApi { listOf(aTheme) }, brokenStore)

        val fetched = repo.load(42, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), fetched.themes)
        repo.awaitPendingWrites()
        assertEquals(
            "the answer is in memory even though the disk refused it",
            listOf(aTheme),
            repo.cached(42, "ANIME")?.themes
        )
    }

    @Test
    fun `a theme answer with a future timestamp is not fresh`() {
        val answer = ThemeSongsFetch.Success(
            themes = emptyList(),
            storedAtMillis = now + 60_000,
            isStale = false
        )
        assertFalse(
            "a clock rollback must not turn one theme fetch into a permanent cache hit",
            answer.isFreshAt(now)
        )
    }

    @Test
    fun `an empty answer is cached on disk too`() = runBlocking {
        val sharedStore = store()
        val writer = repository(CountingApi { emptyList() }, sharedStore)
        writer.load(42, "ANIME")
        writer.awaitPendingWrites()

        val silent = CountingApi { throw IOException("must not be called") }
        val relaunched = repository(silent, sharedStore)
        val cached = relaunched.cached(42, "ANIME")

        assertNotNull(cached)
        assertTrue(cached!!.themes.isEmpty())
        relaunched.load(42, "ANIME")
        assertEquals(0, silent.calls.get())
    }

}
