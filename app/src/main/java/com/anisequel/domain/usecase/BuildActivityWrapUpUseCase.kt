package com.anisequel.domain.usecase

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Which slice of the activity history a wrap-up is describing. */
enum class WrapUpPeriodType { MONTH, YEAR, ALL_TIME }

/**
 * One period the wrap-up screen can show.
 *
 * [year] and [month] are only meaningful for [WrapUpPeriodType.MONTH];
 * [WrapUpPeriodType.YEAR] uses the year and [WrapUpPeriodType.ALL_TIME] uses
 * neither. The selection is a plain value rather than three overloads so the
 * screen's saved state has one type to remember.
 */
data class WrapUpSelection(
    val type: WrapUpPeriodType,
    val year: Int? = null,
    val month: Int? = null
) {
    companion object {
        fun month(year: Int, month: Int) = WrapUpSelection(WrapUpPeriodType.MONTH, year, month)
        fun year(year: Int) = WrapUpSelection(WrapUpPeriodType.YEAR, year)
        val allTime = WrapUpSelection(WrapUpPeriodType.ALL_TIME)
    }
}

/** One month that has activity in the history, newest first in the option list. */
data class WrapUpMonthOption(
    val year: Int,
    val month: Int,
    /** Short label for a chip, e.g. "Nov 2026". */
    val label: String
) {
    val selection: WrapUpSelection get() = WrapUpSelection.month(year, month)
}

/** One active calendar day after duplicate entries have been folded together. */
data class WrapUpDay(val date: LocalDate, val amount: Int)

/** The icon family a fact tile asks for; the screen maps it to an app vector. */
enum class WrapUpFactIcon { CALENDAR, CONSISTENCY, STREAK, BUSIEST, PACE, COMPARISON }

/** A single highlight tile in a period recap. */
data class WrapUpFact(
    val icon: WrapUpFactIcon,
    val label: String,
    val value: String,
    val detail: String
)

/** One weekday's share of activity inside the selected period. */
data class WrapUpWeekday(
    val dayOfWeek: DayOfWeek,
    val label: String,
    val changes: Int,
    val activeDays: Int
)

/** One column of the recap's timeline bars. */
data class WrapUpBar(
    val label: String,
    val changes: Int,
    val activeDays: Int,
    /** True for the tallest bucket, so the UI can tint the peak. */
    val highlight: Boolean = false
)

/** How the selected period compares with the one immediately before it. */
data class WrapUpComparison(
    val previousLabel: String,
    val previousChanges: Int,
    val previousActiveDays: Int,
    val deltaChanges: Int,
    /** Null when the previous period had no activity to take a percentage of. */
    val percentChange: Float?,
    val hasPreviousActivity: Boolean
)

/** Everything the wrap-up screen shows for one month, year or all-time slice. */
data class WrapUpPeriodRecap(
    val selection: WrapUpSelection,
    val title: String,
    val subtitle: String,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    /** Days elapsed in the period, never counting days after today. */
    val daysInPeriod: Int,
    val totalChanges: Int,
    val activeDays: Int,
    /** 0f..1f share of [daysInPeriod] that had any activity. */
    val consistency: Float,
    val longestStreak: Int,
    /** Consecutive active days ending on the period's last elapsed day. */
    val currentStreak: Int,
    val busiestDate: LocalDate?,
    val busiestAmount: Int,
    val averagePerDay: Float,
    val averagePerActiveDay: Float,
    val weekdays: List<WrapUpWeekday>,
    val bars: List<WrapUpBar>,
    val comparison: WrapUpComparison?,
    val facts: List<WrapUpFact>
) {
    val hasActivity: Boolean get() = totalChanges > 0
}

/** A named leader in one of AniList's lifetime distributions. */
data class WrapUpNamedCount(val name: String, val count: Int)

