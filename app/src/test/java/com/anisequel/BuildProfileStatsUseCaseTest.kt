package com.anisequel

import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.UserFormatStatistic
import com.anisequel.data.model.UserScoreStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.domain.usecase.BucketTally
import com.anisequel.domain.usecase.BuildProfileStatsUseCase
import com.anisequel.domain.usecase.ListInsights
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.domain.usecase.StatsMetric
import com.anisequel.domain.usecase.StatusDistribution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the Dantotsu-derived metric rules and the cached-payload fallback of
 * [BuildProfileStatsUseCase]. See THIRD_PARTY_NOTICES.md.
 */
class BuildProfileStatsUseCaseTest {

    private val useCase = BuildProfileStatsUseCase()

    @Test
    fun `anime time is hours watched and manga time is chapters read`() {
        val stats = useCase(
            animeStats = AnimeStats(
                formats = listOf(UserFormatStatistic("TV", count = 2, minutesWatched = 150L))
            ),
            mangaStats = MangaStats(
                formats = listOf(UserFormatStatistic("MANGA", count = 3, chaptersRead = 45L))
            )
        )

        // 150 minutes is 2 whole hours, matching Dantotsu's integer division.
        assertEquals(2, stats.anime.formatChart(StatsMetric.TIME, StatsMediaType.ANIME).single().count)
        assertEquals(45, stats.manga.formatChart(StatsMetric.TIME, StatsMediaType.MANGA).single().count)
    }

    @Test
    fun `mean score comes from the row and is not invented when absent`() {
        val stats = useCase(
            animeStats = AnimeStats(
                formats = listOf(UserFormatStatistic("TV", count = 4, meanScore = 84.6))
            )
        )

        assertEquals(85, stats.anime.formatChart(StatsMetric.MEAN_SCORE, StatsMediaType.ANIME).single().count)
        assertTrue(stats.anime.formatChart(StatsMetric.TIME, StatsMediaType.ANIME).isEmpty())
    }

    @Test
    fun `scores are normalised to a hundred-point scale by account format`() {
        val stats = useCase(
            animeStats = AnimeStats(scores = listOf(UserScoreStatistic(score = 8, count = 1))),
            scoreFormat = "POINT_10"
        )

        assertEquals("80", stats.anime.scoreChart(StatsMetric.COUNT, StatsMediaType.ANIME).single().label)
    }

    @Test
    fun `duplicate status tokens merge into one row`() {
        val stats = useCase(
            animeStats = AnimeStats(
                statuses = listOf(
                    UserStatusStatistic(status = "CURRENT", count = 1),
                    UserStatusStatistic(status = "CURRENT", count = 2, meanScore = 90.0)
                )
            )
        )

        val distribution = stats.anime.statusDistribution(StatsMediaType.ANIME)
        assertEquals(1, distribution.segments.size)
        assertEquals(3, distribution.total)
    }

    @Test
    fun `start years stay chronological and use the existing two-digit label`() {
        val stats = useCase(
            animeStats = AnimeStats(
                startYears = listOf(
                    UserStartYearStatistic(startYear = 2024, count = 2),
                    UserStartYearStatistic(startYear = 2021, count = 1)
                )
            )
        )

        assertEquals(
            listOf("'21", "'24"),
            stats.anime.startYearChart(StatsMetric.COUNT, StatsMediaType.ANIME).map { it.label }
        )
    }

    @Test
    fun `cached payloads fall back to legacy insights for counts`() {
        val insights = ListInsights(
            status = StatusDistribution(emptyList(), 0),
            formats = listOf(BucketTally("Tv", 4, 1f)),
            countries = emptyList(),
            scores = emptyList(),
            genres = emptyList(),
            tags = emptyList(),
            releaseYears = emptyList(),
            maxScore = 0
        )

        val stats = useCase(animeStats = AnimeStats(), insights = insights)

        assertEquals(4, stats.anime.formatChart(StatsMetric.COUNT, StatsMediaType.ANIME).single().count)
        // The legacy payload carried no minutes, so Time stays empty rather
        // than drawing a fabricated zero.
        assertTrue(stats.anime.formatChart(StatsMetric.TIME, StatsMediaType.ANIME).isEmpty())
    }
}
