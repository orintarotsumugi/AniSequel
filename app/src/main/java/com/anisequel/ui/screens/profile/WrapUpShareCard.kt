package com.anisequel.ui.screens.profile

import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpNamedCount
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.domain.usecase.WrapUpTitle
import com.anisequel.domain.usecase.archetype
import com.anisequel.domain.usecase.dayCountLabel
import com.anisequel.domain.usecase.mediaBalance
import com.anisequel.domain.usecase.milestones
import java.util.Locale
import kotlin.math.roundToInt

/** One stat tile drawn on the exported Wrap-Up card. */
internal data class WrapUpShareStat(val label: String, val value: String)

/** One ranked title row drawn on the exported Wrap-Up card. */
internal data class WrapUpShareTitle(
    val rank: Int,
    val title: String,
    val meta: String,
    val trailing: String?
)

/** One labelled bar row drawn on the exported Wrap-Up card. */
internal data class WrapUpShareRow(
    val label: String,
    val value: String,
    /** 0f..1f bar length: share of the total or of the largest row. */
    val fraction: Float
)

/**
 * Everything the exported Wrap-Up image prints, resolved once before drawing.
 *
 * Kept as plain strings rather than passing the domain model to the renderer so
 * the composition and the drawing have a single contract: the renderer never
 * decides what a number means, and this builder never decides where anything
 * sits. That is also what lets the content be pinned by JVM tests without a
 * bitmap.
 */
internal data class WrapUpShareCard(
    val username: String,
    val periodTitle: String,
    val periodSubtitle: String,
    val persona: String? = null,
    val heroValue: String,
    val heroLabel: String,
    val stats: List<WrapUpShareStat>,
    /** Up to two hero-adjacent tiles: best month and anime/manga balance. */
    val spotlights: List<WrapUpShareStat> = emptyList(),
    val topTitlesHeading: String?,
    val topTitles: List<WrapUpShareTitle>,
    val genres: List<WrapUpShareRow>,
    val formats: List<WrapUpShareRow> = emptyList(),
    val statuses: List<WrapUpShareRow>,
    val completionText: String?,
    /** One short line summarising unlocked milestones or the next goal. */
    val milestoneLine: String? = null,
    val lifetimeLine: String?,
    val otakuLine: String?,
    val footer: String = "Made with AniSequel"
)

/**
 * Resolves the currently selected period and profile name into the share card.
 *
 * Titles prefer the period's completed anime and fall back to the all-time most
 * watched list when the selected month or year had no completions, because an
 * empty "Watched in November" panel on a shared image looks like a failure even
 * when the list simply had no finish dates in that month. The username falls
 * back to a neutral label rather than printing a blank header if the profile
 * payload arrived without one.
 *
 * The share card carries the same Wrapped-style story data the screen shows -
 * the viewer persona, best completion month, top formats, media balance and a
 * milestone line - so exporting a recap is not suddenly thinner than reading it.
 */
internal fun buildWrapUpShareCard(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    username: String?
): WrapUpShareCard {
    val recap = wrapUp.recap(selection)
    val name = username
        ?.trim()
        ?.removePrefix("@")
        ?.takeIf { it.isNotEmpty() }
        ?: "AniSequel reader"
    // Each medium's recap is already newest-first, but concatenating them put
    // every anime ahead of every manga regardless of date. Merge with the same
    // order the recap uses so a manga finished later is printed first.
    val completed = (recap.completedTitles + recap.completedMangaTitles)
        .distinctBy { it.mediaId to it.isManga }
        .sortedWith(
            compareByDescending<WrapUpTitle> {
                it.completedOn?.toEpochDay() ?: Long.MIN_VALUE
            }
                .thenByDescending { it.score ?: 0.0 }
                .thenByDescending { if (it.isManga) it.chaptersRead else it.watchedEpisodes }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )
        .take(SHARE_TITLE_LIMIT)
    val fallback = if (completed.isEmpty()) {
        wrapUp.library.mostWatched
            .ifEmpty { wrapUp.mangaLibrary.mostWatched }
            .take(SHARE_TITLE_LIMIT)
    } else {
        emptyList()
    }
    val titles = completed.ifEmpty { fallback }
    val heading = when {
        titles.isEmpty() -> null
        completed.isNotEmpty() -> completedHeading(recap.selection.type, recap.selection.year, recap.title)
        wrapUp.library.mostWatched.isNotEmpty() -> "Most watched anime"
        else -> "Most read manga"
    }
    val lifetime = wrapUp.lifetime
    val archetype = wrapUp.archetype
    val completionText = lifetime.completionRate?.let { rate ->
        val percent = (rate * 100f).coerceIn(0f, 100f).roundToInt()
        "$percent% completed"
    }
    val bestMonth = wrapUp.library.bestCompletionMonth?.takeIf { it.count > 0 }
    val balance = wrapUp.mediaBalance
    val spotlights = buildList {
        bestMonth?.let { best ->
            add(
                WrapUpShareStat(
                    label = if (best.count == 1) "Best month · 1 title" else "Best month · ${best.count} titles",
                    value = best.name
                )
            )
        }
        if (balance.hasEntries) {
            add(
                WrapUpShareStat(
                    label = "Anime vs manga",
                    value = "${balance.animeCount} / ${balance.mangaCount}"
                )
            )
        }
    }
    return WrapUpShareCard(
        username = name,
        periodTitle = recap.title,
        periodSubtitle = recap.subtitle,
        persona = archetype.title,
        heroValue = recap.totalChanges.toString(),
        heroLabel = if (recap.totalChanges == 1) "list change" else "list changes",
        stats = listOf(
            WrapUpShareStat("Active days", recap.activeDays.toString()),
            WrapUpShareStat("Longest streak", dayCountLabel(recap.longestStreak)),
            WrapUpShareStat(
                "Consistency",
                "${(recap.consistency * 100f).coerceIn(0f, 100f).roundToInt()}%"
            ),
            WrapUpShareStat(
                "Completed",
                (recap.completedCount + recap.completedMangaCount).toString()
            )
        ),
        spotlights = spotlights,
        topTitlesHeading = heading,
        topTitles = titles.mapIndexed { index, title ->
            WrapUpShareTitle(
                rank = index + 1,
                title = title.title,
                meta = title.metaLine(),
                trailing = titleScore(title.score)
            )
        },
        genres = rowBreakdown(lifetime.topGenres, byTotal = false),
        formats = rowBreakdown(combinedFormats(wrapUp), byTotal = false),
        statuses = rowBreakdown(lifetime.listStatuses, byTotal = true),
        completionText = completionText,
        milestoneLine = milestoneLine(wrapUp),
        lifetimeLine = lifetimeLine(wrapUp),
        otakuLine = otakuLine(wrapUp),
        footer = "Made with AniSequel"
    )
}

