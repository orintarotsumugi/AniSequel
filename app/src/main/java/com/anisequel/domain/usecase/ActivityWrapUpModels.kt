/*
 * Contains Wrap-Up scheduling and recap logic originally written for AniSequel.
 * The open-ended streak flag and comparison wording added on 2026-12-26 are
 * adapted behaviour from AniSync (https://github.com/Marco-9456/AniSync) by
 * Marco-9456 / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed
 * under the GNU General Public License v3.0. Upstream references:
 * ActivityInsights.kt and PeriodChange.kt. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.domain.usecase

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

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

/** One month that has activity or completions in the history, newest first. */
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
    /** Full weekday name, for copy such as "Mondays". */
    val fullLabel: String,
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

/**
 * One anime title reduced to the fields a wrap-up card can show.
 *
 * Built from the profile's anime list rather than a second API request: the list
 * query already requests scores (normalised to POINT_100), progress, episode
 * counts and completion dates, which is everything the year-in-review cards
 * need. Numeric fields are nullable where AniList genuinely omits them - a
 * title with no announced episode count is not a title with zero episodes.
 */
data class WrapUpTitle(
    val mediaId: Int,
    val title: String,
    val format: String? = null,
    /** The viewer's score on AniList's 0..100 scale, or null when unscored. */
    val score: Double? = null,
    val watchedEpisodes: Int = 0,
    val totalEpisodes: Int? = null,
    val isCompleted: Boolean = false,
    val completedYear: Int? = null,
    val completedMonth: Int? = null,
    val completedDay: Int? = null,
    /** Fuzzy completion date as AniList prints it, e.g. "Nov 2026" or "2026". */
    val completedLabel: String? = null,
    /** AniList's list status token for the entry, when the list supplied one. */
    val status: String? = null,
    /** Poster URL from the list's cover image, when AniList supplied one. */
    val coverUrl: String? = null,
    /** True when the entry came from the manga list instead of the anime list. */
    val isManga: Boolean = false,
    /** Chapters read for a manga entry; stays zero for anime rows. */
    val chaptersRead: Int = 0,
    val totalChapters: Int? = null,
    val totalVolumes: Int? = null
) {
    /** The completion date at day precision when AniList supplied a year. */
    val completedOn: LocalDate?
        get() {
            val year = completedYear ?: return null
            val month = completedMonth ?: 1
            val day = completedDay ?: 1
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
}

/**
 * Cross-list highlights that are not tied to one month or year.
 *
 * [completedTitles] keeps every completed title so the screen can filter it for
 * whichever period the reader picks. The ranked lists are capped for drawing;
 * the tallies beside them count the whole list so a card never says "Top 5" while
 * claiming five is all there is.
 */
data class WrapUpLibraryHighlights(
    val completedCount: Int = 0,
    val mostWatched: List<WrapUpTitle> = emptyList(),
    val topRated: List<WrapUpTitle> = emptyList(),
    /** Mean of the scored list entries on POINT_100, or the stats mean. */
    val averageScore: Double? = null,
    val scoredCount: Int = 0,
    /** Scored titles grouped into out-of-ten bands, highest band first. */
    val scoreBands: List<WrapUpNamedCount> = emptyList(),
    /** List entries grouped by anime format (TV, Movie, OVA...). */
    val topFormats: List<WrapUpNamedCount> = emptyList(),
    /** The month with the most completion dates, or null when none are dated. */
    val bestCompletionMonth: WrapUpNamedCount? = null,
    val earliestCompletedDate: LocalDate? = null,
    val completedTitles: List<WrapUpTitle> = emptyList()
) {
    val hasTitles: Boolean
        get() = completedCount > 0 || mostWatched.isNotEmpty() || topRated.isNotEmpty()
}

/**
 * A named watch-hours tier for the "what level otaku are you" card.
 *
 * [rank] is one-based so the UI can print "Level 3" without every call site
 * remembering that the thresholds are zero-based. [progress] is the fraction of
 * the way from this tier's floor to the next tier's floor, already clamped to
 * 0f..1f; the top tier is always 1f.
 */
data class WrapUpOtakuLevel(
    val rank: Int,
    val title: String,
    val blurb: String,
    val hoursFloor: Int,
    val watchHours: Int,
    val nextTitle: String? = null,
    val nextHoursFloor: Int? = null,
    val progress: Float = 0f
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
    /** True when the streak may extend before the oldest history day kept. */
    val longestStreakOpenEnded: Boolean = false,
    /** Consecutive active days ending on the period's last elapsed day. */
    val currentStreak: Int,
    val busiestDate: LocalDate?,
    val busiestAmount: Int,
    val averagePerDay: Float,
    val averagePerActiveDay: Float,
    val weekdays: List<WrapUpWeekday>,
    val bars: List<WrapUpBar>,
    val comparison: WrapUpComparison?,
    val facts: List<WrapUpFact>,
    /** Completed anime whose completion date falls in this period, newest first. */
    val completedTitles: List<WrapUpTitle> = emptyList(),
    val completedCount: Int = 0,
    val completedEpisodes: Int = 0,
    /** Completed manga whose completion date falls in this period, newest first. */
    val completedMangaTitles: List<WrapUpTitle> = emptyList(),
    val completedMangaCount: Int = 0,
    val completedChapters: Int = 0
) {
    val hasActivity: Boolean get() = totalChanges > 0
}

/** A named leader or bucket in one of AniList's distributions. */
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
    /** Ranked genre distribution from the profile statistics. */
    val topGenres: List<WrapUpNamedCount> = emptyList(),
    /** Entry counts per list status, anime and manga combined. */
    val listStatuses: List<WrapUpNamedCount> = emptyList(),
    /** Share of listed entries marked Completed, 0f..1f, or null if no entries. */
    val completionRate: Float? = null,
    val topStudio: WrapUpNamedCount? = null,
    val topVoiceActor: WrapUpNamedCount? = null,
    val topStartYear: WrapUpNamedCount? = null,
    /** Ranked AniList tag distribution, merged across anime and manga. */
    val topTags: List<WrapUpNamedCount> = emptyList(),
    /** Ranked release years of the titles on both lists. */
    val topReleaseYears: List<WrapUpNamedCount> = emptyList(),
    /** Ranked studios from AniList's profile statistics. */
    val topStudios: List<WrapUpNamedCount> = emptyList(),
    /** Ranked voice actors, excluding AniList's placeholder "Unknown". */
    val topVoiceActors: List<WrapUpNamedCount> = emptyList(),
    /** Ranked credited staff from AniList's profile statistics. */
    val topStaff: List<WrapUpNamedCount> = emptyList(),
    /** Ranked countries of origin shown by AniList as country names. */
    val topCountries: List<WrapUpNamedCount> = emptyList(),
    /** Ranked years in which entries were added to the lists. */
    val topStartYears: List<WrapUpNamedCount> = emptyList(),
    val firstActiveDate: LocalDate? = null,
    val lastActiveDate: LocalDate? = null,
    val activeDays: Int = 0,
    val longestStreak: Int = 0,
    val longestStreakOpenEnded: Boolean = false
) {
    /** Watch time is the only input to the Otaku Level tier; zero minutes has no tier to show. */
    val hasWatchTime: Boolean get() = minutesWatched > 0L
}

