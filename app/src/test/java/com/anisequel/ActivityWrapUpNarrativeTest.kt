package com.anisequel

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.domain.usecase.BuildActivityWrapUpUseCase
import com.anisequel.domain.usecase.WrapUpFactIcon
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.busiestMonthSummary
import com.anisequel.domain.usecase.busiestWeekdaySummary
import com.anisequel.domain.usecase.comparisonRatioWording
import com.anisequel.domain.usecase.dayCountLabel
import com.anisequel.ui.screens.profile.buildWrapUpShareCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Narrative and honesty fixes inspired by AniSync's recap insights. */
class ActivityWrapUpNarrativeTest {

    private val useCase = BuildActivityWrapUpUseCase()
    private val today = LocalDate.of(2026, 12, 25)

    private fun day(date: LocalDate, amount: Int) = ActivityHistoryDay(
        date = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC).toInt(),
        amount = amount,
        level = null
    )

    @Test
    fun `comparison wording names multiples and thresholds`() {
        assertEquals("less than half as many", comparisonRatioWording(45, 100))
        assertNull(comparisonRatioWording(60, 100))
        assertNull(comparisonRatioWording(140, 100))
        assertEquals("about the same", comparisonRatioWording(99, 100))
        assertEquals("twice as many", comparisonRatioWording(40, 20))
        assertEquals("almost twice as many", comparisonRatioWording(38, 20))
        assertEquals("more than twice as many", comparisonRatioWording(44, 20))
        assertEquals("almost 3 times as many", comparisonRatioWording(62, 23))
        assertEquals("5 times as many", comparisonRatioWording(100, 20))
        assertEquals("more than 10 times as many", comparisonRatioWording(300, 20))
    }

    @Test
    fun `comparison fact uses human wording for big jumps and tiny drops`() {
        val grew = useCase(
            history = listOf(
                day(LocalDate.of(2026, 10, 4), 4),
                day(LocalDate.of(2026, 11, 2), 8)
            ),
            today = today
        ).recap(WrapUpSelection.month(2026, 11))
            .facts
            .first { it.icon == WrapUpFactIcon.COMPARISON }
        assertEquals("+100%", grew.value)
        assertEquals("twice as many", grew.detail)

        val flat = useCase(
            history = listOf(
                day(LocalDate.of(2026, 10, 4), 1000),
                day(LocalDate.of(2026, 11, 2), 999)
            ),
            today = today
        ).recap(WrapUpSelection.month(2026, 11))
            .facts
            .first { it.icon == WrapUpFactIcon.COMPARISON }
        assertEquals("0%", flat.value)
        assertEquals("about the same", flat.detail)
    }

    @Test
    fun `streak touching the oldest kept day is reported as open ended`() {
        val history = (0 until 180).map { index ->
            day(today.minusDays((179 - index).toLong()), 1)
        }
        val wrapUp = useCase(history = history, today = today)
        assertTrue(wrapUp.lifetime.longestStreakOpenEnded)
        assertEquals(180, wrapUp.lifetime.longestStreak)

        val allTime = wrapUp.recap(WrapUpSelection.allTime)
        assertTrue(allTime.longestStreakOpenEnded)
        assertEquals(180, allTime.longestStreak)
        val streakFact = allTime.facts.first { it.icon == WrapUpFactIcon.STREAK }
        assertEquals("180+ days", streakFact.value)
        assertEquals("every day in the available history", streakFact.detail)

        val card = buildWrapUpShareCard(wrapUp, WrapUpSelection.allTime, "Rin")
        assertEquals(
            "180+ days",
            card.stats.first { it.label == "Longest streak" }.value
        )

        // A month in the middle of the same run is bounded by the month, not
        // by the oldest history day, so it keeps the exact day count.
        val september = wrapUp.recap(WrapUpSelection.month(2026, 9))
        assertFalse(september.longestStreakOpenEnded)
        assertEquals(
            "30 days",
            september.facts.first { it.icon == WrapUpFactIcon.STREAK }.value
        )
    }

    @Test
    fun `short history streak is not marked open ended`() {
        val history = (0 until 10).map { index ->
            day(today.minusDays((9 - index).toLong()), 1)
        }
        val wrapUp = useCase(history = history, today = today)
        assertFalse(wrapUp.lifetime.longestStreakOpenEnded)
        val recap = wrapUp.recap(WrapUpSelection.allTime)
        assertFalse(recap.longestStreakOpenEnded)
        assertEquals(
            "10 days",
            recap.facts.first { it.icon == WrapUpFactIcon.STREAK }.value
        )
        assertEquals("10 days", dayCountLabel(10))
        assertEquals("10+ days", dayCountLabel(10, openEnded = true))
    }

    @Test
    fun `busiest weekday summary uses activity volume not active day count`() {
        // 2026-11-02 is a Monday and 2026-11-03 is a Tuesday.
        val wrapUp = useCase(
            history = listOf(
                day(LocalDate.of(2026, 11, 2), 6),
                day(LocalDate.of(2026, 11, 3), 2)
            ),
            today = today
        )
        val recap = wrapUp.recap(WrapUpSelection.month(2026, 11))
        assertEquals(
            "Most changes land on Mondays (6 · 75%)",
            busiestWeekdaySummary(recap)
        )
        val emptyRecap = useCase(history = emptyList(), today = today)
            .recap(WrapUpSelection.month(2026, 11))
        assertNull(busiestWeekdaySummary(emptyRecap))
    }

    @Test
    fun `busiest month summary calls out a runaway month only in year recaps`() {
        val runaway = useCase(
            history = listOf(
                day(LocalDate.of(2026, 1, 15), 10),
                day(LocalDate.of(2026, 2, 15), 4)
            ),
            today = today
        )
        val year = runaway.recap(WrapUpSelection.year(2026))
        assertEquals("January ran away with it.", busiestMonthSummary(year))
        assertNull(busiestMonthSummary(runaway.recap(WrapUpSelection.allTime)))
        assertNull(busiestMonthSummary(runaway.recap(WrapUpSelection.month(2026, 1))))

        val close = useCase(
            history = listOf(
                day(LocalDate.of(2026, 1, 15), 10),
                day(LocalDate.of(2026, 2, 15), 8)
            ),
            today = today
        ).recap(WrapUpSelection.year(2026))
        assertEquals("January was your busiest month.", busiestMonthSummary(close))
    }
}
