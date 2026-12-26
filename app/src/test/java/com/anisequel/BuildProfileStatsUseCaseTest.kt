package com.anisequel

import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaImage
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.UserFormatStatistic
import com.anisequel.data.model.UserPersonNode
import com.anisequel.data.model.UserScoreStatistic
import com.anisequel.data.model.UserStaffStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.data.model.UserStudioStatistic
import com.anisequel.data.model.UserVoiceActorStatistic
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
    fun `three-point scores convert to exact hundred-point values`() {
        val stats = useCase(
            animeStats = AnimeStats(scores = listOf(UserScoreStatistic(score = 3, count = 1))),
            scoreFormat = "POINT_3"
        )

        assertEquals("100", stats.anime.scoreChart(StatsMetric.COUNT, StatsMediaType.ANIME).single().label)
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

    @Test
    fun `people rows keep their identity and portrait for the avatar cards`() {
        val stats = useCase(
            animeStats = AnimeStats(
                voiceActors = listOf(
                    UserVoiceActorStatistic(
                        voiceActor = UserPersonNode(
                            id = 2,
                            name = PersonName(full = "Quiet Actor"),
                            image = MediaImage(large = "https://img/large-2.png")
                        ),
                        count = 1
                    ),
                    UserVoiceActorStatistic(
                        voiceActor = UserPersonNode(
                            id = 1,
                            name = PersonName(full = "Busy Actor"),
                            image = MediaImage(
                                large = "https://img/large-1.png",
                                medium = "https://img/medium-1.png"
                            )
                        ),
                        count = 5
                    )
                ),
                staff = listOf(
                    UserStaffStatistic(
                        staff = UserPersonNode(
                            id = 10,
                            name = PersonName(full = "Staff Member"),
                            image = MediaImage(medium = "https://img/medium-10.png")
                        ),
                        count = 3
                    )
                ),
                studios = listOf(
                    UserStudioStatistic(
                        studio = StudioNode(id = 20, name = "Studio Name"),
                        count = 4
                    )
                )
            )
        )

        val actors = stats.anime.voiceActorPeople(StatsMetric.COUNT, StatsMediaType.ANIME)
        assertEquals(listOf("Busy Actor", "Quiet Actor"), actors.map { it.label })
        assertEquals(listOf(1, 2), actors.map { it.id })
        assertEquals(listOf(5, 1), actors.map { it.value })
        // Large wins over medium; no image on a studio row because AniList
        // exposes no studio logo in the statistic node.
        assertEquals("https://img/large-1.png", actors.first().imageUrl)
        assertEquals(1f, actors.first().share, 0.0001f)

        val staff = stats.anime.staffPeople(StatsMetric.COUNT, StatsMediaType.ANIME).single()
        assertEquals(10, staff.id)
        assertEquals("https://img/medium-10.png", staff.imageUrl)

        val studio = stats.anime.studioPeople(StatsMetric.COUNT, StatsMediaType.ANIME).single()
        assertEquals(20, studio.id)
        assertEquals(null, studio.imageUrl)
    }
}