/**
 * The profile's activity history and list reshaped for the Wrap-Up page.
 *
 * Keeps the folded active days and computes a [WrapUpPeriodRecap] on demand for
 * whichever period the reader picks. The history AniList returns is one entry
 * per active day, usually a couple of years long, so filtering it per selection
 * is cheap and avoids precomputing every month and year up front. The list-based
 * parts arrive separately through [library] and are allowed to be empty while a
 * borrowed profile's list is still being fetched.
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
    val library: WrapUpLibraryHighlights = WrapUpLibraryHighlights(),
    /** Manga counterparts of [library]; kept separate so each card can name its medium. */
    val mangaLibrary: WrapUpLibraryHighlights = WrapUpLibraryHighlights(),
    val today: LocalDate = LocalDate.of(1970, 1, 1)
) {
    val hasActivity: Boolean
        get() = days.isNotEmpty() || library.hasTitles || mangaLibrary.hasTitles ||
            lifetime.animeCount > 0 || lifetime.mangaCount > 0 ||
            lifetime.episodesWatched > 0 || lifetime.minutesWatched > 0 ||
            lifetime.chaptersRead > 0 || lifetime.volumesRead > 0

    /** The lifetime watch-hours tier shown on the Otaku Level card. */
    val otakuLevel: WrapUpOtakuLevel
        get() = buildOtakuLevel(lifetime.minutesWatched)

    /** The recap for [selection], or an empty recap when there is nothing to show. */
    fun recap(selection: WrapUpSelection): WrapUpPeriodRecap {
        val completed = completedForSelection(selection)
        val completedAnime = completed.filterNot { it.isManga }
        val completedManga = completed.filter { it.isManga }
        val range = periodRange(selection) ?: return emptyRecap(selection).copy(
            // An undated completed title has no day span, so periodRange() is null
            // even though the all-time recap has a completion to show. Returning
            // the bare empty recap dropped it while hasActivity stayed true.
            subtitle = if (completed.isNotEmpty()) "No dated activity" else "No activity yet",
            completedTitles = completedAnime.take(WRAP_UP_COMPLETED_TITLE_LIMIT),
            completedCount = completedAnime.size,
            completedEpisodes = completedAnime.sumOf { it.watchedEpisodes },
            completedMangaTitles = completedManga.take(WRAP_UP_COMPLETED_TITLE_LIMIT),
            completedMangaCount = completedManga.size,
            completedChapters = completedManga.sumOf { it.chaptersRead }
        )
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
        val consistency = if (daysInPeriod > 0) activeDays.toFloat() / daysInPeriod else 0f
        val averagePerDay = if (daysInPeriod > 0) total.toFloat() / daysInPeriod else 0f
        val averagePerActiveDay = if (activeDays > 0) total.toFloat() / activeDays else 0f
        val streakRun = longestStreakRun(periodDays)
        val longest = streakRun.length
        val longestOpenEnded = isOpenEndedStreak(
            streakStart = streakRun.start,
            historyStart = days.firstOrNull()?.date,
            historyEnd = days.lastOrNull()?.date
        )
        return WrapUpPeriodRecap(
            selection = selection,
            title = title,
            subtitle = subtitle,
            startDate = range.start,
            endDate = lastDay,
            daysInPeriod = daysInPeriod,
            totalChanges = total,
            activeDays = activeDays,
            consistency = consistency,
            longestStreak = longest,
            longestStreakOpenEnded = longestOpenEnded,
            currentStreak = currentStreak(periodDays, lastDay),
            busiestDate = busiest?.date,
            busiestAmount = busiest?.amount ?: 0,
            averagePerDay = averagePerDay,
            averagePerActiveDay = averagePerActiveDay,
            weekdays = weekdays,
            bars = buildBars(selection, range.start, range.end, lastDay, periodDays),
            comparison = comparison,
            facts = buildFacts(
                today = today,
                daysInPeriod = daysInPeriod,
                totalChanges = total,
                activeDays = activeDays,
                consistency = consistency,
                longestStreak = longest,
                longestStreakOpenEnded = longestOpenEnded,
                busiest = busiest,
                averagePerActiveDay = averagePerActiveDay,
                comparison = comparison
            ),
            completedTitles = completedAnime.take(WRAP_UP_COMPLETED_TITLE_LIMIT),
            completedCount = completedAnime.size,
            completedEpisodes = completedAnime.sumOf { it.watchedEpisodes },
            completedMangaTitles = completedManga.take(WRAP_UP_COMPLETED_TITLE_LIMIT),
            completedMangaCount = completedManga.size,
            completedChapters = completedManga.sumOf { it.chaptersRead }
        )
    }

    fun isDefaultMonth(selection: WrapUpSelection): Boolean = selection == defaultSelection

    private fun completedForSelection(selection: WrapUpSelection): List<WrapUpTitle> {
        val source = (library.completedTitles + mangaLibrary.completedTitles)
            .distinctBy { it.mediaId to it.isManga }
        val matches = source.filter { title ->
            if (completionAfterToday(title, today)) return@filter false
            when (selection.type) {
                WrapUpPeriodType.MONTH -> title.completedYear == selection.year &&
                    title.completedMonth == selection.month
                WrapUpPeriodType.YEAR -> title.completedYear == selection.year
                WrapUpPeriodType.ALL_TIME -> title.isCompleted || title.completedYear != null
            }
        }
        return matches.sortedWith(
            compareByDescending<WrapUpTitle> { it.completedOn?.toEpochDay() ?: Long.MIN_VALUE }
                .thenByDescending { it.score ?: 0.0 }
                .thenByDescending { if (it.isManga) it.chaptersRead else it.watchedEpisodes }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
    }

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
            // A completion date can predate the oldest activity bucket (a list
            // imported with finished dates but no feed history), so start from
            // whichever of the two is earlier instead of preferring activity.
            // With neither, there is no span to describe; falling back to today
            // made an empty recap claim "Since today" and "0 of 1 day".
            val first = listOfNotNull(
                days.minOfOrNull { it.date },
                library.earliestCompletedDate?.takeIf { !it.isAfter(today) },
                mangaLibrary.earliestCompletedDate?.takeIf { !it.isAfter(today) }
            ).minOrNull() ?: return null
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
        // A period that has not started yet has nothing to compare; building
        // against the previous period turned the future month's empty recap
        // into a negative comparison fact.
        if (range.start.isAfter(today)) return null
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
            longestStreakOpenEnded = false,
            busiest = null,
            averagePerActiveDay = 0f,
            comparison = null
        )
    )

    private fun periodTitle(selection: WrapUpSelection): String = when (selection.type) {
        WrapUpPeriodType.MONTH -> {
            val month = selection.month?.let { runCatching { YearMonth.of(selection.year ?: 0, it) } }
                ?.getOrNull()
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
                // Span the recap's own range (earliest activity or completion
                // through today), not just the days that happened to have
                // activity: a year whose only entry was a completion still
                // belongs on the all-time timeline.
                val firstYear = start.year
                val lastYear = lastDay.year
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
        // Highlight the first bucket that hits the peak. This used to tint every
        // equal column, which made "the peak" read as several.
        var marked = false
        return raw.map { bar ->
            if (!marked && peak > 0 && bar.changes == peak) {
                marked = true
                bar.copy(highlight = true)
            } else {
                bar
            }
        }
    }

    private fun buildFacts(
        today: LocalDate,
        daysInPeriod: Int,
        totalChanges: Int,
        activeDays: Int,
        consistency: Float,
        longestStreak: Int,
        longestStreakOpenEnded: Boolean,
        busiest: WrapUpDay?,
        averagePerActiveDay: Float,
        comparison: WrapUpComparison?
    ): List<WrapUpFact> {
        val facts = buildBaseFacts(
            today = today,
            daysInPeriod = daysInPeriod,
            activeDays = activeDays,
            consistency = consistency,
            longestStreak = longestStreak,
            longestStreakOpenEnded = longestStreakOpenEnded,
            busiest = busiest,
            averagePerActiveDay = averagePerActiveDay
        )
        return if (comparison != null) {
            facts + comparisonFact(comparison, totalChanges)
        } else {
            facts
        }
    }

    private fun buildBaseFacts(
        today: LocalDate,
        daysInPeriod: Int,
        activeDays: Int,
        consistency: Float,
        longestStreak: Int,
        longestStreakOpenEnded: Boolean,
        busiest: WrapUpDay?,
        averagePerActiveDay: Float
    ): List<WrapUpFact> {
        val percent = (consistency * 100f).coerceIn(0f, 100f)
        return listOf(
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
                value = dayCountLabel(longestStreak, longestStreakOpenEnded),
                detail = streakDetail(longestStreak, daysInPeriod, longestStreakOpenEnded)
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
    }

    private fun streakDetail(longestStreak: Int, daysInPeriod: Int, openEnded: Boolean): String = when {
        longestStreak <= 0 -> "no run yet"
        openEnded -> "every day in the available history"
        daysInPeriod > 0 && longestStreak >= daysInPeriod -> "every day"
        else -> "consecutive active days"
    }

    private fun comparisonFact(
        comparison: WrapUpComparison,
        totalChanges: Int
    ): WrapUpFact = WrapUpFact(
        icon = WrapUpFactIcon.COMPARISON,
        label = "vs ${comparison.previousLabel}",
        value = comparisonValue(comparison, totalChanges),
        detail = comparisonDetail(comparison, totalChanges)
    )

    private fun comparisonValue(comparison: WrapUpComparison, totalChanges: Int): String = when {
        !comparison.hasPreviousActivity && totalChanges == 0 -> "0"
        !comparison.hasPreviousActivity -> "+${comparison.deltaChanges}"
        comparison.percentChange != null -> {
            val pct = (comparison.percentChange * 100f).roundToInt()
            // A tiny drop rounded to zero used to print "-0%", which reads like
            // an arithmetic error rather than "about the same".
            when {
                pct == 0 -> "0%"
                pct > 0 -> "+$pct%"
                else -> "$pct%"
            }
        }
        comparison.deltaChanges > 0 -> "+${comparison.deltaChanges}"
        else -> comparison.deltaChanges.toString()
    }

    private fun comparisonDetail(comparison: WrapUpComparison, totalChanges: Int): String = when {
        !comparison.hasPreviousActivity ->
            "no activity in ${comparison.previousLabel}"

        comparison.deltaChanges == 0 -> "same ${changeWord(comparison.previousChanges)}"
        else -> comparisonRatioWording(totalChanges, comparison.previousChanges) ?: if (comparison.deltaChanges > 0) {
            "${comparison.deltaChanges} more ${changeWord(comparison.deltaChanges)}"
        } else {
            "${-comparison.deltaChanges} fewer ${changeWord(-comparison.deltaChanges)}"
        }
    }

    private fun weekdayTallies(periodDays: List<WrapUpDay>): List<WrapUpWeekday> =
        DayOfWeek.entries.map { day ->
            val onDay = periodDays.filter { it.date.dayOfWeek == day }
            WrapUpWeekday(
                dayOfWeek = day,
                label = day.name.take(3).lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) },
                fullLabel = day.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) },
                changes = onDay.sumOf { it.amount },
                activeDays = onDay.size
            )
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

