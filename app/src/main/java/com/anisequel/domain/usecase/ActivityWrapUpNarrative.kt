/*
 * Adapted from AniSync (https://github.com/Marco-9456/AniSync) by Marco-9456
 * / Mohammed.Aldakhil (https://github.com/Marco-9456).
 *
 * AniSync is licensed under the GNU General Public License v3.0. See
 * https://github.com/Marco-9456/AniSync/blob/main/LICENSE and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-26: implemented AniSequel's own pure helpers for human
 * period-comparison wording whose thresholds follow PeriodChange.kt; open-ended
 * streak detection following ActivityInsights.kt; and busiest-weekday /
 * busiest-month sentences following ActivityInsights.kt and RecapStory.kt.
 * No AniSync source code was copied verbatim.
 */

package com.anisequel.domain.usecase

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Narrative wording for the Wrap-Up, adapted from AniSync's recap insights.
 *
 * The arithmetic stays in [ActivityWrapUpModels]; this file turns the numbers
 * into sentences whose claims match what the data can actually support.
 */

/**
 * Once the kept history spans about half a year, a streak that reaches its
 * oldest returned day cannot be distinguished from one that began before that
 * day, so the longest streak is reported as "N+". The threshold matches
 * AniSync's activity-insight heuristic.
 */
internal const val OPEN_ENDED_HISTORY_DAYS = 180

private const val MAX_MULTIPLE = 10
private const val MULTIPLE_SLACK = 0.05

/** A maximal run of consecutive active days in the whole history. */
internal data class ActiveStreakRun(val length: Int, val start: LocalDate?)

/**
 * Longest run of consecutive calendar days, with the day it started.
 *
 * Ties keep the earliest run because the days are walked oldest-first and only
 * a strictly longer run replaces the winner.
 */
internal fun longestStreakRun(days: List<WrapUpDay>): ActiveStreakRun {
    if (days.isEmpty()) return ActiveStreakRun(0, null)
    val sorted = days.sortedBy { it.date }
    var bestLength = 1
    var bestStart = sorted.first().date
    var run = 1
    var runStart = sorted.first().date
    for (index in 1 until sorted.size) {
        if (sorted[index].date == sorted[index - 1].date.plusDays(1)) {
            run += 1
            if (run > bestLength) {
                bestLength = run
                bestStart = runStart
            }
        } else {
            run = 1
            runStart = sorted[index].date
        }
    }
    return ActiveStreakRun(bestLength, bestStart)
}

/**
 * True when a streak begins on the oldest day AniList returned and the history
 * spans at least about half a year, because the day before it may have been
 * trimmed from the history rather than inactive.
 */
internal fun isOpenEndedStreak(
    streakStart: LocalDate?,
    historyStart: LocalDate?,
    historyEnd: LocalDate?
): Boolean {
    if (streakStart == null || historyStart == null || historyEnd == null) return false
    if (streakStart != historyStart) return false
    val span = ChronoUnit.DAYS.between(historyStart, historyEnd) + 1L
    return span >= OPEN_ENDED_HISTORY_DAYS
}

/**
 * Human wording for a month-on-month jump.
 *
 * Percentages are accurate but hard to feel: "+170%" reads slower than "almost
 * three times as many". Returns null for modest changes so the caller can keep
 * the concrete change count. Thresholds follow AniSync's PeriodChange: within
 * 15% of the previous period is "about the same", a doubling or more is phrased
 * as a multiple, and a drop below half gets its own wording.
 */
internal fun comparisonRatioWording(current: Int, previous: Int): String? {
    if (previous <= 0) return null
    val ratio = current.toDouble() / previous
    return when {
        ratio >= 2.0 - 3 * MULTIPLE_SLACK -> {
            val multiple = ratio.roundToInt().coerceIn(2, MAX_MULTIPLE)
            when {
                ratio > MAX_MULTIPLE + MULTIPLE_SLACK -> "more than $MAX_MULTIPLE times as many"
                ratio < multiple - MULTIPLE_SLACK -> "almost ${timesWord(multiple)} as many"
                ratio <= multiple + MULTIPLE_SLACK -> "${timesWord(multiple)} as many"
                else -> "more than ${timesWord(multiple)} as many"
            }
        }
        ratio > 0.85 && ratio < 1.15 -> "about the same"
        ratio < 0.5 -> "less than half as many"
        else -> null
    }
}

private fun timesWord(multiple: Int): String =
    if (multiple == 2) "twice" else "$multiple times"

/**
 * The busiest month of a year recap, named in a sentence.
 *
 * A month carrying at least half again as much activity as the runner-up "ran
 * away with it", the same threshold AniSync's year recap uses. Only year
 * recaps have month bars, so every other selection returns null.
 */
internal fun busiestMonthSummary(recap: WrapUpPeriodRecap): String? {
    if (recap.selection.type != WrapUpPeriodType.YEAR) return null
    if (recap.bars.isEmpty()) return null
    val peak = recap.bars.maxOfOrNull { it.changes } ?: 0
    if (peak <= 0) return null
    val peakIndex = recap.bars.indexOfFirst { it.changes == peak }
    val runnerUp = recap.bars.withIndex()
        .filter { it.index != peakIndex }
        .maxOfOrNull { it.value.changes }
        ?: 0
    val month = if (peakIndex in 0..11) {
        fullMonthName(peakIndex + 1)
    } else {
        recap.bars[peakIndex].label
    }
    val ranAway = peak > runnerUp && peak.toLong() * 2L >= runnerUp.toLong() * 3L
    return if (ranAway) {
        "$month ran away with it."
    } else {
        "$month was your busiest month."
    }
}

/**
 * Which weekday collects the most list changes in the selected period, with
 * its share of the total. The Weekly rhythm bars count active days, so this
 * line gives the volume view they do not show.
 */
internal fun busiestWeekdaySummary(recap: WrapUpPeriodRecap): String? {
    if (recap.totalChanges <= 0) return null
    val busiest = recap.weekdays
        .filter { it.changes > 0 }
        .maxByOrNull { it.changes }
        ?: return null
    val share = (busiest.changes.toFloat() / recap.totalChanges * 100f).roundToInt()
    return "Most changes land on ${busiest.fullLabel}s (${busiest.changes} · $share%)"
}

private fun fullMonthName(month: Int): String =
    java.time.Month.of(month).name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }
