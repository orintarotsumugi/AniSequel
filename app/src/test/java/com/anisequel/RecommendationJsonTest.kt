package com.anisequel

import com.anisequel.data.network.RecommendationCandidateData
import com.anisequel.data.network.RecommendationTagCollectionData
import com.anisequel.data.repository.toRecommendationDataset
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two GraphQL envelopes the local pipeline adds.
 *
 * They are deliberately thin: the only job is to decode AniList's own Media
 * nodes without inventing a score. A missing optional field must not fail the
 * page, and the mapper must carry the fields the engine measures.
 */
class RecommendationJsonTest {

    private val moshi: Moshi = Moshi.Builder().build()

    @Test
    fun `a candidate page decodes AniList media and carries the mapping fields`() {
        val json = """
            {
              "Page": {
                "media": [{
                  "id": 2,
                  "type": "ANIME",
                  "title": {"romaji": "Candidate", "english": "Candidate EN", "native": "候補"},
                  "format": "TV",
                  "status": "FINISHED",
                  "episodes": 12,
                  "season": "WINTER",
                  "seasonYear": 2025,
                  "averageScore": 84,
                  "meanScore": 80,
                  "popularity": 1000,
                  "genres": ["Action", "Fantasy"],
                  "tags": [
                    {"name": "Magic", "rank": 90, "isMediaSpoiler": false},
                    {"name": "Hidden", "rank": 90, "isMediaSpoiler": true}
                  ],
                  "studios": {"edges": [
                    {"isMain": true, "node": {"id": 1, "name": "MAPPA"}},
                    {"isMain": false, "node": {"id": 2, "name": "Publisher"}}
                  ]},
                  "source": "MANGA",
                  "isAdult": false,
                  "countryOfOrigin": "JP",
                  "bannerImage": "https://example.test/banner.png",
                  "description": "A synopsis.",
                  "siteUrl": "https://anilist.co/anime/2",
                  "coverImage": {"extraLarge": "https://example.test/cover.png"},
                  "mediaListEntry": {"status": "PLANNING", "progress": 0}
                }]
              }
            }
        """.trimIndent()

        val data = moshi.adapter(RecommendationCandidateData::class.java).fromJson(json)!!
        val node = data.page!!.media.single()
        val anime = node.toRecommendationDataset()

        assertEquals("Candidate EN", anime.title)
        assertEquals("TV", anime.type)
        assertEquals(84.0, anime.score ?: 0.0, 0.0001)
        assertEquals(listOf("Action", "Fantasy"), anime.genres)
        assertEquals(listOf("Magic"), anime.tags)
        assertEquals(listOf("MAPPA"), anime.studios)
        assertEquals("PLANNING", anime.libraryStatus)
        assertEquals("JP", anime.countryOfOrigin)
        assertEquals("https://example.test/banner.png", anime.bannerImage)
        assertEquals("A synopsis.", anime.synopsis)
        assertEquals("AniList", anime.dataSource)
        assertFalse(anime.isAdult)
    }

    @Test
    fun `a sparse candidate still decodes into documented defaults`() {
        val json = """{"Page": {"media": [{"id": 4, "title": {"romaji": "Minimal"}}]}}"""

        val data = moshi.adapter(RecommendationCandidateData::class.java).fromJson(json)!!
        val anime = data.page!!.media.single().toRecommendationDataset()

        assertEquals(4, anime.id)
        assertEquals("Minimal", anime.title)
        assertNull(anime.score)
        assertNull(anime.coverImage)
        assertTrue(anime.genres.isEmpty())
        assertTrue(anime.tags.isEmpty())
        assertFalse(anime.isAdult)
    }

    @Test
    fun `an empty page is a valid answer`() {
        val data = moshi.adapter(RecommendationCandidateData::class.java)
            .fromJson("""{"Page": {"media": []}}""")!!

        assertTrue(data.page!!.media.isEmpty())
    }

    @Test
    fun `the tag envelope decodes AniList's rank and adult flag`() {
        val json = """
            {"MediaTagCollection": [
              {"name": "Magic", "rank": 90, "isAdult": false},
              {"name": "Nsfw Tag", "rank": 10, "isAdult": true}
            ]}
        """.trimIndent()

        val data = moshi.adapter(RecommendationTagCollectionData::class.java).fromJson(json)!!

        assertEquals(2, data.tags.size)
        assertEquals("Magic", data.tags.first().name)
        assertEquals(90, data.tags.first().rank)
        assertTrue(data.tags.last().isAdult)
    }
}
