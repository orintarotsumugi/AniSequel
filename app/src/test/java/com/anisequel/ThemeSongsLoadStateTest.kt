package com.anisequel

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.network.AnimeThemesAnswer
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.ThemeSongsRepository
import com.anisequel.data.repository.themeSongsEligible
import com.anisequel.ui.components.detail.info.ThemeSongsState
import com.anisequel.ui.components.detail.info.hasThemeRail
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * The repository's answers, away from the network.
 *
 * The contract under test is the one the rebuild changed: failure is never
 * cached (a retry reaches the service), a successful empty *is* cached for
 * the full window (an unlisted title stops costing a request per visit),
 * copies of one title in flight share one request, a stale answer is
 * served while its refresh runs and kept — flagged — when that refresh
 * fails, and manga never reach the service at all.
 */
class ThemeSongsLoadStateTest {

    private val aTheme = AnimeTheme(
        type = ThemeKind.OPENING,
        slug = "OP1",
        versions = listOf(
            ThemeVersion(
                videos = listOf(ThemeVideoSource(link = "https://v/x.webm"))
            )
        )
    )

    private class FakeApi(
        var answer: () -> AnimeThemesAnswer,
        var delayMillis: Long = 0L
    ) : AnimeThemesApi() {
        val calls = AtomicInteger(0)

        override suspend fun themes(anilistId: Int): AnimeThemesAnswer {
            calls.incrementAndGet()
            if (delayMillis > 0) delay(delayMillis)
            return answer()
        }
    }

    private fun complete(themes: List<AnimeTheme>): AnimeThemesAnswer =
        AnimeThemesAnswer.Complete(themes)

    private fun partial(themes: List<AnimeTheme>): AnimeThemesAnswer =
        AnimeThemesAnswer.Partial(themes, listOf("resolver failed"))

    private fun repository(
        api: FakeApi,
        clock: () -> Long
    ) = ThemeSongsRepository(api = api, nowMillis = clock)