private fun completedHeading(type: WrapUpPeriodType, year: Int?, title: String): String = when (type) {
    WrapUpPeriodType.MONTH -> "Watched in $title"
    WrapUpPeriodType.YEAR -> "Watched in ${year ?: title}"
    WrapUpPeriodType.ALL_TIME -> "Completed titles"
}

/**
 * Turns a named distribution into bar rows.
 *
 * [byTotal] makes the bar length a share of the whole distribution (used by the
 * status split, where the rows together are the list); the other mode uses the
 * largest row as the full bar so a small genre list still reads as ranked.
 */
private fun combinedFormats(wrapUp: ActivityWrapUp): List<WrapUpNamedCount> {
    val totals = linkedMapOf<String, Int>()
    (wrapUp.library.topFormats + wrapUp.mangaLibrary.topFormats).forEach { row ->
        totals[row.name] = (totals[row.name] ?: 0) + row.count
    }
    return totals.map { (name, count) -> WrapUpNamedCount(name = name, count = count) }
        .sortedWith(
            compareByDescending<WrapUpNamedCount> { it.count }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
}

private fun rowBreakdown(
    rows: List<WrapUpNamedCount>,
    byTotal: Boolean
): List<WrapUpShareRow> {
    val shown = rows.take(SHARE_ROW_LIMIT)
    val denominator = if (byTotal) {
        rows.sumOf { it.count }.coerceAtLeast(1)
    } else {
        shown.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    }
    return shown.map { row ->
        WrapUpShareRow(
            label = row.name,
            value = row.count.toString(),
            fraction = row.count.toFloat() / denominator
        )
    }
}

private fun milestoneLine(wrapUp: ActivityWrapUp): String? {
    val milestones = wrapUp.milestones
    if (milestones.isEmpty()) return null
    val unlocked = milestones.filter { it.unlocked }
    val next = milestones.firstOrNull { !it.unlocked }
    val parts = buildList {
        unlocked.take(2).forEach { add(it.title) }
        next?.let { add("Next: ${it.detail}") }
    }
    return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
}

private fun lifetimeLine(wrapUp: ActivityWrapUp): String? {
    val lifetime = wrapUp.lifetime
    val parts = buildList {
        if (lifetime.minutesWatched > 0L) add("${formatWatchTime(lifetime.minutesWatched)} watched")
        if (lifetime.episodesWatched > 0) {
            add(countedLabel(lifetime.episodesWatched.toLong(), "episode", "episodes"))
        }
        if (lifetime.chaptersRead > 0L) {
            add(countedLabel(lifetime.chaptersRead, "chapter", "chapters"))
        }
        (lifetime.animeMeanScore ?: lifetime.mangaMeanScore)?.let {
            add("mean score ${formatMeanScore(it)}")
        }
        lifetime.topStudio?.let { add("top studio ${it.name}") }
    }
    return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
}

private fun countedLabel(count: Long, singular: String, plural: String): String =
    "$count ${if (count == 1L) singular else plural}"

private fun otakuLine(wrapUp: ActivityWrapUp): String? {
    val lifetime = wrapUp.lifetime
    // The level is a watch-hours tier. A profile with entries but zero watch
    // minutes used to get an "Otaku level 1 · Newcomer" line for doing nothing.
    if (!lifetime.hasWatchTime) return null
    val level = wrapUp.otakuLevel
    return "Otaku level ${level.rank} · ${level.title}"
}

private const val SHARE_TITLE_LIMIT = 4
private const val SHARE_ROW_LIMIT = 5
