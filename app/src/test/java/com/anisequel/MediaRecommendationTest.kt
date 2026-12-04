package com.anisequel

import com.anisequel.data.model.MediaDetailData
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRecommendation
import com.anisequel.data.model.MediaRecommendationConnection
import com.anisequel.data.model.MediaRecommendationsData
import com.anisequel.ui.components.detail.info.aniListRecommendationNodes
import com.anisequel.ui.components.detail.info.aniListRecommendations
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The AniList Recommendation connection on a detail response.
 *
 * The edge carries a [MediaNode], like the relations connection already does;
 * this pins the decode, the detail merge and the namespace filter the one Nova
 * row depends on. That row used to be anime-only because the local shelves beside
 * it were; the API connection supports both namespaces.
 */
class MediaRecommendationTest {

    private val moshi: Moshi = Moshi.Builder().build()

    @Test
    fun `a detail response decodes AniList recommendations`() {
        val json = """
            {
              "Media": {
                "id": 1,
                "type": "ANIME",
                "recommendations": {
                  "nodes": [{
                    "rating": 42,
                    "mediaRecommendation": {
                      "id": 2,
                      "type": "ANIME",
                      "title": {"romaji": "Recommended", "english": "Recommended EN"},
                      "format": "TV",
                      "seasonYear": 2024,
                      "averageScore": 86,
                      "coverImage": {"extraLarge": "https://example.test/cover.png"},
                      "isAdult": false
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val data = moshi.adapter(MediaDetailData::class.java).fromJson(json)!!
        val recommendation = data.media!!.recommendations!!.nodes!!.single()
        val media = recommendation.mediaRecommendation!!

        assertEquals(42, recommendation.rating)
        assertEquals(2, media.id)
        assertEquals("ANIME", media.type)
        assertEquals("Recommended EN", media.title?.displayTitle)
        assertEquals("TV", media.format)
        assertEquals(2024, media.seasonYear)
        assertEquals(86, media.averageScore)
        assertEquals("https://example.test/cover.png", media.coverImage?.extraLarge)
        assertFalse(media.isAdult)
    }

    @Test
    fun `a paged recommendation response decodes its has-next signal`() {
        val json = """
            {
              "Media": {
                "id": 1,
                "recommendations": {
                  "pageInfo": {"hasNextPage": true},
                  "nodes": [{
                    "rating": 42,
                    "mediaRecommendation": {
                      "id": 2,
                      "type": "ANIME",
                      "title": {"romaji": "Recommended"}
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val data = moshi.adapter(MediaRecommendationsData::class.java).fromJson(json)!!
        val connection = data.media!!.recommendations!!

        assertTrue(connection.pageInfo?.hasNextPage == true)
        assertEquals(2, connection.nodes!!.single().mediaRecommendation!!.id)
    }

    @Test
    fun `page two obeys the same namespace and adult rules as page one`() {
        val media = MediaNode(id = 1, type = "ANIME")
        val pageTwo = listOf(
            MediaRecommendation(rating = 9, mediaRecommendation = MediaNode(id = 2, type = "ANIME")),
            MediaRecommendation(rating = 8, mediaRecommendation = MediaNode(id = 3, type = "MANGA")),
            MediaRecommendation(rating = 7, mediaRecommendation = MediaNode(id = 1, type = "ANIME")),
            MediaRecommendation(rating = 6, mediaRecommendation = MediaNode(id = 4, type = "ANIME", isAdult = true)),
            MediaRecommendation(rating = 5, mediaRecommendation = MediaNode(id = 2, type = "ANIME"))
        )

        val items = media.aniListRecommendationNodes(pageTwo)

        assertEquals(listOf(2), items.map { it.id })
    }

    @Test
    fun `a title without recommendations leaves the connection null`() {
        val data = moshi.adapter(MediaDetailData::class.java)
            .fromJson("""{"Media": {"id": 1, "type": "ANIME"}}""")!!

        assertNull(data.media!!.recommendations)
    }

    @Test
    fun `the row keeps anime and drops the current title, manga and adult edges`() {
        val recommendations = MediaRecommendationConnection(
            nodes = listOf(
                MediaRecommendation(
                    rating = 1,
                    mediaRecommendation = MediaNode(id = 4, type = "ANIME")
                ),
                MediaRecommendation(
                    rating = 9,
                    mediaRecommendation = MediaNode(id = 2, type = "ANIME")
                ),
                MediaRecommendation(
                    rating = 20,
                    mediaRecommendation = MediaNode(id = 3, type = "MANGA")
                ),
                MediaRecommendation(
                    rating = 30,
                    mediaRecommendation = MediaNode(id = 5, type = "ANIME", isAdult = true)
                ),
                MediaRecommendation(
                    rating = 8,
                    mediaRecommendation = MediaNode(id = 2, type = "ANIME")
                )
            )
        )
        val media = MediaNode(id = 1, type = "ANIME", recommendations = recommendations)

        val items = media.aniListRecommendations()

        assertEquals(listOf(2, 4), items.map { it.id })
    }

    @Test
    fun `a manga page keeps manga and drops anime and adult edges`() {
        val recommendations = MediaRecommendationConnection(
            nodes = listOf(
                MediaRecommendation(
                    rating = 20,
                    mediaRecommendation = MediaNode(id = 4, type = "ANIME")
                ),
                MediaRecommendation(
                    rating = 9,
                    mediaRecommendation = MediaNode(id = 2, type = "MANGA")
                ),
                MediaRecommendation(
                    rating = 40,
                    mediaRecommendation = MediaNode(id = 5, type = "MANGA", isAdult = true)
                ),
                MediaRecommendation(
                    rating = 8,
                    mediaRecommendation = MediaNode(id = 2, type = "MANGA")
                )
            )
        )
        val media = MediaNode(id = 1, type = "MANGA", recommendations = recommendations)

        val items = media.aniListRecommendations()

        assertEquals(listOf(2), items.map { it.id })
    }

    @Test
    fun `withDetail carries the recommendation connection from the detail answer`() {
        val connection = MediaRecommendationConnection(
            nodes = listOf(
                MediaRecommendation(
                    rating = 7,
                    mediaRecommendation = MediaNode(id = 2, type = "ANIME")
                )
            )
        )
        val summary = MediaNode(id = 1, type = "ANIME")
        val detail = MediaNode(id = 1, type = "ANIME", recommendations = connection)

        val merged = summary.withDetail(detail)

        assertTrue(merged.recommendations === connection)
        assertEquals(2, merged.recommendations!!.nodes!!.single().mediaRecommendation!!.id)
    }
}