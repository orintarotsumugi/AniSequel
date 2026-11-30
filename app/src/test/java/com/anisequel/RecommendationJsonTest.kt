package com.anisequel

import com.anisequel.data.network.RecommendationAnimeDto
import com.anisequel.data.network.RecommendationFiltersDto
import com.anisequel.data.network.RecommendationResponseDto
import com.anisequel.data.network.toDomain
import com.anisequel.data.network.toRequest
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationSettings
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wire format, in both directions.
 *
 * The dataset is collected nightly and its rows legitimately miss fields — a score
 * that was never computed, a cover that failed to download, a provider column added
 * after the first sync. A payload missing any of them must decode into the engine's
 * model with a documented default rather than failing the whole page.
 */
class RecommendationJsonTest {

    private val moshi: Moshi = Moshi.Builder().build()

    @Test
    fun `a full payload decodes every field the card and engine use`() {
        val json = """
            {
              "target": {"anime_id": 1, "title": "Seed", "genres": ["Action"], "tags": ["Magic"]},
              "items": [{
                "anime_id": 2,
                "title": "Candidate",
                "english_title": "Candidate EN",
                "japanese_title": "候補",
                "cover_image": "https://example.test/cover.png",
                "banner_image": "https://example.test/banner.png",
                "type": "TV",
                "episodes": 12,
                "status": "FINISHED",
                "source": "MANGA",
                "season": "WINTER",
                "season_year": 2025,
                "studios": ["MAPPA"],
                "genres": ["Action", "Fantasy"],
                "tags": ["Magic"],
                "rating": "pg_13",
                "score": 84.5,
                "popularity": 1000,
                "members": 2000,
                "country_of_origin": "JP",
                "is_adult": false,
                "data_source": "anilist",
                "synopsis": "A synopsis.",
                "site_url": "https://anilist.co/anime/2"
              }],
              "total": 5,
              "offset": 0,
              "dataset_version": "2026-11-29"
            }
        """.trimIndent()

        val response = moshi.adapter(RecommendationResponseDto::class.java).fromJson(json)!!

        assertEquals(5, response.total)
        assertEquals("2026-11-29", response.datasetVersion)
        assertEquals("Seed", response.target.title)
        assertEquals(listOf("Action", "Fantasy"), response.items.single().genres)

        val anime = response.items.single().toDomain()
        assertEquals(2, anime.id)
        assertEquals("Candidate", anime.title)
        assertEquals("Candidate EN", anime.englishTitle)
        assertEquals("TV", anime.type)
        assertEquals(12, anime.episodes)
        assertEquals("MANGA", anime.source)
        assertEquals(2025, anime.seasonYear)
        assertEquals(listOf("MAPPA"), anime.studios)
        assertEquals(84.5, anime.score ?: 0.0, 0.0001)
        assertEquals("anilist", anime.dataSource)
        assertFalse(anime.isAdult)
    }

    @Test
    fun `missing optional fields decode into documented defaults`() {
        val json = """{"anime_id": 3, "title": "Minimal", "items": [{"anime_id": 4}]}"""

        val response = moshi.adapter(RecommendationResponseDto::class.java).fromJson(json)!!

        val anime = response.items.single().toDomain()
        assertEquals(4, anime.id)
        assertEquals("", anime.title)
        assertNull(anime.score)
        assertNull(anime.coverImage)
        assertTrue(anime.genres.isEmpty())
        assertTrue(anime.tags.isEmpty())
        assertFalse(anime.isAdult)
        assertEquals(0, response.total)
    }

    @Test
    fun `filters decode with every list optional`() {
        val json = """{"genres": ["Action"], "years": [2025, 2020]}"""

        val filters = moshi.adapter(RecommendationFiltersDto::class.java).fromJson(json)!!

        assertEquals(listOf("Action"), filters.genres)
        assertTrue(filters.tags.isEmpty())
        assertTrue(filters.dataSources.isEmpty())
        assertEquals(listOf(2025, 2020), filters.years)
    }

    @Test
    fun `a seed request omits the taste fields and carries its filters`() {
        // The profile's own `excludedGenres` is what `toFilters()` folds in: a
        // narrowing set on `filters` alone is replaced, which is why an exclusion
        // has one home in the profile.
        val query = RecommendationProfile(
            mode = RecommendationMode.SEED,
            genres = setOf("Action"),
            excludedGenres = setOf("Ecchi"),
            filters = RecommendationFilters(types = setOf("TV"))
        ).copy(
            settings = RecommendationSettings(limit = 20)
        ).toQuery().copy(seedAnimeId = 42)

        val json = moshi.adapter(com.anisequel.data.network.RecommendationRequestDto::class.java)
            .toJson(query.toRequest())

        assertTrue(json.contains("\"seed_anime_id\":42"))
        assertTrue(json.contains("\"exclude_genres\":[\"Ecchi\"]"))
        assertTrue(json.contains("\"types\":[\"TV\"]"))
        assertTrue(json.contains("\"limit\":20"))
        assertTrue(json.contains("\"sort\":\"similarity\""))
    }

    @Test
    fun `a taste request omits the seed id`() {
        val query = RecommendationProfile(
            mode = RecommendationMode.TASTE,
            genres = setOf("Action"),
            tags = setOf("Magic")
        ).toQuery()

        val json = moshi.adapter(com.anisequel.data.network.RecommendationRequestDto::class.java)
            .toJson(query.toRequest())

        val request = query.toRequest()
        assertFalse(json.contains("seed_anime_id"))
        assertTrue(json.contains("\"genres\":[\"Action\"]"))
        assertTrue(json.contains("\"tags\":[\"Magic\"]"))
        // A selected chip is both the taste target and a narrowing filter; the
        // contract in docs/recommendation-api.md asks for it in both places.
        assertEquals(listOf("Action"), request.filters.genres)
        assertEquals(listOf("Magic"), request.filters.tags)
    }

    @Test
    fun `a row without an anime id still decodes`() {
        val json = """{"title": "No id"}"""

        val dto = moshi.adapter(RecommendationAnimeDto::class.java).fromJson(json)!!

        assertEquals(0, dto.animeId)
        assertEquals("No id", dto.title)
    }
}
