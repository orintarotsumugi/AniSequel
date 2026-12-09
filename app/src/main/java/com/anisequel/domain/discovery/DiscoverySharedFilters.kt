package com.anisequel.domain.discovery

import com.anisequel.data.model.formatLabelOf

/**
 * The filter rules anime and manga discovery both offer, written once.
 *
 * The two adapters describe the same reader looking at the same AniList data, and
 * they had a copy of each of these specs: genres worth hiding, the tag cloud, the
 * year and the two date bounds, the format, the score and the popularity. The
 * copies had already begun to differ in the places that do not need to - a
 * `mapNotNull { it.format }` that drops a blank token in one file and keeps it in
 * the other - and every future change to a shared rule would have had to be
 * remembered twice.
 *
 * What stays in the adapters is what actually differs: the words ("Aired from" is
 * not "Published from"), whether a format is a manga's or an anime's, the length
 * rule, and the anime-only season and studio. [releaseStatus] takes its label from
 * the caller for the same reason.
 */

/** Genres and the two negative genre rules: selectable, or vetoed. */
internal fun storyChoiceFilters(): List<DiscoveryFilterSpec> = listOf(
    ChoiceFilterSpec(
        id = DiscoveryFilterId.GENRE,
        label = "Genres",
        group = DiscoveryFilterGroup.STORY,
        optionSource = { items -> items.flatMap { it.genres }.distinct().sorted() },
        valuesOf = { it.genres.toSet() }
    ),
    ChoiceFilterSpec(
        id = DiscoveryFilterId.EXCLUDED_GENRE,
        label = "Exclude genres",
        group = DiscoveryFilterGroup.STORY,
        optionSource = { items -> items.flatMap { it.genres }.distinct().sorted() },
        valuesOf = { it.genres.toSet() },
        excludes = true
    ),
    ChoiceFilterSpec(
        id = DiscoveryFilterId.TAG,
        label = "Tags",
        group = DiscoveryFilterGroup.STORY,
        optionSource = { items -> topValues(items, limit = 40) { it.tags } },
        valuesOf = { it.tags.toSet() }
    ),
    ChoiceFilterSpec(
        id = DiscoveryFilterId.EXCLUDED_TAG,
        label = "Exclude tags",
        group = DiscoveryFilterGroup.STORY,
        optionSource = { items -> topValues(items, limit = 40) { it.tags } },
        valuesOf = { it.tags.toSet() },
        excludes = true
    )
)

/** The year and the two calendar bounds. Only the verbs differ. */
internal fun releaseDateFilters(fromLabel: String, untilLabel: String): List<DiscoveryFilterSpec> =
    listOf(
        RangeFilterSpec(
            id = DiscoveryFilterId.YEAR,
            label = "Year",
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "year",
            valueOf = { it.year }
        ),
        DateFilterSpec(
            id = DiscoveryFilterId.START_DATE,
            label = fromLabel,
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "start date",
            valueOf = { it.startDateDay }
        ),
        DateFilterSpec(
            id = DiscoveryFilterId.END_DATE,
            label = untilLabel,
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "end date",
            valueOf = { it.endDateDay }
        )
    )

/** The format chips, worded for this media type. */
internal fun formatFilter(isManga: Boolean): DiscoveryFilterSpec = ChoiceFilterSpec(
    id = DiscoveryFilterId.FORMAT,
    label = "Format",
    group = DiscoveryFilterGroup.RELEASE,
    optionSource = { items ->
        // Blank tokens are dropped rather than offered: the sheet would draw an
        // empty chip, and the stored value would match nothing but itself.
        items.mapNotNull { it.format?.takeIf(String::isNotBlank) }.distinct().sorted()
    },
    valuesOf = { listOfNotNull(it.format?.takeIf(String::isNotBlank)).toSet() },
    display = { formatLabelOf(it, isManga = isManga) }
)

/**
 * The status chips, in the order a reader reads them.
 *
 * The options are the statuses the pool actually contains, filtered out of
 * [order] rather than out of the pool: two titles sharing a status must produce
 * one chip, in the same place in the row every time.
 */
internal fun releaseStatusFilter(
    label: String,
    order: List<String>,
    display: (String) -> String
): DiscoveryFilterSpec = ChoiceFilterSpec(
    id = DiscoveryFilterId.RELEASE_STATUS,
    label = label,
    group = DiscoveryFilterGroup.RELEASE,
    optionSource = { items ->
        order.filter { status ->
            items.any { it.releaseStatus.equals(status, ignoreCase = true) }
        }
    },
    // Locale.ROOT: these tokens are matched against literals below, and a
    // Turkish fold ("RELEASING" with a dotted I) matched none of them.
    valuesOf = { listOfNotNull(it.releaseStatus?.uppercase(java.util.Locale.ROOT)).toSet() },
    display = display
)

/**
 * The statuses a discovery deck can filter by, in the order a reader reads them.
 *
 * Shared because the chips are built from the statuses the pool is actually in,
 * which are the same release states whatever kind of title is being read.
 */
internal val releaseStatusOrder = listOf(
    "RELEASING",
    "NOT_YET_RELEASED",
    "FINISHED",
    "HIATUS",
    "CANCELLED"
)

/** The two audience ranges. Every media type AniList serves has both. */
internal fun audienceFilters(): List<DiscoveryFilterSpec> = listOf(
    RangeFilterSpec(
        id = DiscoveryFilterId.SCORE,
        label = "Score",
        group = DiscoveryFilterGroup.AUDIENCE,
        missingNoun = "score",
        valueOf = { it.averageScore }
    ),
    RangeFilterSpec(
        id = DiscoveryFilterId.POPULARITY,
        label = "Popularity",
        group = DiscoveryFilterGroup.AUDIENCE,
        missingNoun = "popularity",
        valueOf = { it.popularity }
    )
)