/** Lifetime totals and favourites that do not belong to one period. */
data class WrapUpLifetimeStats(
    val animeCount: Int = 0,
    val mangaCount: Int = 0,
    val episodesWatched: Int = 0,
    val minutesWatched: Long = 0L,
    val chaptersRead: Long = 0L,
    val volumesRead: Long = 0L,
    val animeMeanScore: Double? = null,
    val mangaMeanScore: Double? = null,
    val topGenre: WrapUpNamedCount? = null,
    val topStudio: WrapUpNamedCount? = null,
    val topVoiceActor: WrapUpNamedCount? = null,
    val topStartYear: WrapUpNamedCount? = null,
    val firstActiveDate: LocalDate? = null,
    val lastActiveDate: LocalDate? = null,
    val activeDays: Int = 0,
    val longestStreak: Int = 0
)

/**
 * The profile's activity history reshaped for the Wrap-Up page.
 *
 * Keeps the folded active days and computes a [WrapUpPeriodRecap] on demand for
 * whichever period the reader picks. The history AniList returns is one entry
 * per active day, usually a couple of years long, so filtering it per selection
 * is cheap and avoids precomputing every month and year up front.
 *
 * [today] is stored so a recap's elapsed-day counts and current streak are
 * computed against the same day the wrap-up was built for; tests pass a fixed
 * date.
 */
