package com.anisequel

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaListGroup
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTag
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.UserCountryStatistic
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserReleaseYearStatistic
import com.anisequel.data.model.UserStaffStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.data.model.UserStudioStatistic
import com.anisequel.data.model.UserTagStatistic
import com.anisequel.data.model.UserVoiceActorStatistic
import com.anisequel.data.model.UserPersonNode
import com.anisequel.domain.usecase.BuildActivityWrapUpUseCase
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.WrapUpTitle
import com.anisequel.domain.usecase.archetype
import com.anisequel.domain.usecase.buildScoreBands
import com.anisequel.domain.usecase.buildStatusInsights
import com.anisequel.domain.usecase.buildTopGenres
import com.anisequel.domain.usecase.mediaBalance
import com.anisequel.domain.usecase.milestones
import com.anisequel.ui.screens.profile.buildWrapUpShareCard
import com.anisequel.ui.screens.profile.metaLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The Wrap-Up recap's arithmetic, pinned without a device or an API.
 *
 * These are the numbers a reader trusts at a glance - active days, streaks,
 * consistency, comparison, and the lifetime leaders - so a change that quietly
 * counts zero-level days, future timestamps or duplicate buckets should fail
 * here before it reaches a screen.
 */
class BuildActivityWrapUpUseCaseTest {

    private val useCase = BuildActivityWrapUpUseCase()
    private val today = LocalDate.of(2026, 12, 25)