private const val WRAP_UP_COMPLETED_TITLE_LIMIT = 6

private data class OtakuTier(val hoursFloor: Int, val title: String, val blurb: String)

private val OTAKU_TIERS = listOf(
    OtakuTier(0, "Newcomer", "The first episode is the hardest - and you already pressed play."),
    OtakuTier(10, "Weekend Watcher", "A few series in and the watchlist is starting to grow."),
    OtakuTier(50, "Seasonal Regular", "You know what is airing this season without checking."),
    OtakuTier(150, "Binge Cadet", "One more episode is a sentence you have said before."),
    OtakuTier(400, "Certified Otaku", "Hundreds of hours in and still finding the next favourite."),
    OtakuTier(800, "Studio Scholar", "You notice the animation studio before the synopsis."),
    OtakuTier(1500, "Anime Veteran", "You have seen eras of anime come and go."),
    OtakuTier(3000, "Living Legend", "Your watch history is a genre archive of its own.")
)

internal fun buildOtakuLevel(minutesWatched: Long): WrapUpOtakuLevel {
    val hours = (minutesWatched.coerceAtLeast(0L) / 60L).toInt()
    val minutesAsHours = minutesWatched.coerceAtLeast(0L).toFloat() / 60f
    val index = OTAKU_TIERS.indexOfLast { hours >= it.hoursFloor }.coerceAtLeast(0)
    val current = OTAKU_TIERS[index]
    val next = OTAKU_TIERS.getOrNull(index + 1)
    val progress = if (next == null) {
        1f
    } else {
        val span = (next.hoursFloor - current.hoursFloor).toFloat().coerceAtLeast(1f)
        ((minutesAsHours - current.hoursFloor) / span).coerceIn(0f, 1f)
    }
    return WrapUpOtakuLevel(
        rank = index + 1,
        title = current.title,
        blurb = current.blurb,
        hoursFloor = current.hoursFloor,
        watchHours = hours,
        nextTitle = next?.title,
        nextHoursFloor = next?.hoursFloor,
        progress = progress
    )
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

/** One shared day count so UI and export do not produce "1 days". */
internal fun dayCountLabel(count: Int, openEnded: Boolean = false): String =
    if (openEnded) "$count+ ${dayWord(count)}" else "$count ${dayWord(count)}"

/** The compact episode count used by title rows and completion summaries. */
internal fun episodeCountLabel(count: Int): String = "$count ${if (count == 1) "ep" else "eps"}"

/** The chapter count used by manga title rows and completion summaries. */
internal fun chapterCountLabel(count: Int): String =
    "$count ${if (count == 1) "chapter" else "chapters"}"

private fun changeWord(count: Int): String = if (count == 1) "change" else "changes"

private fun formatWhole(value: Float): String =
    String.format(Locale.ROOT, "%.0f", value.coerceAtLeast(0f))

private fun formatOneDecimal(value: Float): String =
    String.format(Locale.ROOT, "%.1f", value.coerceAtLeast(0f))
