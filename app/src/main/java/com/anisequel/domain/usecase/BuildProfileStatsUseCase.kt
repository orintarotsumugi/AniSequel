/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: adapted the Anime/Manga and Count/Hours-or-Chapters/
 * Mean Score model and the score conversion table from `profile/StatsFragment.kt`,
 * `profile/StatsViewModel.kt`, `profile/StatCharts.kt` and `getUserStatistics()`
 * in `connections/anilist/AnilistQueries.kt`. Reimplemented as a pure AniSequel
 * use case that shapes the rows into the existing BucketTally/SegmentTally chart
 * contract, merges duplicate status tokens and falls back to ListInsights/
 * ListEntryInsights for cached payloads; no upstream Android or Compose code
 * was copied.
 *
 * Changes on 2026-12-23 (Stats redesign): kept the person/studio id and portrait
 * URL from each statistics row and added PeopleTally-returning chart methods so
 * the People cards can show avatars and open the matching person or studio page.
 */

package com.anisequel.domain.usecase

import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.UserCountryStatistic
import com.anisequel.data.model.UserFormatStatistic
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserLengthStatistic
import com.anisequel.data.model.UserReleaseYearStatistic
import com.anisequel.data.model.UserScoreStatistic
import com.anisequel.data.model.UserStaffStatistic
import com.anisequel.data.model.UserStartYearStatistic
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.data.model.UserStudioStatistic
import com.anisequel.data.model.UserTagStatistic
import com.anisequel.data.model.UserVoiceActorStatistic
import com.anisequel.data.model.countryName
import com.anisequel.domain.list.ListStatuses
import kotlin.math.roundToInt

/**
 * Which list the Stats tab is reading.
 *
 * Dantotsu's Stats screen has the same Anime/Manga switch; AniSequel's previous
 * chart builder only knew the anime aggregates, so a manga-only reader had
 * almost no statistics to look at.
 */
enum class StatsMediaType(val label: String) {
    ANIME("Anime"),
    MANGA("Manga")
}

/**
 * Which measure every chart is drawn in.
 *
 * The API answers all three for every distribution row:
 *
 *  - Count: how many entries are in the bucket.
 *  - Time: hours watched for anime, chapters read for manga.
 *  - Mean score: the row's own mean score, out of 100.
 *
 * Keeping this as one enum rather than three parallel chart builders is what
 * stops one card from silently showing entry counts while another shows hours.
 */
enum class StatsMetric {
    COUNT,
    TIME,
    MEAN_SCORE;

    fun label(mediaType: StatsMediaType): String = when (this) {
        COUNT -> "Count"
        TIME -> if (mediaType == StatsMediaType.ANIME) "Hours" else "Chapters"
        MEAN_SCORE -> "Mean Score"
    }

    fun description(mediaType: StatsMediaType): String = when (this) {
        COUNT -> if (mediaType == StatsMediaType.ANIME) "Entries on the list" else "Manga entries on the list"
        TIME -> if (mediaType == StatsMediaType.ANIME) "Hours watched" else "Chapters read"
        MEAN_SCORE -> "Mean score out of 100"
    }
}

/** One AniList statistics row, kept with all three measures so the metric can change without a refetch. */
data class ProfileStatRow(
    val label: String,
    val count: Int = 0,
    val minutesWatched: Long = 0L,
    val chaptersRead: Long = 0L,
    val meanScore: Double? = null,
    /** Raw numeric position for charts that must stay chronological (years, score bands). */
    val sortKey: Long? = null,
    /** AniList id for people and studios; null for the aggregate-only rows. */
    val id: Int? = null,
    /** Portrait URL where AniList exposes one (voice actors and staff, no studios). */
    val imageUrl: String? = null
)

/** One ranked person or studio row with the identity the People card needs. */
data class PeopleTally(
    val label: String,
    val value: Int,
    /** [value] as a fraction of the largest row in this same list, 0f..1f. */
    val share: Float,
    val id: Int? = null,
    val imageUrl: String? = null
)

/**
 * One media type's statistics, reshaped from AniList's `UserStatistics`.
 *
 * The rows are still metric-agnostic; [statusChart] and the other chart methods
 * apply the selected [StatsMetric] and [StatsMediaType].
 */
