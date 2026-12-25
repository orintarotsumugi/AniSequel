package com.anisequel.domain.usecase

import com.anisequel.data.model.AnimeStats
import com.anisequel.data.model.MangaStats
import com.anisequel.data.model.UserGenreStatistic
import com.anisequel.data.model.UserStatusStatistic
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
 * Anime is preferred because the Wrap-Up's per-title cards are anime; a
 * manga-only profile falls back to its manga genre distribution instead of
 * drawing an empty card. Rows with a blank genre or a zero count are dropped -
 * AniList can include both, and a zero-count leader is not a leader.
 */
internal fun buildTopGenres(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?
): List<WrapUpNamedCount> {
    // Clean each source before choosing; an anime genre list containing only
    // blank/zero rows is effectively absent and must still fall back to manga.
    val animeRows = cleanGenreRows(animeStats?.genres)
    val rows = animeRows.ifEmpty { cleanGenreRows(mangaStats?.genres) }
    return rows
        .groupBy({ it.first }, { it.second })
        .map { (name, counts) -> WrapUpNamedCount(name = name, count = counts.sum()) }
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
 * The list-status split, with a fallback to the anime list rows.
 *
 * The profile statistics already carry per-status counts and are the source
 * that works even before the anime list is fetched (a borrowed profile loads
 * the list lazily). When they are absent, the entries the list did return
 * still know their status, so the card degrades to anime-only counts instead
 * of vanishing. Completion rate divides completed entries by every entry with
 * a status; null means there was no list data at all, not zero percent.
 */
internal fun buildStatusInsights(
    animeStats: AnimeStats?,
    mangaStats: MangaStats?,
    titles: List<WrapUpTitle>
): WrapUpStatusInsights {
    val merged = LinkedHashMap<String, StatusTally>()
    accumulateStatuses(merged, animeStats?.statuses, isManga = false)
    accumulateStatuses(merged, mangaStats?.statuses, isManga = true)
    if (merged.isEmpty()) {
        titles.forEach { title ->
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

private fun accumulateStatuses(
    merged: MutableMap<String, StatusTally>,
    rows: List<UserStatusStatistic>?,
    isManga: Boolean
) {
    rows.orEmpty().forEach { row ->
        val count = row.count ?: 0
        if (count <= 0) return@forEach
        val token = statusToken(row.status) ?: return@forEach
        val tally = merged.getOrPut(token) { StatusTally() }
        tally.count += count
        if (isManga) tally.hasManga = true else tally.hasAnime = true
    }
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