data class ActivityWrapUp(
    val days: List<WrapUpDay> = emptyList(),
    val months: List<WrapUpMonthOption> = emptyList(),
    val years: List<Int> = emptyList(),
    val defaultSelection: WrapUpSelection = WrapUpSelection.allTime,
    val lifetime: WrapUpLifetimeStats = WrapUpLifetimeStats(),
    val today: LocalDate = LocalDate.of(1970, 1, 1)
) {
    val hasActivity: Boolean get() = days.isNotEmpty()

    /** The recap for [selection], or an empty recap when there is nothing to show. */
    fun recap(selection: WrapUpSelection): WrapUpPeriodRecap {
        val range = periodRange(selection) ?: return emptyRecap(selection)
        val lastDay = minOf(range.end, today)
        val daysInPeriod = if (range.start.isAfter(lastDay)) {
            0
        } else {
            (ChronoUnit.DAYS.between(range.start, lastDay) + 1).toInt()
        }
        val periodDays = if (daysInPeriod > 0) {
            days.filter { !it.date.isBefore(range.start) && !it.date.isAfter(lastDay) }
        } else {
            emptyList()
        }
        val total = periodDays.sumOf { it.amount }
        val activeDays = periodDays.size
        val weekdays = weekdayTallies(periodDays)
        val busiest = periodDays.maxByOrNull { it.amount }
        val comparison = buildComparison(range, selection, total, activeDays)
        val title = periodTitle(selection)
        val subtitle = periodSubtitle(selection, range.start, lastDay, daysInPeriod)
        return WrapUpPeriodRecap(
            selection = selection,
            title = title,
            subtitle = subtitle,
            startDate = range.start,
            endDate = lastDay,
            daysInPeriod = daysInPeriod,
            totalChanges = total,
            activeDays = activeDays,
            consistency = if (daysInPeriod > 0) activeDays.toFloat() / daysInPeriod else 0f,
            longestStreak = longestStreak(periodDays),
            currentStreak = currentStreak(periodDays, lastDay),
            busiestDate = busiest?.date,
            busiestAmount = busiest?.amount ?: 0,
            averagePerDay = if (daysInPeriod > 0) total.toFloat() / daysInPeriod else 0f,
            averagePerActiveDay = if (activeDays > 0) total.toFloat() / activeDays else 0f,
            weekdays = weekdays,
            bars = buildBars(selection, range.start, range.end, lastDay, periodDays),
            comparison = comparison,
            facts = buildFacts(
                today = today,
                daysInPeriod = daysInPeriod,
                totalChanges = total,
                activeDays = activeDays,
                consistency = if (daysInPeriod > 0) activeDays.toFloat() / daysInPeriod else 0f,
                longestStreak = longestStreak(periodDays),
                busiest = busiest,
                averagePerActiveDay = if (activeDays > 0) total.toFloat() / activeDays else 0f,
                comparison = comparison
            )
        )
    }

    fun isDefaultMonth(selection: WrapUpSelection): Boolean = selection == defaultSelection

    private fun periodRange(selection: WrapUpSelection): PeriodRange? = when (selection.type) {
        WrapUpPeriodType.MONTH -> {
            val year = selection.year ?: return null
            val month = selection.month ?: return null
            val ym = runCatching { YearMonth.of(year, month) }.getOrNull() ?: return null
            val previous = ym.minusMonths(1)
            PeriodRange(
                start = ym.atDay(1),
                end = ym.atEndOfMonth(),
                previousStart = previous.atDay(1),
                previousEnd = previous.atEndOfMonth(),
                previousLabel = periodTitle(previous.selection())
            )
        }

        WrapUpPeriodType.YEAR -> {
            val year = selection.year ?: return null
            val start = runCatching { LocalDate.of(year, 1, 1) }.getOrNull() ?: return null
            val end = LocalDate.of(year, 12, 31)
            PeriodRange(
                start = start,
                end = end,
                previousStart = runCatching { LocalDate.of(year - 1, 1, 1) }.getOrNull(),
                previousEnd = runCatching { LocalDate.of(year - 1, 12, 31) }.getOrNull(),
                previousLabel = (year - 1).toString()
            )
        }

        WrapUpPeriodType.ALL_TIME -> {
            val first = days.firstOrNull()?.date ?: return null
            PeriodRange(
                start = first,
                end = today,
                previousStart = null,
                previousEnd = null,
                previousLabel = null
            )
        }
    }

    private fun YearMonth.selection() = WrapUpSelection.month(year, monthValue)

    private fun buildComparison(
        range: PeriodRange,
        selection: WrapUpSelection,
        totalChanges: Int,
        activeDays: Int
    ): WrapUpComparison? {
        if (selection.type == WrapUpPeriodType.ALL_TIME) return null
        val previousStart = range.previousStart ?: return null
        val previousEnd = range.previousEnd ?: return null
        val previousDays = days.filter { !it.date.isBefore(previousStart) && !it.date.isAfter(previousEnd) }
        val previousChanges = previousDays.sumOf { it.amount }
        val delta = totalChanges - previousChanges
        return WrapUpComparison(
            previousLabel = range.previousLabel ?: "the previous period",
            previousChanges = previousChanges,
            previousActiveDays = previousDays.size,
            deltaChanges = delta,
            percentChange = if (previousChanges > 0) {
                delta.toFloat() / previousChanges.toFloat()
            } else {
                null
            },
            hasPreviousActivity = previousChanges > 0
        )
    }

    private fun emptyRecap(selection: WrapUpSelection) = WrapUpPeriodRecap(
        selection = selection,
        title = periodTitle(selection),
        subtitle = "No activity yet",
        startDate = null,
        endDate = null,
        daysInPeriod = 0,
        totalChanges = 0,
        activeDays = 0,
        consistency = 0f,
        longestStreak = 0,
        currentStreak = 0,
        busiestDate = null,
        busiestAmount = 0,
        averagePerDay = 0f,
        averagePerActiveDay = 0f,
        weekdays = weekdayTallies(emptyList()),
        bars = emptyList(),
        comparison = null,
        facts = buildFacts(
            today = today,
            daysInPeriod = 0,
            totalChanges = 0,
            activeDays = 0,
            consistency = 0f,
            longestStreak = 0,
            busiest = null,
            averagePerActiveDay = 0f,
            comparison = null
        )
    )

    private fun periodTitle(selection: WrapUpSelection): String = when (selection.type) {
        WrapUpPeriodType.MONTH -> {
            val month = selection.month?.let { runCatching { YearMonth.of(selection.year ?: 0, it) } }
                .getOrNull()
            if (month != null) "${fullMonth(month.monthValue)} ${month.year}" else "Month"
        }

        WrapUpPeriodType.YEAR -> selection.year?.toString() ?: "Year"
        WrapUpPeriodType.ALL_TIME -> "All Time"
    }

    private fun periodSubtitle(
        selection: WrapUpSelection,
        start: LocalDate,
        lastDay: LocalDate,
        daysInPeriod: Int
    ): String = when (selection.type) {
        WrapUpPeriodType.MONTH, WrapUpPeriodType.YEAR -> {
            if (daysInPeriod <= 0) {
                "Not started yet"
            } else {
                "${shortDate(start)} – ${shortDate(lastDay)}"
            }
        }

        WrapUpPeriodType.ALL_TIME -> "Since ${shortDate(start)}"
    }

    private fun buildBars(
        selection: WrapUpSelection,
        start: LocalDate,
        end: LocalDate,
        lastDay: LocalDate,
        periodDays: List<WrapUpDay>
    ): List<WrapUpBar> {
        if (periodDays.isEmpty()) return emptyList()
        val raw = when (selection.type) {
            WrapUpPeriodType.MONTH -> {
                val lastDayOfMonth = lastDay.dayOfMonth
                val weeks = (lastDayOfMonth + 6) / 7
                (0 until weeks).map { week ->
                    val bucketStart = start.withDayOfMonth(week * 7 + 1)
                    val bucketEnd = minOf(
                        lastDay,
                        start.withDayOfMonth(minOf(week * 7 + 7, end.dayOfMonth))
                    )
                    val bucketDays = periodDays.filter {
                        !it.date.isBefore(bucketStart) && !it.date.isAfter(bucketEnd)
                    }
                    WrapUpBar(
                        label = "W${week + 1}",
                        changes = bucketDays.sumOf { it.amount },
                        activeDays = bucketDays.size
                    )
                }
            }

            WrapUpPeriodType.YEAR -> (1..12).map { month ->
                val bucketStart = LocalDate.of(start.year, month, 1)
                val bucketEnd = YearMonth.of(start.year, month).atEndOfMonth()
                val bucketDays = periodDays.filter {
                    !it.date.isBefore(bucketStart) && !it.date.isAfter(bucketEnd)
                }
                WrapUpBar(
                    label = shortMonth(month),
                    changes = bucketDays.sumOf { it.amount },
                    activeDays = bucketDays.size
                )
            }

            WrapUpPeriodType.ALL_TIME -> {
                val firstYear = periodDays.first().date.year
                val lastYear = periodDays.last().date.year
                if (firstYear == lastYear) {
                    (1..12).map { month ->
                        val bucketStart = LocalDate.of(firstYear, month, 1)
                        val bucketEnd = YearMonth.of(firstYear, month).atEndOfMonth()
                        val bucketDays = periodDays.filter {
                            !it.date.isBefore(bucketStart) && !it.date.isAfter(bucketEnd)
                        }
                        WrapUpBar(
                            label = shortMonth(month),
                            changes = bucketDays.sumOf { it.amount },
                            activeDays = bucketDays.size
                        )
                    }
                } else {
                    (firstYear..lastYear).map { year ->
                        val bucketStart = LocalDate.of(year, 1, 1)
                        val bucketEnd = LocalDate.of(year, 12, 31)
                        val bucketDays = periodDays.filter {
                            !it.date.isBefore(bucketStart) && !it.date.isAfter(bucketEnd)
                        }
                        WrapUpBar(
                            label = year.toString(),
                            changes = bucketDays.sumOf { it.amount },
                            activeDays = bucketDays.size
                        )
                    }
                }
            }
        }
        val peak = raw.maxOfOrNull { it.changes } ?: 0
        return raw.map { bar ->
            if (peak > 0 && bar.changes == peak) bar.copy(highlight = true) else bar
        }
    }

    private fun buildFacts(
        today: LocalDate,
        daysInPeriod: Int,
        totalChanges: Int,
        activeDays: Int,
        consistency: Float,
        longestStreak: Int,
        busiest: WrapUpDay?,
        averagePerActiveDay: Float,
        comparison: WrapUpComparison?
    ): List<WrapUpFact> {
        val percent = (consistency * 100f).coerceIn(0f, 100f)
        val facts = mutableListOf(
            WrapUpFact(
                icon = WrapUpFactIcon.CALENDAR,
                label = "Active days",
                value = activeDays.toString(),
                detail = if (daysInPeriod > 0) {
                    "of ${daysInPeriod} ${dayWord(daysInPeriod)}"
                } else {
                    "No days to count"
                }
            ),
            WrapUpFact(
                icon = WrapUpFactIcon.CONSISTENCY,
                label = "Consistency",
                value = "${formatWhole(percent)}%",
                detail = if (activeDays > 0) "days you showed up" else "no active days yet"
            ),
            WrapUpFact(
                icon = WrapUpFactIcon.STREAK,
                label = "Longest streak",
                value = "$longestStreak ${dayWord(longestStreak)}",
                detail = when {
                    longestStreak <= 0 -> "no run yet"
                    daysInPeriod > 0 && longestStreak >= daysInPeriod -> "every day"
                    else -> "consecutive active days"
                }
            ),
            WrapUpFact(
                icon = WrapUpFactIcon.BUSIEST,
                label = "Busiest day",
                value = busiest?.let { formatFactDate(it.date, today) } ?: "—",
                detail = if (busiest != null) {
                    "${busiest.amount} ${changeWord(busiest.amount)}"
                } else {
                    "no activity"
                }
            ),
            WrapUpFact(
                icon = WrapUpFactIcon.PACE,
                label = "Daily pace",
                value = formatOneDecimal(averagePerActiveDay),
                detail = if (activeDays > 0) "changes per active day" else "nothing to average"
            )
        )
        if (comparison != null) {
            facts += WrapUpFact(
                icon = WrapUpFactIcon.COMPARISON,
                label = "vs ${comparison.previousLabel}",
                value = when {
                    !comparison.hasPreviousActivity && totalChanges == 0 -> "0"
                    !comparison.hasPreviousActivity -> "+${comparison.deltaChanges}"
                    comparison.percentChange != null -> {
                        val pct = comparison.percentChange * 100f
                        val sign = if (pct > 0f) "+" else ""
                        "$sign${formatWhole(pct)}%"
                    }
                    comparison.deltaChanges > 0 -> "+${comparison.deltaChanges}"
                    else -> comparison.deltaChanges.toString()
                },
                detail = when {
                    !comparison.hasPreviousActivity ->
                        "no activity in ${comparison.previousLabel}"

                    comparison.deltaChanges == 0 -> "same ${changeWord(comparison.previousChanges)}"
                    comparison.deltaChanges > 0 ->
                        "${comparison.deltaChanges} more ${changeWord(comparison.deltaChanges)}"

                    else ->
                        "${-comparison.deltaChanges} fewer ${changeWord(-comparison.deltaChanges)}"
                }
            )
        }
        return facts
    }

    private fun weekdayTallies(periodDays: List<WrapUpDay>): List<WrapUpWeekday> =
        DayOfWeek.entries.map { day ->
            val onDay = periodDays.filter { it.date.dayOfWeek == day }
            WrapUpWeekday(
                dayOfWeek = day,
                label = day.name.take(3).lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) },
                changes = onDay.sumOf { it.amount },
                activeDays = onDay.size
            )
        }

    private fun longestStreak(periodDays: List<WrapUpDay>): Int {
        if (periodDays.isEmpty()) return 0
        val sorted = periodDays.sortedBy { it.date }
        var best = 1
        var run = 1
        for (index in 1 until sorted.size) {
            run = if (sorted[index].date == sorted[index - 1].date.plusDays(1)) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    private fun currentStreak(periodDays: List<WrapUpDay>, lastDay: LocalDate): Int {
        if (periodDays.isEmpty()) return 0
        val activeDates = periodDays.mapTo(HashSet()) { it.date }
        if (!activeDates.contains(lastDay)) return 0
        var streak = 0
        var cursor = lastDay
        while (activeDates.contains(cursor)) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private data class PeriodRange(
        val start: LocalDate,
        val end: LocalDate,
        val previousStart: LocalDate?,
        val previousEnd: LocalDate?,
        val previousLabel: String?
    )

    companion object {
        /** The neutral value a screen holds before the overview has been mapped. */
        val Empty = ActivityWrapUp()
    }
}

/**
 * Turns AniList's activity history and statistics into the Wrap-Up model.
 *
 * ## Where the numbers come from
 *
 * The per-day activity history is the same source the Activity History heatmap
 * draws, and it is the only thing AniList exposes that says *when* a person was
 * active. The lifetime figures come from `statistics.anime` and
 * `statistics.manga`, not the deprecated aggregates, because those are already
 * loaded by the profile query and carry the genre, studio, voice actor and
 * start-year distributions the wrap-up highlights.
 *
 * ## UTC day boundaries
 *
 * Dates are read in UTC, matching [BuildActivityCalendarUseCase]. AniList
 * buckets its days by its own boundary and the timestamps land near 20:00-21:00
 * UTC; converting in the device's zone would move a day's activity whenever the
 * reader travels and make two phones disagree about the same month.
 */
class BuildActivityWrapUpUseCase {

    operator fun invoke(
        history: List<ActivityHistoryDay>?,
        animeStats: AnimeStats? = null,
        mangaStats: MangaStats? = null,
        today: LocalDate = LocalDate.now()
    ): ActivityWrapUp {
        val folded = foldHistory(history, today)
        if (folded.isEmpty()) {
            return ActivityWrapUp(
                days = emptyList(),
                months = emptyList(),
                years = emptyList(),
                defaultSelection = WrapUpSelection.allTime,
                lifetime = buildLifetime(animeStats, mangaStats, folded),
                today = today
            )
        }

        val months = folded.asSequence()
            .map { YearMonth.from(it.date) }
            .distinct()
            .sortedDescending()
            .map { ym ->
                WrapUpMonthOption(
                    year = ym.year,
                    month = ym.monthValue,
                    label = "${shortMonth(ym.monthValue)} ${ym.year}"
                )
            }
            .toList()
        val years = folded.asSequence()
            .map { it.date.year }
            .distinct()
            .sortedDescending()
            .toList()
        val currentYm = YearMonth.from(today)
        val latestCompleted = months.firstOrNull { option ->
            YearMonth.of(option.year, option.month).isBefore(currentYm)
        }
        val defaultSelection = when {
            latestCompleted != null -> latestCompleted.selection
            months.isNotEmpty() -> months.first().selection
            else -> WrapUpSelection.allTime
        }

        return ActivityWrapUp(
            days = folded,
            months = months,
            years = years,
            defaultSelection = defaultSelection,
            lifetime = buildLifetime(animeStats, mangaStats, folded),
            today = today
        )
    }

    /**
     * Folds AniList's day buckets into one amount per calendar day.
     *
     * Duplicates are summed rather than overwritten, zero/empty days are dropped
     * and future dates are ignored - the same rules the heatmap uses. Dropping the
     * zero days matters because the active-day count is `days.size`: keeping a
     * zero entry would make a day the reader never touched look like one they did.
     */
    private fun foldHistory(history: List<ActivityHistoryDay>?, today: LocalDate): List<WrapUpDay> {
        val totals = HashMap<LocalDate, Int>()
        history?.forEach { entry ->
            val date = entry.date?.let { toLocalDate(it) } ?: return@forEach
            if (date.isAfter(today)) return@forEach
            val amount = entry.amount ?: 0
            if (amount <= 0) return@forEach
            totals[date] = (totals[date] ?: 0) + amount
        }
        return totals.entries
            .sortedBy { it.key }
            .map { WrapUpDay(date = it.key, amount = it.value) }
    }

    private fun toLocalDate(unixSeconds: Int): LocalDate? =
        runCatching {
            Instant.ofEpochSecond(unixSeconds.toLong()).atOffset(ZoneOffset.UTC).toLocalDate()
        }.getOrNull()

    private fun buildLifetime(
        animeStats: AnimeStats?,
        mangaStats: MangaStats?,
        days: List<WrapUpDay>
    ): WrapUpLifetimeStats {
        val first = days.firstOrNull()?.date
        val last = days.lastOrNull()?.date
        return WrapUpLifetimeStats(
            animeCount = animeStats?.count ?: 0,
            mangaCount = mangaStats?.count ?: 0,
            episodesWatched = animeStats?.episodesWatched ?: 0,
            minutesWatched = animeStats?.minutesWatched ?: 0L,
            chaptersRead = mangaStats?.chaptersRead ?: 0L,
            volumesRead = mangaStats?.volumesRead ?: 0L,
            animeMeanScore = animeStats?.meanScore?.takeIf { it > 0.0 },
            mangaMeanScore = mangaStats?.meanScore?.takeIf { it > 0.0 },
            topGenre = topNamed(
                candidates = animeStats?.genres?.mapNotNull { row ->
                    row.genre?.takeIf { it.isNotBlank() }?.let { it to (row.count ?: 0) }
                }.orEmpty()
            ) ?: topNamed(
                candidates = mangaStats?.genres?.mapNotNull { row ->
                    row.genre?.takeIf { it.isNotBlank() }?.let { it to (row.count ?: 0) }
                }.orEmpty()
            ),
            topStudio = topNamed(
                candidates = animeStats?.studios?.mapNotNull { row ->
                    row.studio?.name?.takeIf { it.isNotBlank() }?.let { it to (row.count ?: 0) }
                }.orEmpty()
            ),
            topVoiceActor = topNamed(
                candidates = animeStats?.voiceActors?.mapNotNull { row ->
                    row.voiceActor?.name?.displayName
                        ?.takeIf { it.isNotBlank() && it != "Unknown" }
                        ?.let { it to (row.count ?: 0) }
                }.orEmpty()
            ),
            topStartYear = topNamed(
                candidates = animeStats?.startYears?.mapNotNull { row ->
                    row.startYear?.let { "$it" to (row.count ?: 0) }
                }.orEmpty()
            ) ?: topNamed(
                candidates = mangaStats?.startYears?.mapNotNull { row ->
                    row.startYear?.let { "$it" to (row.count ?: 0) }
                }.orEmpty()
            ),
            firstActiveDate = first,
            lastActiveDate = last,
            activeDays = days.size,
            longestStreak = lifetimeLongestStreak(days)
        )
    }

    private fun topNamed(candidates: List<Pair<String, Int>>): WrapUpNamedCount? =
        candidates.filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.let { WrapUpNamedCount(name = it.first, count = it.second) }

    private fun lifetimeLongestStreak(days: List<WrapUpDay>): Int {
        if (days.isEmpty()) return 0
        var best = 1
        var run = 1
        for (index in 1 until days.size) {
            run = if (days[index].date == days[index - 1].date.plusDays(1)) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }
}

private fun fullMonth(month: Int): String =
    java.time.Month.of(month).name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }

private fun shortMonth(month: Int): String = fullMonth(month).take(3)

private fun shortDate(date: LocalDate): String =
    "${shortMonth(date.monthValue)} ${date.dayOfMonth}, ${date.year}"

private fun formatFactDate(date: LocalDate, today: LocalDate): String {
    return if (date.year == today.year) {
        "${shortMonth(date.monthValue)} ${date.dayOfMonth}"
    } else {
        "${shortMonth(date.monthValue)} ${date.dayOfMonth}, ${date.year}"
    }
}

private fun dayWord(count: Int): String = if (count == 1) "day" else "days"

private fun changeWord(count: Int): String = if (count == 1) "change" else "changes"

private fun formatWhole(value: Float): String =
    String.format(Locale.ROOT, "%.0f", value.coerceAtLeast(0f))

private fun formatOneDecimal(value: Float): String =
    String.format(Locale.ROOT, "%.1f", value.coerceAtLeast(0f))