data class ProfileMediaStats(
    val entryCount: Int = 0,
    val episodesWatched: Int = 0,
    val minutesWatched: Long = 0L,
    val chaptersRead: Long = 0L,
    val volumesRead: Long = 0L,
    val meanScore: Double? = null,
    val statuses: List<ProfileStatRow> = emptyList(),
    val scores: List<ProfileStatRow> = emptyList(),
    val formats: List<ProfileStatRow> = emptyList(),
    val lengths: List<ProfileStatRow> = emptyList(),
    val releaseYears: List<ProfileStatRow> = emptyList(),
    val startYears: List<ProfileStatRow> = emptyList(),
    val countries: List<ProfileStatRow> = emptyList(),
    val genres: List<ProfileStatRow> = emptyList(),
    val tags: List<ProfileStatRow> = emptyList(),
    val voiceActors: List<ProfileStatRow> = emptyList(),
    val staff: List<ProfileStatRow> = emptyList(),
    val studios: List<ProfileStatRow> = emptyList()
) {
    fun statusChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(statuses, metric, mediaType, RowOrder.AS_IS)

    fun scoreChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(scores, metric, mediaType, RowOrder.BY_SORT_KEY)

    fun formatChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(formats, metric, mediaType, RowOrder.BY_VALUE_DESC)

    fun lengthChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(lengths, metric, mediaType, RowOrder.AS_IS)

    fun releaseYearChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(releaseYears, metric, mediaType, RowOrder.BY_SORT_KEY)

    fun startYearChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(startYears, metric, mediaType, RowOrder.BY_SORT_KEY)

    fun countryChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(countries, metric, mediaType, RowOrder.BY_VALUE_DESC)

    fun genreChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(genres, metric, mediaType, RowOrder.BY_VALUE_DESC)

    fun tagChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(tags, metric, mediaType, RowOrder.BY_VALUE_DESC, limit = DEFAULT_TOP_TAGS)

    fun voiceActorChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(voiceActors, metric, mediaType, RowOrder.BY_VALUE_DESC, limit = DEFAULT_TOP_PEOPLE)

    fun staffChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(staff, metric, mediaType, RowOrder.BY_VALUE_DESC, limit = DEFAULT_TOP_PEOPLE)

    fun studioChart(metric: StatsMetric, mediaType: StatsMediaType): List<BucketTally> =
        shape(studios, metric, mediaType, RowOrder.BY_VALUE_DESC, limit = DEFAULT_TOP_PEOPLE)

    fun voiceActorPeople(metric: StatsMetric, mediaType: StatsMediaType): List<PeopleTally> =
        shapePeople(voiceActors, metric, mediaType)

    fun staffPeople(metric: StatsMetric, mediaType: StatsMediaType): List<PeopleTally> =
        shapePeople(staff, metric, mediaType)

    fun studioPeople(metric: StatsMetric, mediaType: StatsMediaType): List<PeopleTally> =
        shapePeople(studios, metric, mediaType)

    /** The status chip-and-strip distribution for the Count metric. */
    fun statusDistribution(mediaType: StatsMediaType): StatusDistribution {
        val rows = statusChart(StatsMetric.COUNT, mediaType)
        val total = rows.sumOf { it.count }
        if (total <= 0) return StatusDistribution(emptyList(), 0)
        return StatusDistribution(
            segments = rows.mapIndexed { index, row ->
                SegmentTally(
                    label = row.label,
                    count = row.count,
                    share = row.count.toFloat() / total,
                    slot = index
                )
            },
            total = total
        )
    }

    private fun shape(
        rows: List<ProfileStatRow>,
        metric: StatsMetric,
        mediaType: StatsMediaType,
        order: RowOrder,
        limit: Int = 0
    ): List<BucketTally> {
        val ordered = valuedRows(rows, metric, mediaType, order)
        val limited = if (limit > 0) ordered.take(limit) else ordered
        val largest = limited.maxOfOrNull { it.second } ?: 0.0
        if (largest <= 0.0) return emptyList()
        return limited.map { (row, value) ->
            BucketTally(
                label = row.label,
                count = row.displayValue(metric, mediaType, value),
                share = (value / largest).toFloat().coerceIn(0f, 1f)
            )
        }
    }

    private fun shapePeople(
        rows: List<ProfileStatRow>,
        metric: StatsMetric,
        mediaType: StatsMediaType
    ): List<PeopleTally> {
        val limited = valuedRows(rows, metric, mediaType, RowOrder.BY_VALUE_DESC)
            .take(DEFAULT_TOP_PEOPLE)
        val largest = limited.maxOfOrNull { it.second } ?: 0.0
        if (largest <= 0.0) return emptyList()
        return limited.map { (row, value) ->
            PeopleTally(
                label = row.label,
                value = row.displayValue(metric, mediaType, value),
                share = (value / largest).toFloat().coerceIn(0f, 1f),
                id = row.id,
                imageUrl = row.imageUrl
            )
        }
    }

    private fun valuedRows(
        rows: List<ProfileStatRow>,
        metric: StatsMetric,
        mediaType: StatsMediaType,
        order: RowOrder
    ): List<Pair<ProfileStatRow, Double>> {
        val valued = rows.mapNotNull { row ->
            val value = row.valueFor(metric, mediaType) ?: return@mapNotNull null
            if (value <= 0.0) null else row to value
        }
        return when (order) {
            RowOrder.AS_IS -> valued
            RowOrder.BY_VALUE_DESC -> valued.sortedWith(
                compareByDescending<Pair<ProfileStatRow, Double>> { it.second }
                    .thenBy { it.first.label }
            )
            RowOrder.BY_SORT_KEY -> if (valued.any { it.first.sortKey != null }) {
                valued.sortedWith(
                    compareBy<Pair<ProfileStatRow, Double>> { it.first.sortKey ?: Long.MAX_VALUE }
                        .thenBy { it.first.label }
                )
            } else {
                valued
            }
        }
    }

    private fun ProfileStatRow.displayValue(
        metric: StatsMetric,
        mediaType: StatsMediaType,
        value: Double
    ): Int = when (metric) {
        StatsMetric.COUNT -> count
        StatsMetric.TIME -> if (mediaType == StatsMediaType.ANIME) {
            (minutesWatched / 60L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else {
            chaptersRead.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        StatsMetric.MEAN_SCORE -> value.roundToInt()
    }

    companion object {
        const val DEFAULT_TOP_TAGS = 12
        const val DEFAULT_TOP_PEOPLE = 12
    }
}

/** Everything the Stats tab needs for both media types. */
data class ProfileStats(
    val anime: ProfileMediaStats = ProfileMediaStats(),
    val manga: ProfileMediaStats = ProfileMediaStats()
) {
    fun media(type: StatsMediaType): ProfileMediaStats = when (type) {
        StatsMediaType.ANIME -> anime
        StatsMediaType.MANGA -> manga
    }

    companion object {
        val Empty = ProfileStats()
    }
}

private enum class RowOrder { AS_IS, BY_VALUE_DESC, BY_SORT_KEY }

private fun ProfileStatRow.valueFor(metric: StatsMetric, mediaType: StatsMediaType): Double? =
    when (metric) {
        StatsMetric.COUNT -> count.toDouble()
        StatsMetric.TIME -> if (mediaType == StatsMediaType.ANIME) {
            (minutesWatched / 60L).toDouble()
        } else {
            chaptersRead.toDouble()
        }
        StatsMetric.MEAN_SCORE -> meanScore?.takeIf { it > 0.0 }
    }

/**
 * Shapes AniList's profile statistics for the Movie/TV-style Anime/Manga and
 * Count/Hours-Chapters/Mean Score controls.
 *
 * Adapted from Dantotsu's Stats screen (`profile/StatsFragment.kt`,
 * `profile/StatsViewModel.kt` and the `getUserStatistics` fragment in
 * `connections/anilist/AnilistQueries.kt`): the per-distribution fields, the
 * anime-hours/manga-chapters time rule, the score conversion table and the
 * Section/Type/View organisation. AniSequel keeps its own pure use-case shape,
 * existing BucketTally/SegmentTally chart contract, and fallbacks to the old
 * `ListInsights`/`ListEntryInsights` counts when a cached payload predates the
 * expanded query. See THIRD_PARTY_NOTICES.md.
 */
class BuildProfileStatsUseCase {

    operator fun invoke(
        animeStats: AnimeStats? = null,
        mangaStats: MangaStats? = null,
        scoreFormat: String? = null,
        insights: ListInsights? = null,
        entryInsights: ListEntryInsights? = null
    ): ProfileStats {
        return ProfileStats(
            anime = buildMedia(
                bundle = animeStats?.toBundle() ?: MediaBundle(),
                mediaType = StatsMediaType.ANIME,
                scoreFormat = scoreFormat,
                insights = insights,
                entryInsights = entryInsights
            ),
            manga = buildMedia(
                bundle = mangaStats?.toBundle() ?: MediaBundle(),
                mediaType = StatsMediaType.MANGA,
                scoreFormat = scoreFormat,
                insights = null,
                entryInsights = null
            )
        )
    }

    private fun buildMedia(
        bundle: MediaBundle,
        mediaType: StatsMediaType,
        scoreFormat: String?,
        insights: ListInsights?,
        entryInsights: ListEntryInsights?
    ): ProfileMediaStats {
        val isManga = mediaType == StatsMediaType.MANGA
        val rawStatuses = mapStatuses(bundle.statuses, isManga)
        val rawScores = bundle.scores.orEmpty().mapNotNull { row ->
            val score = row.score ?: return@mapNotNull null
            val converted = convertScore(score, scoreFormat)
            ProfileStatRow(
                label = converted.toString(),
                count = row.count ?: 0,
                minutesWatched = row.minutesWatched ?: 0L,
                chaptersRead = row.chaptersRead ?: 0L,
                meanScore = row.meanScore,
                sortKey = converted.toLong()
            )
        }
        val rawFormats = bundle.formats.orEmpty().mapNotNull { row ->
            row.format?.let {
                row.toProfileRow(label = formatLabel(it))
            }
        }
        val rawLengths = bundle.lengths.orEmpty().mapNotNull { row ->
            ProfileStatRow(
                label = row.length?.takeIf { it.isNotBlank() } ?: "Unknown",
                count = row.count ?: 0,
                minutesWatched = row.minutesWatched ?: 0L,
                chaptersRead = row.chaptersRead ?: 0L,
                meanScore = row.meanScore
            )
        }
        val rawReleaseYears = bundle.releaseYears.orEmpty().mapNotNull { row ->
            val year = row.releaseYear ?: return@mapNotNull null
            row.toProfileRow(label = yearLabel(year), sortKey = year.toLong())
        }
        val rawStartYears = bundle.startYears.orEmpty().mapNotNull { row ->
            val year = row.startYear ?: return@mapNotNull null
            row.toProfileRow(label = yearLabel(year), sortKey = year.toLong())
        }
        val rawCountries = bundle.countries.orEmpty().mapNotNull { row ->
            val country = row.country?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            row.toProfileRow(label = countryName(country))
        }
        val rawGenres = bundle.genres.orEmpty().mapNotNull { row ->
            row.genre?.takeIf { it.isNotBlank() }?.let { row.toProfileRow(label = it) }
        }
        val rawTags = bundle.tags.orEmpty().mapNotNull { row ->
            row.tag?.name?.takeIf { it.isNotBlank() }?.let { row.toProfileRow(label = it) }
        }
        val rawVoiceActors = bundle.voiceActors.orEmpty().mapNotNull { row ->
            val name = row.voiceActor?.name?.displayName ?: return@mapNotNull null
            row.toProfileRow(label = name)
        }
        val rawStaff = bundle.staff.orEmpty().mapNotNull { row ->
            val name = row.staff?.name?.displayName ?: return@mapNotNull null
            row.toProfileRow(label = name)
        }
        val rawStudios = bundle.studios.orEmpty().mapNotNull { row ->
            val name = row.studio?.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            row.toProfileRow(label = name)
        }

        // Older cached profiles (and any response that omits a sub-selection)
        // still had these counts available through the aggregate/entry insights.
        // The fallback keeps Count charts populated without inventing Time or
        // Mean Score values the legacy payload never carried.
        return ProfileMediaStats(
            entryCount = bundle.count ?: 0,
            episodesWatched = bundle.episodesWatched ?: 0,
            minutesWatched = bundle.minutesWatched ?: 0L,
            chaptersRead = bundle.chaptersRead ?: 0L,
            volumesRead = bundle.volumesRead ?: 0L,
            meanScore = bundle.meanScore,
            statuses = rawStatuses.ifEmpty {
                insights?.status?.segments?.map { ProfileStatRow(it.label, count = it.count) }.orEmpty()
            },
            scores = rawScores.ifEmpty {
                insights?.scores?.map { bucket ->
                    ProfileStatRow(
                        label = bucket.label,
                        count = bucket.count,
                        sortKey = bucket.label.toIntOrNull()?.toLong()
                    )
                }.orEmpty()
            },
            formats = rawFormats.ifEmpty {
                insights?.formats?.map { ProfileStatRow(it.label, count = it.count) }.orEmpty()
            },
            lengths = rawLengths,
            releaseYears = rawReleaseYears.ifEmpty {
                (insights?.releaseYears ?: entryInsights?.releaseYears)
                    ?.map { ProfileStatRow(it.label, count = it.count) }
                    .orEmpty()
            },
            startYears = rawStartYears,
            countries = rawCountries.ifEmpty {
                entryInsights?.countries?.map { ProfileStatRow(it.label, count = it.count) }.orEmpty()
            },
            genres = rawGenres.ifEmpty {
                insights?.genres?.map { ProfileStatRow(it.label, count = it.count) }.orEmpty()
            },
            tags = rawTags.ifEmpty {
                insights?.tags?.map { ProfileStatRow(it.label, count = it.count) }.orEmpty()
            },
            voiceActors = rawVoiceActors,
            staff = rawStaff,
            studios = rawStudios
        )
    }

    /**
     * Canonical statuses, merged on the token and sorted in the same fixed order
     * `BuildListInsightsUseCase` uses. The duplicate-token merge is the same bug
     * fix the aggregate status card carries: v1 aliases and v2 tokens can both
     * arrive in one payload.
     */
    private fun mapStatuses(
        rows: List<UserStatusStatistic>?,
        isManga: Boolean
    ): List<ProfileStatRow> {
        val merged = LinkedHashMap<String, Accumulator>()
        rows.orEmpty().forEach { row ->
            val token = ListStatuses.normalize(row.status)
                ?: row.status?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@forEach
            merged.getOrPut(token) { Accumulator() }.add(
                count = row.count ?: 0,
                minutes = row.minutesWatched ?: 0L,
                chapters = row.chaptersRead ?: 0L,
                meanScore = row.meanScore
            )
        }
        return merged.entries
            .filter { it.value.hasAnyValue() }
            .sortedBy { statusOrder(it.key) }
            .map { (token, acc) ->
                ProfileStatRow(
                    label = ListStatuses.label(token, isManga = isManga),
                    count = acc.count,
                    minutesWatched = acc.minutes,
                    chaptersRead = acc.chapters,
                    meanScore = acc.meanScore()
                )
            }
    }

    private fun statusOrder(status: String): Int {
        val index = BuildListInsightsUseCase.KNOWN_STATUS_ORDER.indexOf(status)
        return if (index >= 0) index else BuildListInsightsUseCase.KNOWN_STATUS_ORDER.size
    }

    private fun convertScore(score: Int, scoreFormat: String?): Int = when (scoreFormat) {
        "POINT_10" -> score * 10
        "POINT_5" -> score * 20
        "POINT_3" -> (score * 100.0 / 3.0).roundToInt().coerceIn(0, 100)
        else -> score
    }

    private fun formatLabel(format: String): String = when (format) {
        "TV" -> "Tv"
        "TV_SHORT" -> "Tv Short"
        "ONA" -> "Ona"
        "OVA" -> "Ova"
        "MOVIE" -> "Movie"
        "SPECIAL" -> "Special"
        "MUSIC" -> "Music"
        "MANGA" -> "Manga"
        "NOVEL" -> "Novel"
        "ONE_SHOT" -> "One Shot"
        else -> format.lowercase(java.util.Locale.ROOT).replaceFirstChar { it.uppercase() }
    }

    private fun yearLabel(year: Int): String =
        if (year in 2000..2099) "'" + year.toString().takeLast(2) else year.toString()

    private data class Accumulator(
        var count: Int = 0,
        var minutes: Long = 0L,
        var chapters: Long = 0L,
        var weightedScore: Double = 0.0,
        var scoreWeight: Int = 0
    ) {
        fun add(count: Int, minutes: Long, chapters: Long, meanScore: Double?) {
            this.count += count
            this.minutes += minutes
            this.chapters += chapters
            if (meanScore != null && meanScore > 0.0 && count > 0) {
                weightedScore += meanScore * count
                scoreWeight += count
            }
        }

        fun hasAnyValue(): Boolean =
            count > 0 || minutes > 0L || chapters > 0L || scoreWeight > 0

        fun meanScore(): Double? =
            if (scoreWeight > 0) weightedScore / scoreWeight else null
    }

    private fun UserFormatStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore
    )

    private fun UserReleaseYearStatistic.toProfileRow(label: String, sortKey: Long) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore,
        sortKey = sortKey
    )

    private fun UserStartYearStatistic.toProfileRow(label: String, sortKey: Long) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore,
        sortKey = sortKey
    )

    private fun UserGenreStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore
    )

    private fun UserTagStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore
    )

    private fun UserCountryStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore
    )

    private fun UserVoiceActorStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore,
        id = voiceActor?.id,
        imageUrl = voiceActor?.image?.bestUrl
    )

    private fun UserStaffStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore,
        id = staff?.id,
        imageUrl = staff?.image?.bestUrl
    )

    private fun UserStudioStatistic.toProfileRow(label: String) = ProfileStatRow(
        label = label,
        count = count ?: 0,
        minutesWatched = minutesWatched ?: 0L,
        chaptersRead = chaptersRead ?: 0L,
        meanScore = meanScore,
        id = studio?.id
    )
}

