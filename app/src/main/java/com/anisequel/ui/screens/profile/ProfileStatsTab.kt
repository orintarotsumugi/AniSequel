/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: adapted the Type (Anime/Manga) and View (Count/Hours-
 * or-Chapters/Mean Score) filters, the Overview/Genres/Tags/Years/People section
 * grouping and the Length, Start Year, Voice Actors, Staff and Studios cards from
 * `profile/StatsFragment.kt` and `profile/StatCharts.kt`. Reimplemented with
 * AniSequel's Material 3 cards and kept the existing chart cards, formatters,
 * test tags and semantics; no upstream Compose code was copied.
 *
 * Changes on 2026-12-23 (Stats redesign): People now uses the avatar cards with
 * person/studio navigation callbacks, and list items animate into place with the
 * shared ExpressiveMotion tokens. Chart labels and test tags are unchanged.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.BucketTally
import com.anisequel.domain.usecase.ListEntryInsights
import com.anisequel.domain.usecase.PeopleTally
import com.anisequel.domain.usecase.ProfileMediaStats
import com.anisequel.domain.usecase.SegmentTally
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.domain.usecase.StatsMetric
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.UserOverviewUiState
import kotlin.math.roundToInt

/**
 * The Stats tab.
 *
 * ## Two sources, one screen
 *
 * The expanded `statistics` block answers the anime and manga distributions
 * Dantotsu's Stats screen charts (statuses, scores, formats, lengths, years,
 * countries, genres, tags, people and studios) together with Count, Time and
 * Mean Score for every row. Country/watch year/episode bands still fall back to
 * the media list where AniList has no matching row, and older cached payloads
 * fall back to the previous aggregate/entry insights via
 * `BuildProfileStatsUseCase`. The Type and View chips apply to every chart.
 *
 * ## Why the counts here and on the dashboard cannot disagree
 *
 * The status and format charts are AniList's own tallies. The dashboard's
 * "Completed" count is tallied from the list. They agree for every account below
 * AniList's 11,000-entry cap on `MediaListCollection`, and the cap is the only
 * case where they do not - so the header card says "from AniList" rather than
 * presenting both as the same number.
 *
 * Adapted from Dantotsu's Stats screen (`profile/StatsFragment.kt` and
 * `profile/StatCharts.kt`): the Anime/Manga and Count/Time/Mean Score controls,
 * Sections, and additional statistic cards. Existing AniSequel cards and chart
 * semantics are preserved. See THIRD_PARTY_NOTICES.md.
 */
