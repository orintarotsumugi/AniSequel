package com.anisequel

import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.ThemeSongsRepository
import com.anisequel.data.repository.themeSongsEligible
import com.anisequel.ui.components.detail.info.ThemeSongsState
import com.anisequel.ui.components.detail.info.hasThemeRail
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        var answer: () -> List<AnimeTheme>,
        var delayMillis: Long = 0L
    ) : AnimeThemesApi() {
        val calls = AtomicInteger(0)

        override suspend fun themes(anilistId: Int): List<AnimeTheme> {
            calls.incrementAndGet()
            if (delayMillis > 0) delay(delayMillis)
            return answer()
        }
    }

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
        val api = FakeApi(answer = { emptyList() })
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

        api.answer = { listOf(aTheme) }
        val retried = repo.load(1, "ANIME", forceRefresh = true) as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), retried.themes)
        assertFalse(retried.refreshFailed)

        val again = repo.load(1, "ANIME") as ThemeSongsFetch.Success
        assertEquals(listOf(aTheme), again.themes)
        assertEquals("the retry's answer is the one now cached", 2, api.calls.get())
    }

    @Test
    fun `manga never reach the service and are never a failure`() = runBlocking {
        val api = FakeApi(answer = { listOf(aTheme) })
        val repo = repository(api) { 0L }

        val result = repo.load(7, "MANGA") as ThemeSongsFetch.Success
        assertTrue(result.themes.isEmpty())
        assertEquals(0, api.calls.get())
        assertEquals(null, repo.cached(7, "MANGA"))
    }

    @Test
    fun `simultaneous loads for one title share one request`() = runBlocking {
        val api = FakeApi(answer = { listOf(aTheme) }, delayMillis = 250L)
        val repo = repository(api) { 0L }

        val results = kotlinx.coroutines.coroutineScope {
            listOf(
                kotlinx.coroutines.async { repo.load(1, "ANIME") },
                kotlinx.coroutines.async { repo.load(1, "ANIME") },
                kotlinx.coroutines.async { repo.load(1, "ANIME") }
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
        val api = FakeApi(answer = { listOf(aTheme) })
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
}