    private fun day(date: LocalDate, amount: Int?, level: Int? = null) = ActivityHistoryDay(
        date = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC).toInt(),
        amount = amount,
        level = level
    )

    private fun listEntry(
        id: Int,
        name: String,
        status: String? = "COMPLETED",
        progress: Int? = null,
        episodes: Int? = null,
        score: Double? = null,
        completedYear: Int? = null,
        completedMonth: Int? = null,
        completedDay: Int? = null,
        format: String = "TV"
    ) = MediaListEntryItem(
        status = status,
        score = score,
        progress = progress,
        completedAt = if (completedYear != null) {
            FuzzyDate(year = completedYear, month = completedMonth, day = completedDay)
        } else {
            null
        },
        media = MediaNode(
            id = id,
            title = MediaTitle(english = name),
            format = format,
            type = "ANIME",
            episodes = episodes
        )
    )

    private fun collection(vararg entries: MediaListEntryItem) = MediaListCollection(
        lists = listOf(
            MediaListGroup(
                name = "Completed",
                status = "COMPLETED",
                entries = entries.toList()
            )
        )
    )

    @Test
    fun `empty history has nothing to wrap up`() {
        val wrapUp = useCase(history = emptyList(), today = today)
        assertFalse(wrapUp.hasActivity)
        assertEquals(WrapUpSelection.allTime, wrapUp.defaultSelection)
        assertTrue(wrapUp.months.isEmpty())
        assertTrue(wrapUp.years.isEmpty())
        val recap = wrapUp.recap(WrapUpSelection.allTime)
        assertEquals(0, recap.totalChanges)
        assertEquals(0, recap.activeDays)
        assertTrue(recap.facts.isNotEmpty())
    }

    @Test
    fun `duplicates are summed and zero or future days ignored`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 1), 2),
                day(LocalDate.of(2026, 11, 1), 3),
                day(LocalDate.of(2026, 11, 2), 1),
                day(LocalDate.of(2026, 11, 3), 0),
                day(LocalDate.of(2026, 11, 3), null),
                day(LocalDate.of(2026, 12, 26), 9)
            ),
            today = today
        )
        assertEquals(2, wrapUp.days.size)
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(6, recap.totalChanges)
        assertEquals(2, recap.activeDays)
        assertEquals(2, recap.longestStreak)
        assertEquals(LocalDate.of(2026, 11, 1), recap.busiestDate)
        assertEquals(5, recap.busiestAmount)
        assertEquals(30, recap.daysInPeriod)
        assertEquals(2f / 30f, recap.consistency, 0.0001f)
    }

    @Test
    fun `default is latest completed month with activity`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 10, 4), 1),
                day(LocalDate.of(2026, 11, 6), 2),
                day(LocalDate.of(2026, 12, 2), 1)
            ),
            today = today
        )
        assertEquals(WrapUpSelection.month(2026, 11), wrapUp.defaultSelection)
        assertEquals(listOf(2026), wrapUp.years)
        assertEquals(
            listOf(2026 to 12, 2026 to 11, 2026 to 10),
            wrapUp.months.map { it.year to it.month }
        )
    }

    @Test
    fun `default falls back to current month when nothing is completed`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 12, 2), 1)),
            today = today
        )
        assertEquals(WrapUpSelection.month(2026, 12), wrapUp.defaultSelection)
    }

    @Test
    fun `month compares with the previous month`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 10, 4), 4),
                day(LocalDate.of(2026, 11, 2), 8)
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        val comparison = recap.comparison
        assertNotNull(comparison)
        assertEquals(4, comparison!!.previousChanges)
        assertEquals(4, comparison.deltaChanges)
        assertEquals(1f, comparison.percentChange!!, 0.0001f)
        assertTrue(comparison.hasPreviousActivity)
        assertTrue(recap.facts.any { it.icon == WrapUpFactIcon.COMPARISON })
    }

    @Test
    fun `year and all time buckets span the right ranges`() {
        val history = listOf(
            day(LocalDate.of(2025, 12, 31), 2),
            day(LocalDate.of(2026, 1, 1), 3),
            day(LocalDate.of(2026, 2, 1), 1)
        )
        val wrapUp = useCase(history = history, today = today)
        assertEquals(listOf(2026, 2025), wrapUp.years)
        val yearRecap = wrapUp.recap(WrapUpSelection.year(2026))
        assertEquals(4, yearRecap.totalChanges)
        assertEquals(2, yearRecap.activeDays)
        assertEquals(12, yearRecap.bars.size)
        assertEquals("Jan", yearRecap.bars.first().label)
        assertEquals(3, yearRecap.bars.first().changes)

        val allTime = wrapUp.recap(WrapUpSelection.allTime)
        assertEquals(6, allTime.totalChanges)
        assertEquals(3, allTime.activeDays)
        assertNull(allTime.comparison)
        assertEquals(2, allTime.bars.size)
        assertEquals("2025", allTime.bars.first().label)
    }

    @Test
    fun `month bars split into weeks and weekdays are counted`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 2),
                day(LocalDate.of(2026, 11, 2), 1)
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(5, recap.bars.size)
        assertEquals(3, recap.bars.first().changes)
        assertTrue(recap.bars.first().highlight)
        val monday = recap.weekdays.first { it.dayOfWeek == DayOfWeek.MONDAY }
        assertEquals(3, monday.changes)
        assertEquals(1, monday.activeDays)
        assertEquals(DayOfWeek.entries.size, recap.weekdays.size)
    }

    @Test
    fun `lifetime leaders come from the profile statistics`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 2),
                day(LocalDate.of(2026, 11, 3), 1)
            ),
            animeStats = AnimeStats(
                count = 42,
                episodesWatched = 300,
                minutesWatched = 7200L,
                meanScore = 82.5,
                genres = listOf(
                    UserGenreStatistic(genre = "Action", count = 10),
                    UserGenreStatistic(genre = "Drama", count = 20)
                ),
                studios = listOf(
                    UserStudioStatistic(studio = StudioNode(name = "Bones"), count = 12)
                ),
                voiceActors = listOf(
                    UserVoiceActorStatistic(
                        voiceActor = UserPersonNode(name = PersonName(full = "Aoi Yuuki")),
                        count = 8
                    )
                ),
                startYears = listOf(UserStartYearStatistic(startYear = 2019, count = 9))
            ),
            mangaStats = MangaStats(
                count = 7,
                chaptersRead = 140L,
                volumesRead = 16L,
                meanScore = 79.0
            ),
            today = today
        )
        val lifetime = wrapUp.lifetime
        assertEquals(42, lifetime.animeCount)
        assertEquals(7, lifetime.mangaCount)
        assertEquals(300, lifetime.episodesWatched)
        assertEquals(7200L, lifetime.minutesWatched)
        assertEquals(140L, lifetime.chaptersRead)
        assertEquals(82.5, lifetime.animeMeanScore!!, 0.001)
        assertEquals(79.0, lifetime.mangaMeanScore!!, 0.001)
        assertEquals("Drama", lifetime.topGenre?.name)
        assertEquals(20, lifetime.topGenre?.count)
        assertEquals("Bones", lifetime.topStudio?.name)
        assertEquals("Aoi Yuuki", lifetime.topVoiceActor?.name)
        assertEquals("2019", lifetime.topStartYear?.name)
        assertEquals(2, lifetime.activeDays)
        assertEquals(2, lifetime.longestStreak)
        assertEquals(LocalDate.of(2026, 11, 2), lifetime.firstActiveDate)
        assertEquals(LocalDate.of(2026, 11, 3), lifetime.lastActiveDate)
    }

    @Test
    fun `future selection has no elapsed days and reports not started`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 1)),
            today = today
        )
        val future = wrapUp.recap(WrapUpSelection.month(2027, 1))
        assertEquals(0, future.daysInPeriod)
        assertEquals(0, future.activeDays)
        assertEquals(0, future.totalChanges)
        assertEquals("Not started yet", future.subtitle)
        assertEquals(WrapUpPeriodType.MONTH, future.selection.type)
    }

    @Test
    fun `completed titles are filtered by completion year and month`() {
        val collection = collection(
            listEntry(1, "November Early", progress = 12, episodes = 12, score = 90.0, completedYear = 2026, completedMonth = 11, completedDay = 5),
            listEntry(2, "November Late", progress = 24, episodes = 24, score = 80.0, completedYear = 2026, completedMonth = 11, completedDay = 20),
            listEntry(3, "February", progress = 12, episodes = 12, score = 70.0, completedYear = 2026, completedMonth = 2, completedDay = 10),
            listEntry(4, "Last Year", progress = 1, episodes = 1, score = 95.0, completedYear = 2025, completedMonth = 7, completedDay = 1),
            listEntry(5, "Still Watching", status = "CURRENT", progress = 5, episodes = 12)
        )
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection,
            today = today
        )

        val year = wrapUp.recap(WrapUpSelection.year(2026))
        assertEquals(3, year.completedCount)
        assertEquals(48, year.completedEpisodes)
        assertEquals(
            listOf("November Late", "November Early", "February"),
            year.completedTitles.map { it.title }
        )

        val month = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(2, month.completedCount)
        assertEquals(36, month.completedEpisodes)
        assertEquals(listOf("November Late", "November Early"), month.completedTitles.map { it.title })

        val allTime = wrapUp.recap(WrapUpSelection.allTime)
        assertEquals(4, allTime.completedCount)
        assertEquals(49, allTime.completedEpisodes)
        assertTrue(wrapUp.years.containsAll(listOf(2026, 2025)))
        assertTrue(wrapUp.hasActivity)
        assertEquals(WrapUpSelection.month(2026, 11), wrapUp.defaultSelection)
    }

    @Test
    fun `year-only completion date counts in the year but not a month`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(1, "Year Only", progress = 4, episodes = 4, completedYear = 2024)
            ),
            today = today
        )
        assertEquals(1, wrapUp.recap(WrapUpSelection.year(2024)).completedCount)
        assertEquals(0, wrapUp.recap(WrapUpSelection.month(2024, 1)).completedCount)
        assertEquals(listOf(2024), wrapUp.years)
        assertEquals(WrapUpSelection.year(2024), wrapUp.defaultSelection)
    }

    @Test
    fun `most watched and top rated rank from the list`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(1, "Short Show", progress = 12, episodes = 12, score = 70.0, completedYear = 2026, completedMonth = 1, completedDay = 1),
                listEntry(2, "Long Current", status = "CURRENT", progress = 20, episodes = 24, score = 90.0),
                listEntry(3, "Finished Without Progress", status = "COMPLETED", progress = null, episodes = 13, score = 85.0, completedYear = 2026, completedMonth = 2, completedDay = 1),
                listEntry(4, "Unscored Marathon", status = "CURRENT", progress = 100, episodes = 100)
            ),
            today = today
        )
        val library = wrapUp.library
        assertEquals(listOf("Unscored Marathon", "Long Current", "Finished Without Progress", "Short Show"), library.mostWatched.map { it.title })
        assertEquals(listOf("Long Current", "Finished Without Progress", "Short Show"), library.topRated.map { it.title })
        assertEquals(3, library.scoredCount)
        assertEquals((70.0 + 90.0 + 85.0) / 3.0, requireNotNull(library.averageScore), 0.001)
        assertEquals(2, library.completedCount)
    }

    @Test
    fun `otaku level follows the watch-hours tiers`() {
        fun levelFor(hours: Long) = useCase(
            history = emptyList(),
            animeStats = AnimeStats(minutesWatched = hours * 60),
            today = today
        ).otakuLevel

        val newcomer = levelFor(0)
        assertEquals(1, newcomer.rank)
        assertEquals("Newcomer", newcomer.title)
        assertEquals("Weekend Watcher", newcomer.nextTitle)
        assertEquals(0f, newcomer.progress, 0.001f)

        val weekend = levelFor(10)
        assertEquals("Weekend Watcher", weekend.title)
        assertEquals(2, weekend.rank)

        val seasonal = levelFor(60)
        assertEquals("Seasonal Regular", seasonal.title)
        assertEquals(3, seasonal.rank)
        assertEquals("Binge Cadet", seasonal.nextTitle)
        assertEquals(0.1f, seasonal.progress, 0.001f)

        val legend = levelFor(3000)
        assertEquals("Living Legend", legend.title)
        assertEquals(8, legend.rank)
        assertNull(legend.nextTitle)
        assertEquals(1f, legend.progress, 0.001f)
    }

    @Test
    fun `list completion dates feed the year selector without history`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(1, "Old Watch", progress = 12, episodes = 12, completedYear = 2023, completedMonth = 5, completedDay = 3)
            ),
            today = today
        )
        assertEquals(listOf(2023), wrapUp.years)
        assertEquals(listOf(2023 to 5), wrapUp.months.map { it.year to it.month })
        assertEquals("May 2023", wrapUp.recap(WrapUpSelection.month(2023, 5)).title)
        assertEquals(1, wrapUp.recap(WrapUpSelection.month(2023, 5)).completedCount)
    }

    @Test
    fun `top genres merge duplicates drop empty rows and fall back to manga`() {
        val anime = AnimeStats(
            genres = listOf(
                UserGenreStatistic(genre = "Action", count = 4),
                UserGenreStatistic(genre = "Action", count = 6),
                UserGenreStatistic(genre = "Drama", count = 8),
                UserGenreStatistic(genre = "  ", count = 3),
                UserGenreStatistic(genre = "Zero", count = 0)
            )
        )
        val ranked = buildTopGenres(anime, null)
        assertEquals(listOf("Action" to 10, "Drama" to 8), ranked.map { it.name to it.count })

        val mangaOnly = buildTopGenres(
            animeStats = AnimeStats(genres = emptyList()),
            mangaStats = MangaStats(
                genres = listOf(
                    UserGenreStatistic(genre = "Romance", count = 5),
                    UserGenreStatistic(genre = "Fantasy", count = 9)
                )
            )
        )
        assertEquals(listOf("Fantasy", "Romance"), mangaOnly.map { it.name })
        assertTrue(buildTopGenres(null, null).isEmpty())
    }

    @Test
    fun `top genres merge anime and manga distributions case insensitively`() {
        val ranked = buildTopGenres(
            animeStats = AnimeStats(
                genres = listOf(
                    UserGenreStatistic(genre = "Action", count = 3),
                    UserGenreStatistic(genre = "Drama", count = 4)
                )
            ),
            mangaStats = MangaStats(
                genres = listOf(
                    UserGenreStatistic(genre = "action", count = 5),
                    UserGenreStatistic(genre = "Romance", count = 2)
                )
            )
        )
        // Manga used to be dropped whenever anime had any genre rows.
        assertEquals(
            listOf("Action" to 8, "Drama" to 4, "Romance" to 2),
            ranked.map { it.name to it.count }
        )
    }

    @Test
    fun `status insights merge anime and manga with a completion rate`() {
        val insights = buildStatusInsights(
            animeStats = AnimeStats(
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 6),
                    UserStatusStatistic(status = "CURRENT", count = 2),
                    UserStatusStatistic(status = "ON_HOLD", count = 1)
                )
            ),
            mangaStats = MangaStats(
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 4),
                    UserStatusStatistic(status = "PLANNING", count = 1),
                    UserStatusStatistic(status = "READING", count = 2)
                )
            ),
            titles = emptyList()
        )
        assertEquals(10, insights.statuses.first { it.name == "Completed" }.count)
        assertEquals(4, insights.statuses.first { it.name == "Watching" }.count)
        assertEquals(1, insights.statuses.first { it.name == "On-Hold" }.count)
        assertEquals(10f / 16f, insights.completionRate!!, 0.0001f)
        assertFalse(insights.statuses.any { it.name == "Zero" })
    }

    @Test
    fun `status insights fall back to list titles when statistics are absent`() {
        val insights = buildStatusInsights(
            animeStats = null,
            mangaStats = null,
            titles = listOf(
                WrapUpTitle(mediaId = 1, title = "A", status = "COMPLETED"),
                WrapUpTitle(mediaId = 2, title = "B", status = "COMPLETED"),
                WrapUpTitle(mediaId = 3, title = "C", status = "CURRENT"),
                WrapUpTitle(mediaId = 4, title = "D", status = null)
            )
        )
        assertEquals(listOf("Watching" to 1, "Completed" to 2), insights.statuses.map { it.name to it.count })
        assertEquals(2f / 3f, insights.completionRate!!, 0.0001f)

        val empty = buildStatusInsights(null, null, emptyList())
        assertTrue(empty.statuses.isEmpty())
        assertNull(empty.completionRate)
    }

    @Test
    fun `status insights fill the medium missing from statistics without double counting`() {
        val insights = buildStatusInsights(
            animeStats = AnimeStats(
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 2),
                    UserStatusStatistic(status = "CURRENT", count = 1)
                )
            ),
            mangaStats = null,
            titles = listOf(
                // Anime is already represented by statistics and must not be
                // counted again from the list rows still in memory.
                WrapUpTitle(mediaId = 1, title = "Anime Stat", status = "COMPLETED"),
                WrapUpTitle(mediaId = 101, title = "Manga List", status = "CURRENT", isManga = true)
            )
        )
        assertEquals(
            listOf("Watching" to 2, "Completed" to 2),
            insights.statuses.map { it.name to it.count }
        )
        assertEquals(2f / 4f, insights.completionRate!!, 0.0001f)
    }

    @Test
    fun `unknown status tokens are preserved by the title fallback`() {
        val insights = buildStatusInsights(
            animeStats = null,
            mangaStats = null,
            titles = listOf(
                WrapUpTitle(mediaId = 1, title = "A", status = "BINGEING")
            )
        )
        assertEquals("Bingeing", insights.statuses.single().name)
        assertEquals(1, insights.statuses.single().count)
        assertEquals(0f, insights.completionRate!!, 0.0001f)
    }

    @Test
    fun `score bands group scored entries from ten down and skip empties`() {
        val bands = buildScoreBands(
            listOf(
                WrapUpTitle(mediaId = 1, title = "A", score = 95.0),
                WrapUpTitle(mediaId = 2, title = "B", score = 90.0),
                WrapUpTitle(mediaId = 3, title = "C", score = 80.0),
                WrapUpTitle(mediaId = 4, title = "D", score = 69.0),
                WrapUpTitle(mediaId = 5, title = "E", score = 50.0),
                WrapUpTitle(mediaId = 6, title = "F", score = null)
            )
        )
        assertEquals(
            listOf("9–10" to 2, "8–8.9" to 1, "6–6.9" to 1, "Under 6" to 1),
            bands.map { it.name to it.count }
        )
        assertTrue(buildScoreBands(listOf(WrapUpTitle(mediaId = 1, title = "Unscored"))).isEmpty())
        assertTrue(buildScoreBands(emptyList()).isEmpty())
    }

    @Test
    fun `wrap up use case populates the wrapped distributions`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 3),
                    UserStatusStatistic(status = "CURRENT", count = 1)
                ),
                genres = listOf(
                    UserGenreStatistic(genre = "Comedy", count = 5),
                    UserGenreStatistic(genre = "Action", count = 9)
                )
            ),
            collection = collection(
                listEntry(1, "High", score = 92.0, completedYear = 2026, completedMonth = 11, completedDay = 1),
                listEntry(2, "Mid", score = 75.0, completedYear = 2026, completedMonth = 11, completedDay = 2)
            ),
            today = today
        )
        assertEquals(listOf("Action", "Comedy"), wrapUp.lifetime.topGenres.map { it.name })
        assertEquals("Action", wrapUp.lifetime.topGenre?.name)
        assertEquals(listOf("Watching" to 1, "Completed" to 3), wrapUp.lifetime.listStatuses.map { it.name to it.count })
        assertEquals(0.75f, wrapUp.lifetime.completionRate!!, 0.0001f)
        assertEquals(listOf("9–10" to 1, "7–7.9" to 1), wrapUp.library.scoreBands.map { it.name to it.count })
    }

    @Test
    fun `share card carries username period stats titles and breakdowns`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 4),
                day(LocalDate.of(2026, 11, 3), 2)
            ),
            animeStats = AnimeStats(
                minutesWatched = 600L,
                episodesWatched = 24,
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 2),
                    UserStatusStatistic(status = "CURRENT", count = 2)
                ),
                genres = listOf(
                    UserGenreStatistic(genre = "Action", count = 10),
                    UserGenreStatistic(genre = "Drama", count = 4)
                )
            ),
            collection = collection(
                listEntry(1, "First Finish", progress = 12, episodes = 12, score = 90.0, completedYear = 2026, completedMonth = 11, completedDay = 5),
                listEntry(2, "Second Finish", progress = 24, episodes = 24, score = 80.0, completedYear = 2026, completedMonth = 11, completedDay = 20)
            ),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.month(2026, 11),
            username = "@Rin"
        )
        assertEquals("Rin", card.username)
        assertEquals("November 2026", card.periodTitle)
        assertEquals("6", card.heroValue)
        assertEquals("list changes", card.heroLabel)
        assertEquals(
            listOf("Active days" to "2", "Longest streak" to "2 days", "Consistency" to "7%", "Completed" to "2"),
            card.stats.map { it.label to it.value }
        )
        assertEquals("Watched in November 2026", card.topTitlesHeading)
        assertEquals(listOf("Second Finish", "First Finish"), card.topTitles.map { it.title })
        assertEquals("8/10", card.topTitles.first().trailing)
        assertEquals(listOf("Action", "Drama"), card.genres.map { it.label })
        assertEquals(1f, card.genres.first().fraction, 0.001f)
        assertEquals(0.4f, card.genres.last().fraction, 0.001f)
        assertEquals(listOf("Watching", "Completed"), card.statuses.map { it.label })
        assertEquals("50% completed", card.completionText)
        assertTrue(card.lifetimeLine!!.contains("10h watched"))
        assertEquals("Made with AniSequel", card.footer)
    }

    @Test
    fun `share card carries rhythm top rated studios and tags`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 5),
                day(LocalDate.of(2026, 11, 3), 2),
                day(LocalDate.of(2026, 11, 9), 3)
            ),
            animeStats = AnimeStats(
                studios = listOf(
                    UserStudioStatistic(studio = StudioNode(name = "Bones"), count = 6)
                ),
                tags = listOf(
                    UserTagStatistic(tag = MediaTag(name = "Action"), count = 7),
                    UserTagStatistic(tag = MediaTag(name = "Drama"), count = 3)
                )
            ),
            collection = collection(
                listEntry(
                    1,
                    "Second Place",
                    progress = 12,
                    episodes = 12,
                    score = 72.0,
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 5
                ),
                listEntry(
                    2,
                    "Top Score",
                    progress = 12,
                    episodes = 12,
                    score = 94.0,
                    completedYear = 2026,
                    completedMonth = 11,
                    completedDay = 20
                )
            ),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.month(2026, 11),
            username = "Rin"
        )
        assertEquals(7, card.rhythm.size)
        val monday = card.rhythm.first { it.label == "Mon" }
        assertEquals(8, monday.value)
        assertEquals(1f, monday.fraction, 0.001f)
        assertTrue(monday.highlight)
        assertTrue(card.rhythmCaption.orEmpty().contains("Most active: Mondays"))
        assertEquals(listOf("Top Score", "Second Place"), card.topRated.map { it.title })
        assertEquals(listOf("9.4/10", "7.2/10"), card.topRated.map { it.trailing })
        assertEquals(listOf("Bones"), card.studios.map { it.label })
        assertEquals(listOf("Action", "Drama"), card.tags.map { it.label })
    }

    @Test
    fun `share card falls back to most watched and neutral name`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 1)),
            collection = collection(
                listEntry(1, "Marathon", status = "CURRENT", progress = 50, episodes = 100, score = 85.0)
            ),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.month(2026, 11),
            username = "   "
        )
        assertEquals("AniSequel reader", card.username)
        assertEquals("Most watched anime", card.topTitlesHeading)
        assertEquals(listOf("Marathon"), card.topTitles.map { it.title })
        assertEquals("8.5/10", card.topTitles.first().trailing)
        assertEquals("1", card.heroValue)
        assertEquals("list change", card.heroLabel)
    }

    @Test
    fun `future completions are excluded from recaps months and years`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(
                    1,
                    "Next Year",
                    progress = 12,
                    episodes = 12,
                    completedYear = 2027,
                    completedMonth = 1,
                    completedDay = 2
                ),
                listEntry(
                    2,
                    "Later This Month",
                    progress = 12,
                    episodes = 12,
                    completedYear = 2026,
                    completedMonth = 12,
                    completedDay = 31
                )
            ),
            today = today
        )
        assertTrue(wrapUp.months.isEmpty())
        assertTrue(wrapUp.years.isEmpty())
        assertEquals(0, wrapUp.library.completedCount)
        assertEquals(0, wrapUp.recap(WrapUpSelection.month(2026, 12)).completedCount)
        assertEquals(0, wrapUp.recap(WrapUpSelection.year(2027)).completedCount)
        assertNull(wrapUp.library.bestCompletionMonth)
    }

    @Test
    fun `invalid completion day is normalised to month precision`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(
                    1,
                    "February Thirty",
                    progress = 12,
                    episodes = 12,
                    completedYear = 2026,
                    completedMonth = 2,
                    completedDay = 30
                )
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.year(2026))
        assertEquals(1, recap.completedCount)
        val title = recap.completedTitles.single()
        assertNull(title.completedDay)
        assertEquals(2, title.completedMonth)
        assertEquals(LocalDate.of(2026, 2, 1), title.completedOn)
        assertEquals(1, wrapUp.recap(WrapUpSelection.month(2026, 2)).completedCount)
    }

    @Test
    fun `all time starts at the earliest completion when history starts later`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 6, 1), 2)),
            collection = collection(
                listEntry(
                    1,
                    "Old Finish",
                    progress = 12,
                    episodes = 12,
                    completedYear = 2025,
                    completedMonth = 3,
                    completedDay = 10
                )
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.allTime)
        assertEquals(LocalDate.of(2025, 3, 10), recap.startDate)
        // The bar range spans the recap, including the completion-only year
        // before any activity was recorded.
        assertEquals(listOf("2025", "2026"), recap.bars.map { it.label })
        assertEquals(0, recap.bars.first().changes)
        assertEquals(2, recap.bars.last().changes)
    }

    @Test
    fun `tiny comparison drop rounds to zero instead of minus zero`() {
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 10, 4), 1000),
                day(LocalDate.of(2026, 11, 2), 999)
            ),
            today = today
        )
        val fact = wrapUp.recap(WrapUpSelection.month(2026, 11))
            .facts
            .first { it.icon == WrapUpFactIcon.COMPARISON }
        assertEquals("0%", fact.value)
    }

    @Test
    fun `story cards derive archetype formats best month milestones and balance`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 2)),
            animeStats = AnimeStats(
                count = 12,
                episodesWatched = 120,
                minutesWatched = 6000L,
                genres = listOf(
                    UserGenreStatistic(genre = "Action", count = 10),
                    UserGenreStatistic(genre = "Drama", count = 4),
                    UserGenreStatistic(genre = "Comedy", count = 2),
                    UserGenreStatistic(genre = "Romance", count = 1)
                ),
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 9),
                    UserStatusStatistic(status = "CURRENT", count = 3)
                )
            ),
            mangaStats = MangaStats(
                count = 6,
                chaptersRead = 500L
            ),
            collection = collection(
                listEntry(1, "A", progress = 12, episodes = 12, score = 90.0, completedYear = 2026, completedMonth = 11, completedDay = 5, format = "TV"),
                listEntry(2, "B", progress = 12, episodes = 12, score = 80.0, completedYear = 2026, completedMonth = 11, completedDay = 10, format = "MOVIE"),
                listEntry(3, "C", progress = 24, episodes = 24, score = 85.0, completedYear = 2026, completedMonth = 10, completedDay = 3, format = "TV"),
                listEntry(4, "D", status = "CURRENT", progress = 5, episodes = 12, format = "OVA")
            ),
            today = today
        )
        assertEquals("Shonen Trailblazer", wrapUp.archetype.title)
        assertEquals("Action", wrapUp.archetype.genre)
        assertEquals(
            listOf("TV" to 2, "Movie" to 1, "OVA" to 1),
            wrapUp.library.topFormats.take(3).map { it.name to it.count }
        )
        val best = requireNotNull(wrapUp.library.bestCompletionMonth)
        assertEquals("November 2026", best.name)
        assertEquals(2, best.count)

        val milestoneList = wrapUp.milestones
        assertEquals("100 episodes", milestoneList.first().title)
        assertTrue(milestoneList.first().unlocked)
        val next = milestoneList.last()
        assertFalse(next.unlocked)
        assertEquals("Chapter chaser", next.title)
        assertEquals("500 / 1000 chapters", next.detail)
        assertEquals(0.5f, next.progress, 0.001f)

        val balance = wrapUp.mediaBalance
        assertEquals(12, balance.animeCount)
        assertEquals(6, balance.mangaCount)
        assertEquals(2f / 3f, balance.animeShare, 0.001f)
        assertEquals(120, balance.episodesWatched)
        assertEquals(500L, balance.chaptersRead)
    }

    @Test
    fun `blank statuses are excluded from titles and lifetime`() {
        val wrapUp = useCase(
            history = emptyList(),
            collection = collection(
                listEntry(1, "Removed", status = "  ", progress = 500, episodes = 500, score = 99.0),
                listEntry(2, "Kept", status = "COMPLETED", progress = 12, episodes = 12, score = 80.0)
            ),
            today = today
        )
        assertEquals(1, wrapUp.lifetime.animeCount)
        assertEquals(12, wrapUp.lifetime.episodesWatched)
        assertEquals(listOf("Kept"), wrapUp.library.mostWatched.map { it.title })
        assertEquals(listOf("Kept"), wrapUp.library.topRated.map { it.title })
    }

    @Test
    fun `lifetime falls back to list totals when statistics are zeroed`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(count = 0, episodesWatched = 0),
            collection = collection(
                listEntry(1, "Finished", progress = 12, episodes = 12),
                listEntry(2, "Current", status = "CURRENT", progress = 5, episodes = 12)
            ),
            today = today
        )
        assertEquals(2, wrapUp.lifetime.animeCount)
        assertEquals(17, wrapUp.lifetime.episodesWatched)
    }

    @Test
    fun `top genres ignore blank anime rows and fall back to manga`() {
        val genres = buildTopGenres(
            animeStats = AnimeStats(
                genres = listOf(
                    UserGenreStatistic(genre = "  ", count = 5),
                    UserGenreStatistic(genre = "Action", count = 0)
                )
            ),
            mangaStats = MangaStats(
                genres = listOf(
                    UserGenreStatistic(genre = "Mystery", count = 3),
                    UserGenreStatistic(genre = "Drama", count = 7)
                )
            )
        )
        assertEquals(listOf("Drama", "Mystery"), genres.map { it.name })
    }

    @Test
    fun `tied leaders resolve deterministically by name`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(
                studios = listOf(
                    UserStudioStatistic(studio = StudioNode(name = "Zeta"), count = 5),
                    UserStudioStatistic(studio = StudioNode(name = "Alpha"), count = 5)
                )
            ),
            today = today
        )
        assertEquals("Alpha", wrapUp.lifetime.topStudio?.name)
        assertEquals(5, wrapUp.lifetime.topStudio?.count)
    }

    @Test
    fun `folded duplicate names and both start year lists contribute to leaders`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(
                studios = listOf(
                    UserStudioStatistic(studio = StudioNode(name = "bones"), count = 4),
                    UserStudioStatistic(studio = StudioNode(name = "Bones"), count = 3),
                    UserStudioStatistic(studio = StudioNode(name = "Zeta"), count = 6)
                ),
                startYears = listOf(UserStartYearStatistic(startYear = 2019, count = 5))
            ),
            mangaStats = MangaStats(
                startYears = listOf(
                    UserStartYearStatistic(startYear = 2019, count = 7),
                    UserStartYearStatistic(startYear = 2021, count = 3)
                )
            ),
            today = today
        )
        assertEquals("Bones", wrapUp.lifetime.topStudio?.name)
        assertEquals(7, wrapUp.lifetime.topStudio?.count)
        // Anime and manga start-year rows sum instead of anime hiding manga.
        assertEquals("2019", wrapUp.lifetime.topStartYear?.name)
        assertEquals(12, wrapUp.lifetime.topStartYear?.count)
    }

    @Test
    fun `provider statistics distributions fold into ranked wrap-up cards`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(
                tags = listOf(
                    UserTagStatistic(tag = MediaTag(name = "Isekai"), count = 6),
                    UserTagStatistic(tag = MediaTag(name = "isekai"), count = 4),
                    UserTagStatistic(tag = MediaTag(name = "  "), count = 9),
                    UserTagStatistic(tag = MediaTag(name = "Zero"), count = 0)
                ),
                releaseYears = listOf(UserReleaseYearStatistic(releaseYear = 2020, count = 4)),
                studios = listOf(
                    UserStudioStatistic(studio = StudioNode(name = "Bones"), count = 3),
                    UserStudioStatistic(studio = StudioNode(name = "bones"), count = 2)
                ),
                voiceActors = listOf(
                    UserVoiceActorStatistic(
                        voiceActor = UserPersonNode(name = PersonName(full = "Aoi Yuuki")),
                        count = 4
                    ),
                    UserVoiceActorStatistic(
                        voiceActor = UserPersonNode(name = PersonName(full = "Unknown")),
                        count = 99
                    )
                ),
                staff = listOf(
                    UserStaffStatistic(
                        staff = UserPersonNode(name = PersonName(full = "Yuki Kajiura")),
                        count = 5
                    )
                ),
                countries = listOf(
                    UserCountryStatistic(country = "JP", count = 8),
                    UserCountryStatistic(country = "US", count = 2)
                )
            ),
            mangaStats = MangaStats(
                tags = listOf(
                    UserTagStatistic(tag = MediaTag(name = "Fantasy"), count = 5),
                    UserTagStatistic(tag = MediaTag(name = "Isekai"), count = 1)
                ),
                releaseYears = listOf(
                    UserReleaseYearStatistic(releaseYear = 2020, count = 6),
                    UserReleaseYearStatistic(releaseYear = 2021, count = 1)
                ),
                studios = listOf(UserStudioStatistic(studio = StudioNode(name = "Zeta"), count = 1)),
                staff = listOf(
                    UserStaffStatistic(
                        staff = UserPersonNode(name = PersonName(full = "Yuki Kajiura")),
                        count = 2
                    )
                ),
                startYears = listOf(UserStartYearStatistic(startYear = 2026, count = 2))
            ),
            today = today
        )
        val lifetime = wrapUp.lifetime
        assertEquals(listOf("Isekai" to 11, "Fantasy" to 5), lifetime.topTags.map { it.name to it.count })
        assertEquals(listOf("2020" to 10, "2021" to 1), lifetime.topReleaseYears.map { it.name to it.count })
        assertEquals(listOf("Bones" to 5, "Zeta" to 1), lifetime.topStudios.map { it.name to it.count })
        assertEquals(listOf("Aoi Yuuki" to 4), lifetime.topVoiceActors.map { it.name to it.count })
        assertEquals(listOf("Yuki Kajiura" to 7), lifetime.topStaff.map { it.name to it.count })
        assertEquals(
            listOf("Japan" to 8, "United States" to 2),
            lifetime.topCountries.map { it.name to it.count }
        )
        assertEquals(listOf("2026" to 2), lifetime.topStartYears.map { it.name to it.count })
        assertEquals("Bones", lifetime.topStudio?.name)
        assertEquals("Aoi Yuuki", lifetime.topVoiceActor?.name)
    }

    @Test
    fun `provider statistics rankings keep only the five strongest rows`() {
        val wrapUp = useCase(
            history = emptyList(),
            animeStats = AnimeStats(
                tags = (1..7).map { index ->
                    UserTagStatistic(tag = MediaTag(name = "Tag $index"), count = index)
                }
            ),
            today = today
        )
        assertEquals(
            listOf("Tag 7", "Tag 6", "Tag 5", "Tag 4", "Tag 3"),
            wrapUp.lifetime.topTags.map { it.name }
        )
    }

    @Test
    fun `share card carries persona spotlights formats and milestones`() {
        val wrapUp = useCase(
            history = listOf(day(LocalDate.of(2026, 11, 2), 2)),
            animeStats = AnimeStats(
                count = 12,
                episodesWatched = 120,
                minutesWatched = 6000L,
                genres = listOf(UserGenreStatistic(genre = "Action", count = 10)),
                statuses = listOf(
                    UserStatusStatistic(status = "COMPLETED", count = 9),
                    UserStatusStatistic(status = "CURRENT", count = 3)
                )
            ),
            mangaStats = MangaStats(count = 6, chaptersRead = 500L),
            collection = collection(
                listEntry(1, "A", progress = 12, episodes = 12, score = 90.0, completedYear = 2026, completedMonth = 11, completedDay = 5, format = "TV"),
                listEntry(2, "B", progress = 12, episodes = 12, score = 80.0, completedYear = 2026, completedMonth = 11, completedDay = 10, format = "MOVIE"),
                listEntry(3, "C", progress = 24, episodes = 24, score = 85.0, completedYear = 2026, completedMonth = 10, completedDay = 3, format = "TV"),
                listEntry(4, "D", status = "CURRENT", progress = 5, episodes = 12, format = "OVA")
            ),
            today = today
        )
        val card = buildWrapUpShareCard(
            wrapUp = wrapUp,
            selection = WrapUpSelection.allTime,
            username = "Rin"
        )
        assertEquals("Shonen Trailblazer", card.persona)
        assertEquals(
            listOf("Best month · 2 titles" to "November 2026", "Anime vs manga" to "12 / 6"),
            card.spotlights.map { it.label to it.value }
        )
        assertEquals(listOf("TV", "Movie", "OVA"), card.formats.map { it.label })
        val milestoneLine = requireNotNull(card.milestoneLine)
        assertTrue(milestoneLine.contains("100 episodes"))
        assertTrue(milestoneLine.contains("Next: 500 / 1000 chapters"))
    }

    @Test
    fun `meta line omits an unknown format instead of claiming TV`() {
        val untitled = WrapUpTitle(
            mediaId = 1,
            title = "Mystery Format",
            format = null
        )
        assertEquals("", untitled.metaLine())
        assertEquals("TV • 12 eps", WrapUpTitle(
            mediaId = 2,
            title = "Known Format",
            format = "TV",
            watchedEpisodes = 12
        ).metaLine())
    }
}
