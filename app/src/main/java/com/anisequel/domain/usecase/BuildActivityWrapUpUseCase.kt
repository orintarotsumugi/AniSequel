/*
 * Contains Wrap-Up assembly logic originally written for AniSequel. The
 * lifetime open-ended streak heuristic added on 2026-12-26 is adapted
 * behaviour from AniSync (https://github.com/Marco-9456/AniSync) by Marco-9456
 * / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed under the GNU
 * General Public License v3.0. Upstream reference: ActivityInsights.kt. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.domain.usecase

import com.anisequel.data.model.ActivityHistoryDay
import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.MediaListCollection
import com.anisequel.data.model.MediaListEntryItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale

/**
 * Turns AniList's activity history, statistics and anime list into the Wrap-Up
 * model.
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
 * The per-title cards reuse the profile's anime list instead of asking AniList a
 * second time: `GET_USER_ANIME_LIST` already selects `completedAt`, progress,
 * episode counts and the POINT_100 score. That list can be absent (a stranger's
 * profile whose list has not been opened, or a failed fetch) while the history
 * and statistics are still present, so every list-derived section is empty rather
 * than assumed.
 *
 * ## UTC day boundaries
 *
 * Dates are read in UTC, matching [BuildActivityCalendarUseCase]. AniList
 * buckets its days by its own boundary and the timestamps land near 20:00-21:00
 * UTC; converting in the device's zone would move a day's activity whenever the
 * reader travels and make two phones disagree about the same month.
 *
 * ## Completion dates are fuzzy
 *
 * AniList's `completedAt` can have only a year, or a month and a year. A title
 * with a year-only date belongs to its year's recap but never to a month's, and
 * a title with no completion date is kept out of every dated period instead of
 * being guessed into the month the viewer last touched it.
 */
class BuildActivityWrapUpUseCase {

