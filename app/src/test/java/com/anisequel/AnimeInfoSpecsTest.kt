package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRanking
import com.anisequel.data.model.MediaTag
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.RelationKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests verifying data integrity for the Anime Info & Specs tab.
 */
class AnimeInfoSpecsTest {

    @Test
    fun `native title is preserved for Japanese script display`() {
        val entry = MissedSequel(
            parentId = 1,
            parentTitle = "Parent Show",
            relationType = RelationKind.SEQUEL.apiValue,
            sequelMedia = MediaNode(
                id = 2,
                title = MediaTitle(
                    english = "Attack on Titan Final Season",
                    romaji = "Shingeki no Kyojin The Final Season",
                    native = "進撃の巨人 The Final Season"
                )
            )
        )

        assertEquals("進撃の巨人 The Final Season", entry.nativeTitle)
        assertEquals("Shingeki no Kyojin The Final Season", entry.romajiTitle)
        assertEquals("Attack on Titan Final Season", entry.englishTitle)
    }

    @Test
    fun `rankings are surfaced with rank numbers and context`() {
        val rankings = listOf(
            MediaRanking(id = 1, rank = 1, context = "Highest Rated All Time"),
            MediaRanking(id = 2, rank = 5, context = "Popular 2024")
        )
        val entry = MissedSequel(
            parentId = 1,
            parentTitle = "Parent Show",
            relationType = RelationKind.SEQUEL.apiValue,
            sequelMedia = MediaNode(
                id = 2,
                rankings = rankings
            )
        )

        assertEquals(2, entry.rankings.size)
        assertEquals("#1 Highest Rated All Time", entry.topRanking)
    }

    @Test
    fun `thematic tags maintain rank percentages and exclude spoiler tags`() {
        val tags = listOf(
            MediaTag(id = 1, name = "Action", rank = 95, isMediaSpoiler = false),
            MediaTag(id = 2, name = "Secret Plot", rank = 90, isMediaSpoiler = true),
            MediaTag(id = 3, name = "Sci-Fi", rank = 80, isMediaSpoiler = false)
        )
        val entry = MissedSequel(
            parentId = 1,
            parentTitle = "Parent Show",
            relationType = RelationKind.SEQUEL.apiValue,
            sequelMedia = MediaNode(
                id = 2,
                tags = tags
            )
        )

        assertEquals(listOf("Action", "Sci-Fi"), entry.topTags)
    }
}
