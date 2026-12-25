package com.anisequel.ui.screens.profile

import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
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
    val heroValue: String,
    val heroLabel: String,
    val stats: List<WrapUpShareStat>,
    val topTitlesHeading: String?,
    val topTitles: List<WrapUpShareTitle>,
    val genres: List<WrapUpShareRow>,
    val statuses: List<WrapUpShareRow>,
    val completionText: String?,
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
    val completed = recap.completedTitles.take(SHARE_TITLE_LIMIT)
    val fallback = if (completed.isEmpty()) {
        wrapUp.library.mostWatched.take(SHARE_TITLE_LIMIT)
    } else {
        emptyList()
    }
    val titles = completed.ifEmpty { fallback }
    val heading = when {
        titles.isEmpty() -> null
        completed.isNotEmpty() -> completedHeading(recap.selection.type, recap.selection.year, recap.title)
        else -> "Most watched anime"
    }
    val lifetime = wrapUp.lifetime
    val completionText = lifetime.completionRate?.let { rate ->
        val percent = (rate * 100f).coerceIn(0f, 100f).roundToInt()
        "$percent% completed"
    }
    return WrapUpShareCard(
        username = name,
        periodTitle = recap.title,
        periodSubtitle = recap.subtitle,
        heroValue = recap.totalChanges.toString(),
        heroLabel = if (recap.totalChanges == 1) "list change" else "list changes",
        stats = listOf(
            WrapUpShareStat("Active days", recap.activeDays.toString()),
            WrapUpShareStat(
                "Longest streak",
                "${recap.longestStreak} ${if (recap.longestStreak == 1) "day" else "days"}"
            ),
            WrapUpShareStat(
                "Consistency",
                "${(recap.consistency * 100f).coerceIn(0f, 100f).roundToInt()}%"
            ),
            WrapUpShareStat("Completed", recap.completedCount.toString())
        ),
        topTitlesHeading = heading,
        topTitles = titles.mapIndexed { index, title ->
            WrapUpShareTitle(
                rank = index + 1,
                title = title.title,
                meta = title.metaLine(),
                trailing = titleScore(title.score)
            )
        },
        genres = genreRows(lifetime.topGenres),
        statuses = statusRows(lifetime.listStatuses),
        completionText = completionText,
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

private fun genreRows(genres: List<com.anisequel.domain.usecase.WrapUpNamedCount>): List<WrapUpShareRow> {
    val shown = genres.take(SHARE_ROW_LIMIT)
    val max = shown.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    return shown.map { row ->
        WrapUpShareRow(
            label = row.name,
            value = row.count.toString(),
            fraction = row.count.toFloat() / max
        )
    }
}

private fun statusRows(statuses: List<com.anisequel.domain.usecase.WrapUpNamedCount>): List<WrapUpShareRow> {
    val shown = statuses.take(SHARE_ROW_LIMIT)
    val total = statuses.sumOf { it.count }.coerceAtLeast(1)
    return shown.map { row ->
        WrapUpShareRow(
            label = row.name,
            value = row.count.toString(),
            fraction = row.count.toFloat() / total
        )
    }
}

private fun lifetimeLine(wrapUp: ActivityWrapUp): String? {
    val lifetime = wrapUp.lifetime
    val parts = buildList {
        if (lifetime.minutesWatched > 0L) add("${formatWatchTime(lifetime.minutesWatched)} watched")
        if (lifetime.episodesWatched > 0) add("${lifetime.episodesWatched} episodes")
        if (lifetime.chaptersRead > 0L) add("${lifetime.chaptersRead} chapters")
        lifetime.animeMeanScore?.let { add("mean score ${formatMeanScore(it)}") }
        lifetime.topStudio?.let { add("top studio ${it.name}") }
    }
    return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
}

private fun otakuLine(wrapUp: ActivityWrapUp): String? {
    val lifetime = wrapUp.lifetime
    if (lifetime.minutesWatched <= 0L && lifetime.animeCount <= 0) return null
    val level = wrapUp.otakuLevel
    return "Otaku level ${level.rank} · ${level.title}"
}

private const val SHARE_TITLE_LIMIT = 4
private const val SHARE_ROW_LIMIT = 5
