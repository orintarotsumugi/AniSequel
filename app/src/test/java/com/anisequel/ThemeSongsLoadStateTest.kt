package com.anisequel

import com.anisequel.data.model.ThemeSong
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.ThemeSongsRepository
import com.anisequel.data.repository.themeSongsEligible
import com.anisequel.ui.components.detail.info.ThemeSongsState
import com.anisequel.ui.components.detail.info.hasThemeRail
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * The theme rail's load, as the repository and the page's state machine see it.
 *
 * The rail used to be fed a plain list, so "the request timed out" and "AnimeThemes
 * has no themes for this title" arrived as the same empty answer - and the
 * repository cached the timeout as a miss, which hid the section for ten minutes
 * after the network came back. These tests ask the one question that separates
 * them: was the API called again.
 */
class ThemeSongsLoadStateTest {

 private val aSong = ThemeSong(
 label = "OP1",
 type = "OP",
 title = "Guren no Yumiya",
 videoUrl = "https://v.animethemes.moe/x.webm"
 )

 /**
 * An API that answers what the test decides, and counts the questions.
 *
 * [answers] is consumed in order and its last entry repeats, so a failure
 * followed by a success is two calls rather than a fixed script length.
 */
 private class ScriptedApi(private val answers: List<Result<List<ThemeSong>>>) : AnimeThemesApi() {
 var calls = 0
 private set

 override suspend fun themes(anilistId: Int, artworkUrl: String?): List<ThemeSong> {
 val answer = answers[minOf(calls, answers.lastIndex)]
 calls += 1
 return answer.getOrThrow()
 }
 }

 private fun repositoryFor(api: AnimeThemesApi, clock: () -> Long) =
 ThemeSongsRepository(api = api, nowMillis = clock)

 @Test
 fun `a failed request is not a title with no themes`() = runBlocking {
 val api = ScriptedApi(listOf(Result.failure(IOException("timeout"))))
 var now = 0L
 val repository = repositoryFor(api) { now }

 assertEquals(ThemeSongsFetch.Failure, repository.load(1, "ANIME", null))
 // The second ask goes back to the service. It used to be answered from the
 // cache the failure had just written, so every retry in the window
 // returned the same empty list without touching the network.
 now += 1_000L
 assertEquals(ThemeSongsFetch.Failure, repository.load(1, "ANIME", null))
 assertEquals(2, api.calls)
 }

 @Test
 fun `an answer with no themes is a success and is cached`() = runBlocking {
 val api = ScriptedApi(listOf(Result.success(emptyList())))
 var now = 0L
 val repository = repositoryFor(api) { now }

 // The service looked and found nothing: that is a real answer, not a
 // failure, and the page may draw it as a settled empty rail.
 assertEquals(ThemeSongsFetch.Success(emptyList()), repository.load(1, "ANIME", null))
 now += 60_000L
 assertEquals(ThemeSongsFetch.Success(emptyList()), repository.load(1, "ANIME", null))
 assertEquals("a miss inside its window is served from the cache", 1, api.calls)
 }

 @Test
 fun `a retry after a failure reaches the service and its answer replaces the failure`() = runBlocking {
 val api = ScriptedApi(listOf(
 Result.failure(IOException("offline")),
 Result.success(listOf(aSong))
 ))
 val repository = repositoryFor(api) { 0L }

 assertEquals(ThemeSongsFetch.Failure, repository.load(1, "ANIME", null))
 assertEquals(ThemeSongsFetch.Success(listOf(aSong)), repository.load(1, "ANIME", null))
 // Once it has succeeded the hit window applies, so the page can reopen
 // the same title without asking again.
 assertEquals(ThemeSongsFetch.Success(listOf(aSong)), repository.load(1, "ANIME", null))
 assertEquals(2, api.calls)
 }

 @Test
 fun `manga never reach the service and are never a failure`() = runBlocking {
 val api = ScriptedApi(listOf(Result.failure(IOException("should not be asked"))))
 val repository = repositoryFor(api) { 0L }

 // A manga has no themes by definition. Treating that as a failure would
 // put a retry card under every manga title page, and asking would return
 // the anime that shares its id.
 assertEquals(ThemeSongsFetch.Success(emptyList()), repository.load(7, "MANGA", null))
 assertEquals(0, api.calls)
 }

 @Test
 fun `only a settled list with cards is a rail`() {
 // Loading owns a slot because it draws a skeleton at the cards' height.
 assertTrue(ThemeSongsState.Loading.hasThemeRail())
 // A failure owns one too, because it draws the retry.
 assertTrue(ThemeSongsState.Failed.hasThemeRail())
 assertTrue(ThemeSongsState.Loaded(listOf(aSong)).hasThemeRail())
 // A settled empty answer and a manga are both "no rail", and neither may
 // leave the page its 14dp gap.
 assertFalse(ThemeSongsState.Loaded(emptyList()).hasThemeRail())
 assertFalse(ThemeSongsState.NotApplicable.hasThemeRail())
 }

 @Test
 fun `the platform decides eligibility, not the page`() {
 assertTrue(themeSongsEligible("ANIME"))
 assertFalse(themeSongsEligible("MANGA"))
 // A summary that has not carried its type yet: AnimeThemes may still be
 // asked, and the real type can withdraw the request when it arrives.
 assertTrue(themeSongsEligible(null))
 }
}