@Composable
fun ProfileStatsTab(
    state: UserOverviewUiState.Success,
    contentPadding: PaddingValues,
    /**
     * Which group of charts is on screen.
     *
     * Hoisted to the screen and passed down rather than held here - see
     * [StatsSection] for why a `remember` inside this tab loses the choice on every
     * tab switch. Defaulted so a caller that does not offer the switch still gets
     * the whole picture.
     */
    section: StatsSection = StatsSection.OVERVIEW,
    onSelectSection: (StatsSection) -> Unit = {},
    /**
     * Why the media list could not be read, or null when it was.
     *
     * Four of this tab's charts are tallied from the list rather than from AniList's
     * aggregates, and a list that failed to arrive left them empty with no note at
     * all: the page said "Nothing recorded yet" under a genre chart for an account
     * with nine hundred entries. The Library tab has carried this reason since it was
     * the only surface that read the list (see [UserOverviewUiState.Success.libraryError]);
     * the tab with the most to lose from it was the one not asking.
     */
    libraryError: String? = null,
    mediaType: StatsMediaType = StatsMediaType.ANIME,
    onSelectMediaType: (StatsMediaType) -> Unit = {},
    metric: StatsMetric = StatsMetric.COUNT,
    onSelectMetric: (StatsMetric) -> Unit = {},
    /** Opens a voice actor or staff member's person sheet; null leaves rows inert. */
    onOpenStaff: ((Int) -> Unit)? = null,
    /** Opens a studio page from the Studios card; null leaves rows inert. */
    onOpenStudio: ((Int, String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * Hoisted by the screen so this tab's scroll position outlives a tab switch.
     *
     * The Stats tab is the one most likely to be scrolled and then left - to
     * look something up and come back - so it is the one that loses most from
     * `AnimatedContent` disposing the state along with the tab.
     */
    listState: LazyListState = rememberLazyListState()
) {
    val mediaStats = state.profileStats.media(mediaType)
    // Count the rows each section will actually draw under the selected filter.
    // The old tab read these off `insights`, where tags are already capped at
    // twelve; using the raw API list here would label "Tags (61)" beside twelve
    // rows, and the chip is supposed to answer whether a section is worth opening.
    val genreCount = mediaStats.genreChart(metric, mediaType).size
    val tagCount = mediaStats.tagChart(metric, mediaType).size
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_stats_tab"),
        contentPadding = profileListPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        state = listState
    ) {
        // The charts that come from AniList's own aggregates are already right;
        // the ones tallied from the media list are not, and the note says which
        // rather than leaving a reader to wonder why "Country" is half empty.
        if (state.isLibraryLoading) {
            item(key = "pending_data") {
                PendingDataNote("Still counting this list - the entry tallies are on their way")
            }
        } else if (libraryError != null) {
            // A failure is the other way these charts are empty, and it is not a wait:
            // the note says which charts are affected so the ones that came from
            // AniList's own aggregates are not read as wrong.
            item(key = "failed_data") {
                // The reason arrives with or without a closing full stop depending on
                // which layer wrote it, so the sentence is built from a trimmed copy
                // rather than ending up with ".." or with two sentences run together -
                // the Library tab's version of this note has the same job.
                PendingDataNote(
                    message = "Couldn't count this list - ${libraryError.trimEnd('.')}. " +
                        "The charts that come from AniList's own totals are complete.",
                    busy = false
                )
            }
        }

        item(key = "stats_filters") {
            StatsFilters(
                selectedMedia = mediaType,
                selectedMetric = metric,
                onSelectMedia = onSelectMediaType,
                onSelectMetric = onSelectMetric,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }

        item(key = "stats_sections") {
            StatsSectionRow(
                selected = section,
                genreCount = genreCount,
                tagCount = tagCount,
                onSelect = onSelectSection,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }

        // Each branch contributes its own items to the same `LazyColumn`, so a
        // section swap replaces the list rather than nesting a second scrollable
        // viewport inside the first - which is what a `when` around a child
        // `LazyColumn` would have done.
        when (section) {
            StatsSection.OVERVIEW -> overviewCharts(state, mediaStats, mediaType, metric)
            StatsSection.GENRES -> genreChart(mediaStats, mediaType, metric)
            StatsSection.TAGS -> tagChart(mediaStats, mediaType, metric)
            StatsSection.YEARS -> yearCharts(mediaStats, mediaType, metric)
            StatsSection.PEOPLE -> peopleCharts(
                mediaStats = mediaStats,
                mediaType = mediaType,
                metric = metric,
                onOpenStaff = onOpenStaff,
                onOpenStudio = onOpenStudio
            )
        }
    }
}

/**
 * The Overview: every distribution that is read in one pass.
 *
 * Kept as one scope rather than inlined so the `when` above reads as named
 * destinations instead of hundreds of lines of cards between its braces.
 */
private fun LazyListScope.overviewCharts(
    state: UserOverviewUiState.Success,
    mediaStats: ProfileMediaStats,
    mediaType: StatsMediaType,
    metric: StatsMetric
) {
    item(key = "summary") {
        SummaryCard(
            state = state,
            mediaType = mediaType,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }

    item(key = "score") {
        val rows = mediaStats.scoreChart(metric, mediaType)
        ScoreDistributionCard(
            rows = rows,
            metric = metric,
            mediaType = mediaType,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }

    val lengths = mediaStats.lengthChart(metric, mediaType)
    if (lengths.isNotEmpty()) {
        item(key = "length") {
            BarChartCard(
                title = "Length Distribution",
                icon = AppVectorIcons.StatEpisodeCount,
                rows = lengths,
                labelWidth = 72.dp,
                subtitle = metric.description(mediaType),
                accentSlot = 1,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    if (mediaType == StatsMediaType.ANIME && metric == StatsMetric.COUNT) {
        item(key = "episodes") {
            BarChartCard(
                title = "Episode Count",
                icon = AppVectorIcons.StatEpisodeCount,
                rows = state.entryInsights.episodeBuckets,
                labelWidth = 48.dp,
                subtitle = episodeBucketSubtitle(state.entryInsights),
                accentSlot = 1,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    item(key = "status") {
        if (metric == StatsMetric.COUNT) {
            StatusDistributionCard(
                distribution = mediaStats.statusDistribution(mediaType),
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        } else {
            BarChartCard(
                title = "Status Distribution",
                icon = AppVectorIcons.StatStatus,
                rows = mediaStats.statusChart(metric, mediaType),
                labelWidth = 92.dp,
                subtitle = metric.description(mediaType),
                accentSlot = 2,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    item(key = "format") {
        if (metric == StatsMetric.COUNT) {
            val rows = mediaStats.formatChart(StatsMetric.COUNT, mediaType)
            FormatDistributionCard(
                rows = rows,
                total = rows.sumOf { it.count },
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        } else {
            BarChartCard(
                title = "Format Distribution",
                icon = AppVectorIcons.StatFormat,
                rows = mediaStats.formatChart(metric, mediaType),
                labelWidth = 92.dp,
                subtitle = metric.description(mediaType),
                accentSlot = 3,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    val countries = mediaStats.countryChart(metric, mediaType)
    if (countries.isNotEmpty()) {
        item(key = "country") {
            BarChartCard(
                title = "Country Distribution",
                icon = AppVectorIcons.StatCountry,
                rows = countries,
                labelWidth = 92.dp,
                subtitle = if (metric == StatsMetric.COUNT) {
                    "Total entries: ${countries.sumOf { it.count }}"
                } else {
                    metric.description(mediaType)
                },
                accentSlot = 4,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    val releaseYears = mediaStats.releaseYearChart(metric, mediaType)
    if (releaseYears.isNotEmpty()) {
        item(key = "release_year") {
            BarChartCard(
                title = "Release Year",
                icon = AppVectorIcons.StatReleaseYear,
                rows = releaseYears,
                labelWidth = 48.dp,
                subtitle = if (metric == StatsMetric.COUNT) {
                    "Total entries: ${releaseYears.sumOf { it.count }}"
                } else {
                    metric.description(mediaType)
                },
                // One hue, not the six-slot ramp: a year chart has too many rows
                // for a rotating palette to mean anything, and rotating it makes
                // neighbouring bars look like different categories.
                barColor = MaterialTheme.colorScheme.primary,
                accentSlot = 0,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }

    if (mediaType == StatsMediaType.ANIME &&
        metric == StatsMetric.COUNT &&
        state.entryInsights.watchYears.isNotEmpty()
    ) {
        item(key = "watch_year") {
            BarChartCard(
                title = "Watch Year",
                icon = AppVectorIcons.StatWatchYear,
                rows = state.entryInsights.watchYears,
                labelWidth = 48.dp,
                subtitle = "Finished ${finishedEntriesLabel(state.entryInsights.watchYears)}",
                barColor = MaterialTheme.colorScheme.primary,
                accentSlot = 5,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }
}

/**
 * The genre table on its own.
 *
 * Rendered even when the list has no genres, because "Nothing recorded yet" is a
 * true answer to the question the chip asked. The card used to be added
 * conditionally, so an empty chart was simply absent and the section could not
 * exist at all.
 */
private fun LazyListScope.genreChart(
    mediaStats: ProfileMediaStats,
    mediaType: StatsMediaType,
    metric: StatsMetric
) {
    val rows = mediaStats.genreChart(metric, mediaType)
    item(key = "genres") {
        BarChartCard(
            title = "Genres",
            icon = AppVectorIcons.StatGenre,
            rows = rows,
            labelWidth = 92.dp,
            trailing = "${rows.size}",
            subtitle = if (metric == StatsMetric.COUNT) {
                "By entries on your list"
            } else {
                metric.description(mediaType)
            },
            accentSlot = 1,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
}

/** The tag table on its own. See [genreChart] for why it is unconditional. */
private fun LazyListScope.tagChart(
    mediaStats: ProfileMediaStats,
    mediaType: StatsMediaType,
    metric: StatsMetric
) {
    val rows = mediaStats.tagChart(metric, mediaType)
    item(key = "tags") {
        BarChartCard(
            title = "Tags",
            icon = AppVectorIcons.Tag,
            rows = rows,
            labelWidth = 116.dp,
            trailing = "${rows.size}",
            subtitle = if (metric == StatsMetric.COUNT) {
                "Your most frequent tags"
            } else {
                metric.description(mediaType)
            },
            accentSlot = 4,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
}

/** Release Year and Start Year, as Dantotsu's Years section groups them. */
private fun LazyListScope.yearCharts(
    mediaStats: ProfileMediaStats,
    mediaType: StatsMediaType,
    metric: StatsMetric
) {
    val releaseRows = mediaStats.releaseYearChart(metric, mediaType)
    item(key = "years_release") {
        BarChartCard(
            title = "Release Year",
            icon = AppVectorIcons.StatReleaseYear,
            rows = releaseRows,
            labelWidth = 48.dp,
            subtitle = yearSubtitle(releaseRows, metric, mediaType),
            barColor = MaterialTheme.colorScheme.primary,
            accentSlot = 0,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }

    val startRows = mediaStats.startYearChart(metric, mediaType)
    item(key = "years_start") {
        BarChartCard(
            title = "Start Year",
            icon = AppVectorIcons.StatWatchYear,
            rows = startRows,
            labelWidth = 48.dp,
            subtitle = yearSubtitle(startRows, metric, mediaType),
            barColor = MaterialTheme.colorScheme.primary,
            accentSlot = 3,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
}

/** Voice Actors, Staff and Studios from Dantotsu's People section. */
private fun LazyListScope.peopleCharts(
    mediaStats: ProfileMediaStats,
    mediaType: StatsMediaType,
    metric: StatsMetric,
    onOpenStaff: ((Int) -> Unit)?,
    onOpenStudio: ((Int, String?) -> Unit)?
) {
    val openPerson: ((PeopleTally) -> Unit)? =
        onOpenStaff?.let { open -> { tally -> tally.id?.let(open) } }
    val openStudio: ((PeopleTally) -> Unit)? =
        onOpenStudio?.let { open -> { tally -> tally.id?.let { open(it, tally.label) } } }

    item(key = "people_voice_actors") {
        PeopleChartCard(
            title = "Voice Actors",
            icon = AppVectorIcons.Mic,
            rows = mediaStats.voiceActorPeople(metric, mediaType),
            fallbackIcon = AppVectorIcons.Mic,
            subtitle = metric.description(mediaType),
            accentSlot = 1,
            onOpen = openPerson,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
    item(key = "people_staff") {
        PeopleChartCard(
            title = "Staff",
            icon = AppVectorIcons.FavouriteStaff,
            rows = mediaStats.staffPeople(metric, mediaType),
            fallbackIcon = AppVectorIcons.FavouriteStaff,
            subtitle = metric.description(mediaType),
            accentSlot = 5,
            onOpen = openPerson,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
    item(key = "people_studios") {
        PeopleChartCard(
            title = "Studios",
            icon = AppVectorIcons.FavouriteStudios,
            rows = mediaStats.studioPeople(metric, mediaType),
            fallbackIcon = AppVectorIcons.Studio,
            subtitle = metric.description(mediaType),
            accentSlot = 4,
            onOpen = openStudio,
            modifier = Modifier.animateItem(
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
}

private fun yearSubtitle(
    rows: List<BucketTally>,
    metric: StatsMetric,
    mediaType: StatsMediaType
): String = if (metric == StatsMetric.COUNT) {
    "Total entries: ${rows.sumOf { it.count }}"
} else {
    metric.description(mediaType)
}

/**
 * The score chart, coloured by score band.
 *
 * The colour is the point of this chart and it is why [BarChartCard] takes a
 * `barColor` override and why the years charts use a single hue: 100 should be
 * the app's green, 50 its red, on *every* row of the chart, so that scanning it
 * shows which scores are high without reading a single number. A chart of one hue
 * would show only which scores are common, which is a different and much less
 * interesting question.
 */
@Composable
private fun ScoreDistributionCard(
    rows: List<BucketTally>,
    metric: StatsMetric,
    mediaType: StatsMediaType,
    modifier: Modifier = Modifier
) {
    val maxScore = rows.maxOfOrNull { it.label.toIntOrNull() ?: 0 }
        ?.takeIf { it > 0 } ?: 100
    ChartCard(
        title = "Score Distribution",
        icon = AppVectorIcons.StatScore,
        modifier = modifier,
        trailing = if (metric == StatsMetric.COUNT) {
            rows.sumOf { it.count }.takeIf { it > 0 }?.toString()
        } else {
            null
        },
        accentSlot = 4
    ) {
        if (rows.isEmpty()) {
            EmptyChartNote("Nothing scored on this list yet")
            return@ChartCard
        }

        rows.forEach { row ->
            key(row.label) {
                ScoreRow(row = row, maxScore = maxScore)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (metric == StatsMetric.COUNT) {
                "Out of 100, as AniList records it"
            } else {
                metric.description(mediaType)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScoreRow(row: BucketTally, maxScore: Int) {
    val fraction = scoreBarFraction(row.label, maxScore)
    // Red for the bottom of the scale, amber in the middle, the app's green at the
    // top. Interpolated through the status colours the rest of the app uses, so
    // the "high score" green here is the same green as the success chip.
    val color = scoreColor(fraction)

    BarRow(row = row, labelWidth = 48.dp, color = color)
}

/**
 * Where a score sits on the scale the profile actually uses.
 *
 * This divided by 100 unconditionally while the label scale can end at 10, so
 * every row on a ten-point account was a tenth of the way up the ramp and the
 * whole chart stayed warning-red. The denominator is the chart's own top score.
 */
internal fun scoreBarFraction(label: String, maxScore: Int): Float {
    if (maxScore <= 0) return 0f
    val score = label.toIntOrNull() ?: return 0f
    return (score.toFloat() / maxScore).coerceIn(0f, 1f)
}

@Composable
private fun scoreColor(fraction: Float): Color {
    val status = AniSequelTheme.statusColors
    val scheme = MaterialTheme.colorScheme
    return when {
        fraction >= 0.85f -> status.success
        fraction >= 0.7f -> scheme.primary
        fraction >= 0.5f -> scheme.tertiary
        else -> status.warning
    }
}

/**
 * Format Distribution as a segmented bar, not a bar chart.
 *
 * Same reasoning as Status Distribution: the four formats of a list are shares of
 * one whole, and the comparison a person makes - "most of my list is TV" - is a
 * comparison between parts.
 */
@Composable
private fun FormatDistributionCard(
    rows: List<BucketTally>,
    total: Int,
    modifier: Modifier = Modifier
) {
    ChartCard(
        title = "Format Distribution",
        icon = AppVectorIcons.StatFormat,
        modifier = modifier,
        trailing = total.takeIf { it > 0 }?.toString(),
        accentSlot = 3
    ) {
        if (rows.isEmpty() || total <= 0) {
            EmptyChartNote("No formats recorded")
            return@ChartCard
        }

        val segments = rows.mapIndexed { index, bucket ->
            SegmentTally(
                label = bucket.label,
                count = bucket.count,
                share = bucket.count.toFloat() / total,
                slot = index
            )
        }

        SegmentStrip(segments = segments)
        Spacer(modifier = Modifier.height(12.dp))

        rows.forEachIndexed { index, bucket ->
            FormatRow(
                label = bucket.label,
                count = bucket.count,
                share = bucket.count.toFloat() / total,
                color = chartSlotColor(index)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Total entries: $total",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FormatRow(label: String, count: Int, share: Float, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            // Same rule as the bar rows: the swatch is a picture, and three
            // separate `Text`s read as "TV", "120", "74%" as if they had no
            // relationship. One description says what the row says.
            .clearAndSetSemantics {
                contentDescription = "$label: $count, ${(share * 100).roundToInt()} percent"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(color)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "${(share * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 42.dp),
            textAlign = TextAlign.End
        )
    }
}

private fun episodeBucketSubtitle(insights: ListEntryInsights): String? {
    val entries = insights.entriesWithoutEpisodes
    if (entries <= 0) return null
    return if (entries == 1) {
        "1 entry has no episode count yet"
    } else {
        "$entries entries have no episode count yet"
    }
}

/**
 * "1 entry" / "258 entries", for the Watch Year chart's subtitle.
 *
 * The subtitle read "Finished 1 entries" on an account that had finished one title in
 * its first year, which is the same singular the episode note ten lines above already
 * gets right - a count interpolated into a fixed plural is a sentence that only reads
 * correctly for the accounts nobody looks at.
 */
internal fun finishedEntriesLabel(watchYears: List<BucketTally>): String {
    val count = watchYears.sumOf { it.count }
    return if (count == 1) "1 entry" else "$count entries"
}
