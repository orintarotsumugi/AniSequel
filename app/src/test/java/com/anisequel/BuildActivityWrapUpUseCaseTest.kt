package com.anisequel

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.StudioNode
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStudioStatistic
import com.anisequel.data.model.UserVoiceActorStatistic
import com.anisequel.data.model.UserPersonNode
import com.anisequel.domain.usecase.BuildActivityWrapUpUseCase
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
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
}