private data class MediaBundle(
    val count: Int? = null,
    val episodesWatched: Int? = null,
    val minutesWatched: Long? = null,
    val chaptersRead: Long? = null,
    val volumesRead: Long? = null,
    val meanScore: Double? = null,
    val formats: List<UserFormatStatistic>? = null,
    val statuses: List<UserStatusStatistic>? = null,
    val scores: List<UserScoreStatistic>? = null,
    val lengths: List<UserLengthStatistic>? = null,
    val releaseYears: List<UserReleaseYearStatistic>? = null,
    val startYears: List<UserStartYearStatistic>? = null,
    val genres: List<UserGenreStatistic>? = null,
    val tags: List<UserTagStatistic>? = null,
    val countries: List<UserCountryStatistic>? = null,
    val voiceActors: List<UserVoiceActorStatistic>? = null,
    val staff: List<UserStaffStatistic>? = null,
    val studios: List<UserStudioStatistic>? = null
)

private fun AnimeStats.toBundle() = MediaBundle(
    count = count,
    episodesWatched = episodesWatched,
    minutesWatched = minutesWatched,
    meanScore = meanScore,
    formats = formats,
    statuses = statuses,
    scores = scores,
    lengths = lengths,
    releaseYears = releaseYears,
    startYears = startYears,
    genres = genres,
    tags = tags,
    countries = countries,
    voiceActors = voiceActors,
    staff = staff,
    studios = studios
)

private fun MangaStats.toBundle() = MediaBundle(
    count = count,
    chaptersRead = chaptersRead,
    volumesRead = volumesRead,
    meanScore = meanScore,
    formats = formats,
    statuses = statuses,
    scores = scores,
    lengths = lengths,
    releaseYears = releaseYears,
    startYears = startYears,
    genres = genres,
    tags = tags,
    countries = countries,
    voiceActors = voiceActors,
    staff = staff,
    studios = studios
)