    operator fun invoke(
        history: List<ActivityHistoryDay>?,
        animeStats: AnimeStats? = null,
        mangaStats: MangaStats? = null,
        collection: MediaListCollection? = null,
        today: LocalDate = LocalDate.now(ZoneOffset.UTC),
        mangaCollection: MediaListCollection? = null
    ): ActivityWrapUp {
        val folded = foldHistory(history, today)
        val titles = buildTitles(collection, isManga = false)
        val mangaTitles = buildTitles(mangaCollection, isManga = true)
        val library = buildLibrary(
            titles = titles,
            fallbackMeanScore = animeStats?.meanScore,
            today = today,
            isManga = false,
            // The one Best month card covers both media, so the anime library
            // carries the combined completion tally. A manga-only profile still
            // gets that card even though its anime library has no titles.
            bestMonthTitles = titles + mangaTitles
        )
        val mangaLibrary = buildLibrary(
            titles = mangaTitles,
            fallbackMeanScore = mangaStats?.meanScore,
            today = today,
            isManga = true
        )
        val currentYm = YearMonth.from(today)

        // A dated completion after today is not part of any elapsed period;
        // folding it into the month/year options offered a future recap that
        // could never match real history.
        val completingTitles = (titles + mangaTitles).filter { title ->
            (title.isCompleted || title.completedYear != null) &&
                !completionAfterToday(title, today)
        }
        val activityMonths = folded.map { YearMonth.from(it.date) }
        val completionMonths = completingTitles.mapNotNull { title ->
            val year = title.completedYear ?: return@mapNotNull null
            val month = title.completedMonth ?: return@mapNotNull null
            runCatching { YearMonth.of(year, month) }.getOrNull()
        }
        val months = (activityMonths + completionMonths)
            .filter { !it.isAfter(currentYm) }
            .distinct()
            .sortedDescending()
            .map { ym ->
                WrapUpMonthOption(
                    year = ym.year,
                    month = ym.monthValue,
                    label = "${shortMonth(ym.monthValue)} ${ym.year}"
                )
            }
        val years = (
            folded.map { it.date.year } +
                completingTitles.mapNotNull { it.completedYear }
            )
            .filter { it in 1..today.year }
            .distinct()
            .sortedDescending()

        val latestCompleted = months.firstOrNull { option ->
            YearMonth.of(option.year, option.month).isBefore(currentYm)
        }
        val defaultSelection = when {
            latestCompleted != null -> latestCompleted.selection
            months.isNotEmpty() -> months.first().selection
            years.isNotEmpty() -> WrapUpSelection.year(years.first())
            else -> WrapUpSelection.allTime
        }

        return ActivityWrapUp(
            days = folded,
            months = months,
            years = years,
            defaultSelection = defaultSelection,
            lifetime = buildLifetime(animeStats, mangaStats, folded, titles, mangaTitles),
            library = library,
            mangaLibrary = mangaLibrary,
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

    /**
     * One row per anime on the list, de-duplicated the same way the Library is.
     *
     * Entries with no status are the ones a viewer removed from every list and
     * must not be counted as watched; media with an explicit non-anime type is
     * skipped even though the query asks for anime, because fixtures can mix.
     */
    private fun buildTitles(
        collection: MediaListCollection?,
        isManga: Boolean
    ): List<WrapUpTitle> =
        collection?.lists
            ?.flatMap { it.entries.orEmpty() }
            .orEmpty()
            .asSequence()
            // A blank status is the same as no status: AniList can return an
            // empty string for an entry pulled off every list, and counting
            // it as watched inflated the lifetime list totals.
            .filter { !it.status.isNullOrBlank() }
            .filter { entry ->
                val type = entry.media.type?.uppercase(Locale.ROOT)
                val expected = if (isManga) "MANGA" else "ANIME"
                type == null || type == expected
            }
            .distinctBy { it.media.id }
            .map { it.toWrapUpTitle(isManga) }
            .toList()

    private data class CompletionDateParts(
        val year: Int?,
        val month: Int?,
        val day: Int?
    )

    private fun MediaListEntryItem.completionDateParts(): CompletionDateParts {
        val completedDate = completedAt?.takeIf { (it.year ?: 0) > 0 }
        val year = completedDate?.year?.takeIf { it > 0 }
        val month = if (year != null) completedDate.month.takeIf { it in 1..12 } else null
        // AniList's fuzzy dates occasionally carry a day that does not exist in
        // that month (e.g. Feb 30). Leaving it in made completedOn() silently
        // return null, which lost the title from sorting and the all-time span.
        val day = if (year != null && month != null) {
            val lastDay = runCatching { YearMonth.of(year, month).lengthOfMonth() }.getOrNull()
            completedDate.day.takeIf { value -> lastDay != null && value in 1..lastDay }
        } else {
            null
        }
        return CompletionDateParts(year = year, month = month, day = day)
    }

    private fun watchedAmount(
        isManga: Boolean,
        isCompleted: Boolean,
        progress: Int,
        totalEpisodes: Int?,
        totalChapters: Int?
    ): Int = when {
        isCompleted && progress > 0 -> progress
        isCompleted -> (if (isManga) totalChapters else totalEpisodes) ?: 0
        else -> progress
    }

    private fun MediaListEntryItem.toWrapUpTitle(isManga: Boolean): WrapUpTitle {
        val media = media
        val isCompleted = status?.uppercase(Locale.ROOT) == "COMPLETED"
        val totalEpisodes = if (isManga) null else media.episodes?.takeIf { it > 0 }
        val totalChapters = if (isManga) media.chapters?.takeIf { it > 0 } else null
        val totalVolumes = if (isManga) media.volumes?.takeIf { it > 0 } else null
        val progress = progress?.coerceAtLeast(0) ?: 0
        val watched = watchedAmount(
            isManga = isManga,
            isCompleted = isCompleted,
            progress = progress,
            totalEpisodes = totalEpisodes,
            totalChapters = totalChapters
        )
        val completedDate = completedAt?.takeIf { (it.year ?: 0) > 0 }
        val completedParts = completionDateParts()
        val score = score?.takeIf { it > 0.0 }
        return WrapUpTitle(
            mediaId = media.id,
            title = media.title?.displayTitle ?: "Title #${media.id}",
            format = media.format,
            score = score,
            watchedEpisodes = if (isManga) 0 else watched,
            totalEpisodes = totalEpisodes,
            isCompleted = isCompleted,
            completedYear = completedParts.year,
            completedMonth = completedParts.month,
            completedDay = completedParts.day,
            completedLabel = completedDate?.formatted,
            status = status,
            coverUrl = media.coverImage?.bestUrl,
            isManga = isManga,
            chaptersRead = if (isManga) watched else 0,
            totalChapters = totalChapters,
            totalVolumes = totalVolumes
        )
    }

    private fun buildLibrary(
        titles: List<WrapUpTitle>,
        fallbackMeanScore: Double?,
        today: LocalDate,
        isManga: Boolean,
        bestMonthTitles: List<WrapUpTitle> = titles
    ): WrapUpLibraryHighlights {
        val completed = titles
            .filter { (it.isCompleted || it.completedYear != null) && !completionAfterToday(it, today) }
            .sortedWith(
                compareByDescending<WrapUpTitle> { it.completedOn?.toEpochDay() ?: Long.MIN_VALUE }
                    .thenByDescending { it.score ?: 0.0 }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
        val progressOf: (WrapUpTitle) -> Int =
            if (isManga) { title -> title.chaptersRead } else { title -> title.watchedEpisodes }
        val mostWatched = titles
            .filter { progressOf(it) > 0 }
            .sortedWith(
                compareByDescending<WrapUpTitle> { progressOf(it) }
                    .thenByDescending { it.score ?: 0.0 }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .take(WRAP_UP_LIST_LIMIT)
        val topRated = titles
            .filter { (it.score ?: 0.0) > 0.0 }
            .sortedWith(
                compareByDescending<WrapUpTitle> { it.score ?: 0.0 }
                    .thenByDescending { progressOf(it) }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .take(WRAP_UP_LIST_LIMIT)
        val scored = titles.mapNotNull { it.score?.takeIf { score -> score > 0.0 } }
        val average = when {
            scored.isNotEmpty() -> scored.average()
            fallbackMeanScore?.let { it > 0.0 } == true -> fallbackMeanScore
            else -> null
        }
        val earliest = completed
            .mapNotNull { title -> title.completedOn?.takeIf { !it.isAfter(today) } }
            .minOrNull()
        return WrapUpLibraryHighlights(
            completedCount = completed.size,
            mostWatched = mostWatched,
            topRated = topRated,
            averageScore = average,
            scoredCount = scored.size,
            scoreBands = buildScoreBands(titles),
            topFormats = buildFormatBreakdown(titles),
            bestCompletionMonth = buildBestCompletionMonth(bestMonthTitles, today),
            earliestCompletedDate = earliest,
            completedTitles = completed
        )
    }

    private fun buildLifetime(
        animeStats: AnimeStats?,
        mangaStats: MangaStats?,
        days: List<WrapUpDay>,
        titles: List<WrapUpTitle>,
        mangaTitles: List<WrapUpTitle>
    ): WrapUpLifetimeStats {
        val first = days.firstOrNull()?.date
        val last = days.lastOrNull()?.date
        val streakRun = longestStreakRun(days)
        val topGenres = buildTopGenres(animeStats, mangaStats)
        val statusInsights = buildStatusInsights(animeStats, mangaStats, titles + mangaTitles)
        // The profile statistics block can be absent or zeroed (a borrowed
        // profile whose stats have not loaded yet). The list entries already
        // carry progress and episode counts, so fall back to them instead of
        // showing a lifetime card of zeros beside a populated list.
        val animeCount = animeStats?.count?.takeIf { it > 0 } ?: titles.size
        val mangaCount = mangaStats?.count?.takeIf { it > 0 } ?: mangaTitles.size
        val episodesWatched = animeStats?.episodesWatched?.takeIf { it > 0 }
            ?: titles.sumOf { it.watchedEpisodes }
        val chaptersRead = mangaStats?.chaptersRead?.takeIf { it > 0L }
            ?: mangaTitles.sumOf { it.chaptersRead.toLong() }
        val volumesRead = mangaStats?.volumesRead?.takeIf { it > 0L }
            ?: mangaTitles.filter { it.isCompleted }.sumOf { it.totalVolumes ?: 0 }.toLong()
        // Same fallback for the mean score: a borrowed profile can answer the
        // list before statistics loaded, and the per-title scores already give
        // the average the score card shows.
        val scoredTitles = titles.mapNotNull { it.score?.takeIf { score -> score > 0.0 } }
        val scoredManga = mangaTitles.mapNotNull { it.score?.takeIf { score -> score > 0.0 } }
        val animeMeanScore = animeStats?.meanScore?.takeIf { it > 0.0 }
            ?: scoredTitles.takeIf { it.isNotEmpty() }?.average()
        val mangaMeanScore = mangaStats?.meanScore?.takeIf { it > 0.0 }
            ?: scoredManga.takeIf { it.isNotEmpty() }?.average()
        return WrapUpLifetimeStats(
            animeCount = animeCount,
            mangaCount = mangaCount,
            episodesWatched = episodesWatched,
            minutesWatched = animeStats?.minutesWatched ?: 0L,
            chaptersRead = chaptersRead,
            volumesRead = volumesRead,
            animeMeanScore = animeMeanScore,
            mangaMeanScore = mangaMeanScore,
            topGenre = topGenres.firstOrNull(),
            topGenres = topGenres,
            listStatuses = statusInsights.statuses,
            completionRate = statusInsights.completionRate,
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
                // Merge both media: preferring anime whenever it had a row hid
                // the release era a manga-heavy or mixed profile actually
                // started most of its library in.
                candidates = animeStats?.startYears?.mapNotNull { row ->
                    row.startYear?.let { "$it" to (row.count ?: 0) }
                }.orEmpty() + mangaStats?.startYears?.mapNotNull { row ->
                    row.startYear?.let { "$it" to (row.count ?: 0) }
                }.orEmpty()
            ),
            firstActiveDate = first,
            lastActiveDate = last,
            activeDays = days.size,
            longestStreak = streakRun.length,
            longestStreakOpenEnded = isOpenEndedStreak(
                streakStart = streakRun.start,
                historyStart = first,
                historyEnd = last
            )
        )
    }

    private fun topNamed(candidates: List<Pair<String, Int>>): WrapUpNamedCount? =
        candidates
            .mapNotNull { (name, count) ->
                name.trim().takeIf { it.isNotEmpty() && count > 0 }?.let { it to count }
            }
            // Fold casing variants of the same name before ranking so they add
            // up instead of splitting one leader into two losers. The spelling
            // is the lexicographically smallest variant so input order cannot
            // change what the card prints.
            .groupBy({ it.first.lowercase(Locale.ROOT) }, { it })
            .map { (_, rows) ->
                WrapUpNamedCount(
                    name = rows.minOf { it.first },
                    count = rows.sumOf { it.second }
                )
            }
            // AniList returns rows in no guaranteed order; two studios tied at
            // the top used to flip between recomputations. Name order makes
            // the leader stable and the exported card reproducible.
            .sortedWith(
                compareByDescending<WrapUpNamedCount> { it.count }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
            .firstOrNull()

    private companion object {
        const val WRAP_UP_LIST_LIMIT = 5
    }
}

private fun fullMonth(month: Int): String =
    java.time.Month.of(month).name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }

private fun shortMonth(month: Int): String = fullMonth(month).take(3)
