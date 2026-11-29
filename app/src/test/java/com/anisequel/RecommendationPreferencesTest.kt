package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationSettings
import com.anisequel.domain.recommend.RecommendationSort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the recommendation page remembers.
 *
 * One document, written on Apply: the whole profile comes back or none of it does.
 * A half-restored profile — a seed from one visit beside genres from another — is
 * the failure this shape exists to prevent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecommendationPreferencesTest {

    private fun preferences(): RecommendationPreferences =
        RecommendationPreferences(ApplicationProvider.getApplicationContext<Context>())

    @Before
    fun clearStoredPreferences() = runTest {
        preferences().clear()
    }

    @Test
    fun `the default profile is empty with the reference defaults`() = runTest {
        val profile = preferences().load()

        assertEquals(RecommendationMode.TASTE, profile.mode)
        assertNull(profile.seed)
        assertTrue(profile.genres.isEmpty())
        assertTrue(profile.tags.isEmpty())
        assertEquals(60.0, profile.settings.minScore, 0.0001)
        assertEquals(30.0, profile.settings.minSimilarityPercentage, 0.0001)
        assertEquals(10, profile.settings.limit)
        assertTrue(profile.settings.excludeSequels)
    }

    @Test
    fun `a taste profile survives a round trip`() = runTest {
        val preferences = preferences()
        val profile = RecommendationProfile(
            mode = RecommendationMode.TASTE,
            genres = setOf("Action", "Fantasy"),
            tags = setOf("Magic"),
            excludedGenres = setOf("Ecchi"),
            filters = RecommendationFilters(
                types = setOf("TV"),
                years = setOf(2025),
                studios = setOf("MAPPA"),
                minPopularity = 10_000
            ),
            settings = RecommendationSettings(
                minScore = 70.0,
                minSimilarityPercentage = 50.0,
                limit = 20,
                excludeSequels = false,
                sort = RecommendationSort.SCORE
            )
        )

        preferences.save(profile)
        val restored = preferences.load()

        assertEquals(RecommendationMode.TASTE, restored.mode)
        assertEquals(setOf("Action", "Fantasy"), restored.genres)
        assertEquals(setOf("Magic"), restored.tags)
        assertEquals(setOf("Ecchi"), restored.excludedGenres)
        assertEquals(setOf("TV"), restored.filters.types)
        assertEquals(setOf(2025), restored.filters.years)
        assertEquals(setOf("MAPPA"), restored.filters.studios)
        assertEquals(10_000, restored.filters.minPopularity)
        assertEquals(70.0, restored.settings.minScore, 0.0001)
        assertEquals(20, restored.settings.limit)
        assertFalse(restored.settings.excludeSequels)
        assertEquals(RecommendationSort.SCORE, restored.settings.sort)
    }

    @Test
    fun `a seed profile keeps the title it was measured against`() = runTest {
        val preferences = preferences()
        val seed = DatasetAnime(
            id = 176496,
            title = "Ore dake Level Up na Ken",
            englishTitle = "Solo Leveling",
            coverImage = "https://example.test/cover.png",
            genres = listOf("Action", "Fantasy"),
            tags = listOf("Dungeon"),
            score = 84.0,
            type = "TV",
            episodes = 12
        )

        preferences.save(RecommendationProfile(mode = RecommendationMode.SEED, seed = seed))
        val restored = preferences.load()

        assertEquals(RecommendationMode.SEED, restored.mode)
        assertEquals(176496, restored.seed?.id)
        assertEquals("Ore dake Level Up na Ken", restored.seed?.title)
        assertEquals(listOf("Action", "Fantasy"), restored.seed?.genres)
        assertEquals(84.0, restored.seed?.score ?: 0.0, 0.0001)
    }

    @Test
    fun `clear forgets the stored profile`() = runTest {
        val preferences = preferences()
        preferences.save(RecommendationProfile(genres = setOf("Action")))

        preferences.clear()

        assertTrue(preferences.load().genres.isEmpty())
    }

    @Test
    fun `the flow emits the saved profile`() = runTest {
        val preferences = preferences()
        preferences.save(RecommendationProfile(tags = setOf("Isekai")))

        assertEquals(setOf("Isekai"), preferences.profile.first().tags)
    }

    @Test
    fun `a corrupt document falls back to the defaults instead of throwing`() = runTest {
        // The decoder is the whole failure boundary: a file written by an
        // incompatible build must not take the screen down while restoring a draft.
        val profile = preferences().decode("{not json")

        assertEquals(RecommendationMode.TASTE, profile.mode)
        assertTrue(profile.genres.isEmpty())
    }

    @Test
    fun `an unknown mode or sort string falls back to its default`() = runTest {
        val profile = preferences().decode(
            """{"mode":"SOMETHING_NEW","settings":{"sort":"SIDEWAYS"}}"""
        )

        assertEquals(RecommendationMode.TASTE, profile.mode)
        assertEquals(RecommendationSort.SIMILARITY, profile.settings.sort)
    }
}
