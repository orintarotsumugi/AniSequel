/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: adopted Dantotsu's `CompactStatsContent` manga totals
 * (entries, chapters read, volumes read) and added a manga mean-score cell.
 * AniSequel's existing six-figure anime summary, card layout and formatting
 * helpers are unchanged; no upstream Compose code was copied.
 *
 * Changes on 2026-12-23 (Stats redesign): restyled the summary as tonal icon
 * tiles in a two-row grid and animated the Anime/Manga swap with the shared
 * ExpressiveMotion tokens. Figures, labels and formatting are unchanged. No
 * upstream Compose code was copied.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.viewmodel.UserOverviewUiState

/**
 * The numbers that summarise the selected media type.
 *
 * Anime keeps the six-number two-row card (how much, how long, how highly rated);
 * Manga shows the totals Dantotsu's CompactStatsContent does - entries, chapters
 * and volumes - plus the mean score, because volumes and chapters are the units
 * a manga reader compares just as hours are for anime.
 */
@Composable
internal fun SummaryCard(
    state: UserOverviewUiState.Success,
    mediaType: StatsMediaType = StatsMediaType.ANIME,
    modifier: Modifier = Modifier
) {
    ChartCard(
        title = "Summary",
        icon = AppVectorIcons.StatSummary,
        modifier = modifier,
        accentSlot = 0
    ) {
        AnimatedContent(
            targetState = mediaType,
            transitionSpec = {
                val enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(
                        initialScale = 0.96f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    )
                val exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleOut(
                        targetScale = 0.98f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    )
                (enter togetherWith exit).using(
                    SizeTransform(clip = false) { _, _ ->
                        ExpressiveMotion.FastSpatialSize
                    }
                )
            },
            modifier = Modifier.fillMaxWidth(),
            label = "summary_media"
        ) { shown ->
            when (shown) {
                StatsMediaType.MANGA -> SummaryGrid(
                    cells = listOf(
                        SummaryCell(
                            state.mangaCount.toString(),
                            "Manga\nEntries",
                            chartSlotColor(5),
                            AppVectorIcons.FavouriteManga
                        ),
                        SummaryCell(
                            state.mangaChaptersRead.toString(),
                            "Chapters\nRead",
                            chartSlotColor(1),
                            AppVectorIcons.ChapterProgress
                        ),
                        SummaryCell(
                            state.mangaVolumesRead.toString(),
                            "Volumes\nRead",
                            chartSlotColor(2),
                            AppVectorIcons.Library
                        ),
                        SummaryCell(
                            state.mangaMeanScore?.takeIf { it > 0.0 }
                                ?.let { formatMeanScore(it) } ?: "-",
                            "Mean Score",
                            chartSlotColor(3),
                            AppVectorIcons.StatScore
                        )
                    ),
                    columns = 2
                )

                StatsMediaType.ANIME -> SummaryGrid(
                    cells = listOf(
                        // "Anime", not "Total". The cell sits in the same card as a
                        // "Manga" one and is AniList's anime count, so "Total" read as the
                        // total of both - a number that is right beside a second number it
                        // does not include.
                        SummaryCell(
                            state.animeCount.toString(),
                            "Anime",
                            chartSlotColor(0),
                            AppVectorIcons.FavouriteAnime
                        ),
                        SummaryCell(
                            state.episodesWatched.toString(),
                            "Episodes\nWatched",
                            chartSlotColor(1),
                            AppVectorIcons.StatEpisodeCount
                        ),
                        SummaryCell(
                            formatWatchTime(state.minutesWatched),
                            "Time\nWatched",
                            chartSlotColor(2),
                            AppVectorIcons.Schedule
                        ),
                        SummaryCell(
                            state.meanScore?.takeIf { it > 0.0 }
                                ?.let { formatMeanScore(it) } ?: "-",
                            "Mean Score",
                            chartSlotColor(3),
                            AppVectorIcons.StatScore
                        ),
                        SummaryCell(
                            state.standardDeviation?.takeIf { it > 0 }
                                ?.let { "±$it" } ?: "-",
                            "Standard\nDeviation",
                            chartSlotColor(4),
                            AppVectorIcons.StatSummary
                        ),
                        SummaryCell(
                            state.mangaCount.toString(),
                            "Manga",
                            chartSlotColor(5),
                            AppVectorIcons.FavouriteManga
                        )
                    ),
                    columns = 3
                )
            }
        }
    }
}

private data class SummaryCell(
    val value: String,
    val label: String,
    val accent: Color,
    val icon: ImageVector
)

@Composable
private fun SummaryGrid(
    cells: List<SummaryCell>,
    columns: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cells.chunked(columns).forEach { rowCells ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowCells.forEach { cell ->
                    SummaryTile(
                        cell = cell,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                // Keep a short last row aligned with the full rows above it.
                repeat(columns - rowCells.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(
    cell: SummaryCell,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(cell.accent.copy(alpha = 0.10f))
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(MaterialTheme.shapes.small)
                .background(cell.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = cell.icon,
                contentDescription = null,
                tint = cell.accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = cell.value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = cell.accent,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = cell.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // Two lines always, so "Anime" and "Episodes / Watched" tiles are
            // the same height instead of leaving the first row ragged.
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
