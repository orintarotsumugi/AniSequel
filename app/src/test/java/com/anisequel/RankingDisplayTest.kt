package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRanking
import com.anisequel.data.model.displayRankings
import com.anisequel.data.model.rankLabel
import com.anisequel.data.model.topRankingLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class RankingDisplayTest {

    private fun node(rankings: List<MediaRanking>) = MediaNode(id = 1, rankings = rankings)

    @Test
    fun `year and season rankings with the same context are told apart by their scope`() {
        val media = node(
            listOf(
                MediaRanking(rank = 67, type = "RATED", context = "highest rated all time", allTime = true),
                MediaRanking(rank = 1, type = "POPULAR", context = "most popular all time", allTime = true),
                MediaRanking(rank = 2, type = "RATED", context = "highest rated", year = 2013),
                MediaRanking(rank = 1, type = "POPULAR", context = "most popular", year = 2013),
                MediaRanking(rank = 1, type = "RATED", context = "highest rated", year = 2013, season = "SPRING"),
                MediaRanking(rank = 1, type = "POPULAR", context = "most popular", year = 2013, season = "SPRING")
            )
        )

        assertEquals(
            listOf(
                "#67 highest rated all time",
                "#1 most popular all time",
                "#1 highest rated · Spring 2013",
                "#1 most popular · Spring 2013",
                "#2 highest rated · 2013",
                "#1 most popular · 2013"
            ),
            media.displayRankings.map { it.rankLabel }
        )
        assertEquals("#67 highest rated all time", media.topRankingLabel)
    }

    @Test
    fun `order is decided by scope and type not by the provider's order`() {
        val media = node(
            listOf(
                MediaRanking(rank = 1, type = "POPULAR", context = "most popular", year = 2020),
                MediaRanking(rank = 3, type = "POPULAR", context = "most popular all time", allTime = true),
                MediaRanking(rank = 111, type = "RATED", context = "highest rated all time", allTime = true)
            )
        )

        assertEquals(listOf(111, 3, 1), media.displayRankings.map { it.rank })
        assertEquals("#111 highest rated all time", media.topRankingLabel)
    }

    @Test
    fun `a context that already states its scope is printed unchanged`() {
        assertEquals(
            "#8 Most Popular 2023",
            MediaRanking(rank = 8, context = "Most Popular 2023", year = 2023).rankLabel
        )
        assertEquals(
            "#1 Highest Rated All Time",
            MediaRanking(rank = 1, context = "Highest Rated All Time", allTime = true).rankLabel
        )
        assertEquals(
            "#7 Highest Rated",
            MediaRanking(rank = 7, context = "Highest Rated").rankLabel
        )
    }

    @Test
    fun `an all-time ranking whose context omits it gains the scope`() {
        assertEquals(
            "#24 highest rated · all time",
            MediaRanking(rank = 24, type = "RATED", context = "highest rated", allTime = true).rankLabel
        )
    }

    @Test
    fun `a blank context falls back to Ranked and still carries its scope`() {
        assertEquals(
            "#3 Ranked · 2020",
            MediaRanking(rank = 3, context = null, year = 2020).rankLabel
        )
        assertEquals(
            "#5 Ranked · Fall 2020",
            MediaRanking(rank = 5, context = "  ", year = 2020, season = "FALL").rankLabel
        )
    }

    @Test
    fun `rankings without a rank are dropped and duplicate scopes collapse`() {
        val media = node(
            listOf(
                MediaRanking(rank = null, type = "RATED", context = "highest rated", year = 2013),
                MediaRanking(rank = 9, type = "RATED", context = "highest rated", year = 2013),
                MediaRanking(rank = 4, type = "RATED", context = "highest rated", year = 2013)
            )
        )

        assertEquals(listOf(9), media.displayRankings.map { it.rank })
        assertEquals(null, node(listOf(MediaRanking(rank = null, context = "x"))).topRankingLabel)
    }
}