    @Test
    fun `a failed request is not a title with no themes and is never cached`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { throw IOException("timeout") })
        val repo = repository(api) { now }

        assertEquals(ThemeSongsFetch.Failure, repo.load(1, "ANIME"))
        assertEquals(ThemeSongsFetch.Failure, repo.load(1, "ANIME"))
        // Two calls, two requests: the failure was not filed as "none listed".
        assertEquals(2, api.calls.get())
    }

    @Test
    fun `an answer with no themes is a success and is cached for the window`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { complete(emptyList()) })
        val repo = repository(api) { now }

        val first = repo.load(1, "ANIME") as ThemeSongsFetch.Success
        assertTrue(first.themes.isEmpty())
        assertFalse(first.isStale)

        now += ThemeSongsRepository.FRESH_TTL_MILLIS - 1_000
        repo.load(1, "ANIME")
        assertEquals("a settled empty answer holds for the window", 1, api.calls.get())

        now += 2_000
        val revalidated = repo.load(1, "ANIME") as ThemeSongsFetch.Success
        assertEquals("past the window it revalidates", 2, api.calls.get())
        assertFalse("the revalidation replaced the stale answer", revalidated.isStale)
    }

    @Test
    fun `a retry after a failure reaches the service and its answer replaces the failure`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { throw IOException("timeout") })
        val repo = repository(api) { now }

        assertEquals(ThemeSongsFetch.Failure, repo.load(1, "ANIME"))

        api.answer = { complete(listOf(aTheme)) }
        val retried = repo.load(1, "ANIME", forceRefresh = true) as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), retried.themes)
        assertFalse(retried.refreshFailed)

        val again = repo.load(1, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), again.themes)
        assertEquals("the retry's answer is the one now cached", 2, api.calls.get())
    }

    @Test
    fun `manga never reach the service and are never a failure`() = runBlocking {
        val api = FakeApi(answer = { complete(listOf(aTheme)) })
        val repo = repository(api) { 0L }

        val result = repo.load(7, "MANGA") as ThemeSongsFetch.Success
        assertTrue(result.themes.isEmpty())
        assertEquals(0, api.calls.get())
        assertEquals(null, repo.cached(7, "MANGA"))
    }

    @Test
    fun `simultaneous loads for one title share one request`() = runBlocking {
        val api = FakeApi(answer = { complete(listOf(aTheme)) }, delayMillis = 250L)
        val repo = repository(api) { 0L }

        val results = coroutineScope {
            listOf(
                async { repo.load(1, "ANIME") },
                async { repo.load(1, "ANIME") },
                async { repo.load(1, "ANIME") }
            ).map { it.await() }
        }

        assertEquals("three surfaces, one title, one request", 1, api.calls.get())
        results.forEach { result ->
            assertEquals(listOf(aTheme), (result as ThemeSongsFetch.Success).themes)
        }
    }

    @Test
    fun `a failed refresh keeps the stale answer and says so`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { complete(listOf(aTheme)) })
        val repo = repository(api) { now }

        repo.load(1, "ANIME")
        now += ThemeSongsRepository.FRESH_TTL_MILLIS + 1_000
        api.answer = { throw IOException("429") }

        val result = repo.load(1, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), result.themes)
        assertTrue(result.isStale)
        assertTrue(result.refreshFailed)
    }

    @Test
    fun `only a settled list with themes is a rail`() {
        assertFalse(ThemeSongsState.NotApplicable.hasThemeRail())
        assertTrue(ThemeSongsState.Loading.hasThemeRail())
        assertTrue(ThemeSongsState.Failed.hasThemeRail())
        assertFalse(ThemeSongsState.Loaded(emptyList()).hasThemeRail())
        assertTrue(ThemeSongsState.Loaded(listOf(aTheme)).hasThemeRail())
        assertTrue(
            "a stale answer with themes is still a rail",
            ThemeSongsState.Loaded(listOf(aTheme), isStale = true).hasThemeRail()
        )
    }

    @Test
    fun `the platform decides eligibility, not the page`() {
        assertFalse(themeSongsEligible("MANGA"))
        assertFalse(themeSongsEligible("manga"))
        assertTrue(themeSongsEligible("ANIME"))
        assertTrue(themeSongsEligible(null))
    }

    // ---- one identity per anime -------------------------------------------------

    /**
     * A summary opens before its type arrives (`null`), the detail arrives
     * with `ANIME`. They are one title: the repository used to key the
     * null spelling under `UNSPECIFIED` and the complete node under
     * `ANIME`, so the detail paid a second request for the answer the
     * summary had already bought - and on disk the two never met at all.
     */
    @Test
    fun `a null type and ANIME are one cache identity`() = runBlocking {
        val api = FakeApi(answer = { complete(listOf(aTheme)) })
        val repo = repository(api) { 0L }

        repo.load(9, null)
        val viaAnime = repo.load(9, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), viaAnime.themes)
        assertEquals("the detail found the summary's answer", 1, api.calls.get())

        // And the blank spelling joins them.
        repo.load(9, "")
        assertEquals(1, api.calls.get())
    }

    @Test
    fun `ANIME fetched first is found by a later null type`() = runBlocking {
        val api = FakeApi(answer = { complete(listOf(aTheme)) })
        val repo = repository(api) { 0L }

        repo.load(9, "ANIME")
        val viaNull = repo.load(9, null) as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), viaNull.themes)
        assertEquals(1, api.calls.get())
    }

    @Test
    fun `simultaneous null-type and ANIME loads share one request`() = runBlocking {
        val api = FakeApi(answer = { complete(listOf(aTheme)) }, delayMillis = 250L)
        val repo = repository(api) { 0L }

        coroutineScope {
            val a = async { repo.load(3, null) }
            val b = async { repo.load(3, "ANIME") }
            a.await()
            b.await()
        }
        assertEquals("one title, one request, whichever type arrived first", 1, api.calls.get())
    }

    // ---- partial answers ---------------------------------------------------------

    /**
     * A partial answer with themes is shown and flagged - and filed
     * nowhere. The next load asks again rather than serving the partial
     * as though it were the seven-day truth: harden a resolver failure
     * into the cache and the missing themes stay missing for a week.
     */
    @Test
    fun `a partial answer is shown flagged and is never cached`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { partial(listOf(aTheme)) })
        val repo = repository(api) { now }

        val shown = repo.load(5, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), shown.themes)
        assertTrue("the page must be able to say this is incomplete", shown.isPartial)

        val again = repo.load(5, "ANIME") as ThemeSongsFetch.Success
        assertTrue(again.isPartial)
        assertEquals("a partial is re-asked, not served from cache", 2, api.calls.get())
        assertNull(repo.cached(5, "ANIME"))
    }

    /**
     * Over a complete cache a partial refresh changes nothing: the
     * complete answer stays, flagged as a failed refresh, and only a
     * later complete answer replaces it.
     */
    @Test
    fun `a partial refresh never overwrites a complete cached answer`() = runBlocking {
        var now = 0L
        val api = FakeApi(answer = { complete(listOf(aTheme)) })
        val repo = repository(api) { now }

        repo.load(5, "ANIME")
        now += ThemeSongsRepository.FRESH_TTL_MILLIS + 1_000
        val other = aTheme.copy(slug = "OP2")
        api.answer = { partial(listOf(other)) }

        val duringPartial = repo.load(5, "ANIME") as ThemeSongsFetch.Success
        assertEquals("the complete answer survives a partial refresh", listOf(aTheme), duringPartial.themes)
        assertTrue(duringPartial.refreshFailed)
        assertFalse(duringPartial.isPartial)

        now += 1_000
        api.answer = { complete(listOf(other)) }
        val replaced = repo.load(5, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(other), replaced.themes)
        assertFalse(replaced.refreshFailed)
    }

    /** A partial carrying no usable themes is a failure, not an empty page. */
    @Test
    fun `a partial with no themes and no cache is a failure`() = runBlocking {
        val api = FakeApi(answer = { partial(emptyList()) })
        val repo = repository(api) { 0L }

        assertEquals(ThemeSongsFetch.Failure, repo.load(5, "ANIME"))
    }
}
