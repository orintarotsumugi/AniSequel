package com.anisequel.domain.usecase

import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserStatusStatistic
import com.anisequel.data.model.countryName
import com.anisequel.domain.list.ListStatuses
import java.util.Locale

/**
 * The Wrapped-inspired breakdowns layered on top of [ActivityWrapUp].
 *
 * Kept in their own file so the core recap arithmetic in
 * `ActivityWrapUpModels.kt` stays under the size ceiling and this file has one
 * reason to change: how the distribution rows from AniList are folded into the
 * rankings the Wrap-Up cards draw.
 */

/** How many genre rows a card and the exported image show. */
internal const val WRAP_UP_TOP_GENRE_LIMIT = 5

/** AniList's canonical list-status order, reused from the Stats tab. */
private val WRAP_UP_STATUS_ORDER = BuildListInsightsUseCase.KNOWN_STATUS_ORDER

/**
 * Top genres from the profile's statistics, highest first.
 *
 * Anime and manga genres are merged so the persona and genre card describe the
 * whole profile; preferring anime whenever it had rows hid every manga genre
 * from a reader who uses both lists. Rows with a blank genre or a zero count are
 * dropped - AniList can include both, and a zero-count leader is not a leader.
 */
internal fun buildTopGenres(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> {
    val merged = LinkedHashMap<String, WrapUpNamedCount>()
    (cleanGenreRows(animeStats?.genres) + cleanGenreRows(mangaStats?.genres)).forEach { (name, count) ->
        // Group on the folded name so casing variants of one genre sum instead
        // of competing for the top slot with the first spelling kept for display.
        val key = name.lowercase(Locale.ROOT)
        val existing = merged[key]
        merged[key] = if (existing == null) {
            WrapUpNamedCount(name = name, count = count)
        } else {
            existing.copy(count = existing.count + count)
        }
    }
    return merged.values
        .sortedWith(
            compareByDescending<WrapUpNamedCount> { it.count }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
        .take(WRAP_UP_TOP_GENRE_LIMIT)
}

private fun cleanGenreRows(
    rows: List<UserGenreStatistic>?
): List<Pair<String, Int>> =
    rows.orEmpty().mapNotNull { row ->
        row.genre?.trim()?.takeIf { it.isNotEmpty() }?.let { name -> name to (row.count ?: 0) }
    }.filter { it.second > 0 }

/** Status breakdown plus the share of entries that reached Completed. */
internal data class WrapUpStatusInsights(
    val statuses: List<WrapUpNamedCount> = emptyList(),
    val completionRate: Float? = null
)

/**
 * The list-status split, filling any medium the profile statistics missed.
 *
 * The profile statistics carry per-status counts and are the source that works
 * even before a list is fetched (a borrowed profile loads the list lazily).
 * Those stats can also arrive for only one medium while the other list is on
 * screen; the old all-or-nothing fallback then omitted every manga status just
 * because the anime status block existed. Each medium therefore falls back to
 * its list entries only when its own statistics contributed no rows.
 * Completion rate divides completed entries by every entry with a status; null
 * means there was no list data at all, not zero percent.
 */
internal fun buildStatusInsights(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?,
    titles: List<WrapUpTitle>
): WrapUpStatusInsights {
    val merged = LinkedHashMap<String, StatusTally>()
    val animeFromStats = accumulateStatuses(merged, animeStats?.statuses, isManga = false)
    val mangaFromStats = accumulateStatuses(merged, mangaStats?.statuses, isManga = true)
    if (!animeFromStats || !mangaFromStats) {
        titles.forEach { title ->
            // A medium whose stats already answered must not be counted twice
            // from the list rows that are still present in memory.
            if (title.isManga && mangaFromStats) return@forEach
            if (!title.isManga && animeFromStats) return@forEach
            val token = statusToken(title.status) ?: return@forEach
            merged.getOrPut(token) { StatusTally() }.count += 1
            if (title.isManga) {
                merged.getValue(token).hasManga = true
            } else {
                merged.getValue(token).hasAnime = true
            }
        }
    }
    val statuses = merged.entries
        .filter { it.value.count > 0 }
        .sortedBy { statusOrder(it.key) }
        .map { (token, tally) ->
            val mangaOnly = tally.hasManga && !tally.hasAnime
            WrapUpNamedCount(
                name = ListStatuses.label(token, isManga = mangaOnly),
                count = tally.count
            )
        }
    val total = statuses.sumOf { it.count }
    val completed = merged[ListStatuses.COMPLETED]?.count ?: 0
    return WrapUpStatusInsights(
        statuses = statuses,
        completionRate = if (total > 0) completed.toFloat() / total else null
    )
}

/** Returns true when at least one positive row came from this stats block. */
private fun accumulateStatuses(
    merged: MutableMap<String, StatusTally>,
    rows: List<UserStatusStatistic>?,
    isManga: Boolean
): Boolean {
    var added = false
    rows.orEmpty().forEach { row ->
        val count = row.count ?: 0
        if (count <= 0) return@forEach
        val token = statusToken(row.status) ?: return@forEach
        val tally = merged.getOrPut(token) { StatusTally() }
        tally.count += count
        if (isManga) tally.hasManga = true else tally.hasAnime = true
        added = true
    }
    return added
}

private fun statusToken(raw: String?): String? =
    ListStatuses.normalize(raw)
        ?: raw?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

private fun statusOrder(status: String): Int {
    val index = WRAP_UP_STATUS_ORDER.indexOf(status)
    return if (index >= 0) index else WRAP_UP_STATUS_ORDER.size
}

private class StatusTally {
    var count: Int = 0
    var hasAnime: Boolean = false
    var hasManga: Boolean = false
}

/** How many rows each provider-statistics card shows. */
internal const val WRAP_UP_PROVIDER_RANK_LIMIT = 5

/**
 * Folds a named count distribution into the ranked rows the Wrap-Up cards draw.
 *
 * Blank names and non-positive counts are dropped because AniList can include
 * both, and a zero-count row is not a leader. Casing variants of one name sum
 * before ranking, with the lexicographically smallest spelling kept so the
 * result is deterministic regardless of the order AniList returned its rows.
 * Ties sort by folded name so a recomputation never flips the leader.
 */
internal fun rankNamedCounts(
    candidates: List<Pair<String, Int>>,
    limit: Int = WRAP_UP_PROVIDER_RANK_LIMIT
): List<WrapUpNamedCount> = candidates
    .mapNotNull { (name, count) ->
        name.trim().takeIf { it.isNotEmpty() && count > 0 }?.let { it to count }
    }
    .groupBy({ it.first.lowercase(Locale.ROOT) }, { it })
    .map { (_, rows) ->
        WrapUpNamedCount(
            name = rows.minOf { it.first },
            count = rows.sumOf { it.second }
        )
    }
    .sortedWith(
        compareByDescending<WrapUpNamedCount> { it.count }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
    .take(limit.coerceAtLeast(1))

private fun <T> rankProviderRows(
    animeRows: List<T>?,
    mangaRows: List<T>?,
    nameAndCount: (T) -> Pair<String, Int>?
): List<WrapUpNamedCount> = rankNamedCounts(
    animeRows.orEmpty().mapNotNull(nameAndCount) +
        mangaRows.orEmpty().mapNotNull(nameAndCount)
)

internal fun buildTopAniListTags(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(animeStats?.tags, mangaStats?.tags) { row ->
    row.tag?.name?.let { it to (row.count ?: 0) }
}

internal fun buildTopReleaseYears(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(
    animeStats?.releaseYears,
    mangaStats?.releaseYears
) { row -> row.releaseYear?.let { "$it" to (row.count ?: 0) } }

internal fun buildTopStudios(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(animeStats?.studios, mangaStats?.studios) { row ->
    row.studio?.name?.let { it to (row.count ?: 0) }
}

internal fun buildTopVoiceActors(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(
    animeStats?.voiceActors,
    mangaStats?.voiceActors
) { row ->
    row.voiceActor?.name?.displayName
        ?.takeIf { it.isNotBlank() && it != "Unknown" }
        ?.let { it to (row.count ?: 0) }
}

internal fun buildTopStaff(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(animeStats?.staff, mangaStats?.staff) { row ->
    row.staff?.name?.displayName
        ?.takeIf { it.isNotBlank() && it != "Unknown" }
        ?.let { it to (row.count ?: 0) }
}

internal fun buildTopCountries(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(animeStats?.countries, mangaStats?.countries) { row ->
    row.country?.takeIf { it.isNotBlank() }
        ?.let { countryName(it) to (row.count ?: 0) }
}

internal fun buildTopStartYears(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> = rankProviderRows(
    animeStats?.startYears,
    mangaStats?.startYears
) { row -> row.startYear?.let { "$it" to (row.count ?: 0) } }

/**
 * Scored entries grouped into five out-of-ten bands, already in rank order.
 *
 * Bands with no entries are omitted so a small list is not padded with four
 * zero rows; the sum of the returned counts is always the scored-title count.
 */
internal fun buildScoreBands(titles: List<WrapUpTitle>): List<WrapUpNamedCount> {
    val scored = titles.mapNotNull { it.score?.takeIf { score -> score > 0.0 } }
    if (scored.isEmpty()) return emptyList()
    val bands = listOf(
        "9–10" to scored.count { it >= 90.0 },
        "8–8.9" to scored.count { it >= 80.0 && it < 90.0 },
        "7–7.9" to scored.count { it >= 70.0 && it < 80.0 },
        "6–6.9" to scored.count { it >= 60.0 && it < 70.0 },
        "Under 6" to scored.count { it < 60.0 }
    )
    return bands
        .filter { it.second > 0 }
        .map { (label, count) -> WrapUpNamedCount(name = label, count = count) }
}
