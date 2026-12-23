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
 */

package com.anisequel.ui.screens.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.viewmodel.UserOverviewUiState

/**
 * The numbers that summarise the selected media type.
 *
 * Anime keeps the six-number two-row card (how much, how long, how highly rated);
 * Manga shows the three totals Dantotsu's CompactStatsContent does - entries,
 * chapters and volumes - because volumes and chapters are the units a manga
 * reader compares, just as hours are for anime.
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
        if (mediaType == StatsMediaType.MANGA) {
            SummaryRow(
                cells = listOf(
                    SummaryCell(state.mangaCount.toString(), "Manga", chartSlotColor(5)),
                    SummaryCell(state.mangaChaptersRead.toString(), "Chapters\nRead", chartSlotColor(1)),
                    SummaryCell(state.mangaVolumesRead.toString(), "Volumes\nRead", chartSlotColor(2))
                )
            )
            Spacer(modifier = Modifier.height(18.dp))
            SummaryRow(
                cells = listOf(
                    SummaryCell(
                        state.mangaMeanScore?.takeIf { it > 0.0 }?.let { formatMeanScore(it) } ?: "-",
                        "Mean Score",
                        chartSlotColor(3)
                    )
                )
            )
        } else {
            SummaryRow(
                cells = listOf(
                    // "Anime", not "Total". The cell sits in the same card as a
                    // "Manga" one and is AniList's anime count, so "Total" read as the
                    // total of both - a number that is right beside a second number it
                    // does not include.
                    SummaryCell(state.animeCount.toString(), "Anime", chartSlotColor(0)),
                    SummaryCell(state.episodesWatched.toString(), "Episodes\nWatched", chartSlotColor(1)),
                    SummaryCell(formatWatchTime(state.minutesWatched), "Time\nWatched", chartSlotColor(2))
                )
            )
            Spacer(modifier = Modifier.height(18.dp))
            SummaryRow(
                cells = listOf(
                    SummaryCell(
                        state.meanScore?.takeIf { it > 0.0 }?.let { formatMeanScore(it) } ?: "-",
                        "Mean Score",
                        chartSlotColor(3)
                    ),
                    SummaryCell(
                        state.standardDeviation?.takeIf { it > 0 }?.let { "±$it" } ?: "-",
                        "Standard\nDeviation",
                        chartSlotColor(4)
                    ),
                    SummaryCell(state.mangaCount.toString(), "Manga", chartSlotColor(5))
                )
            )
        }
    }
}

private data class SummaryCell(
    val value: String,
    val label: String,
    val accent: androidx.compose.ui.graphics.Color
)

@Composable
private fun SummaryRow(cells: List<SummaryCell>) {
    Row(modifier = Modifier.fillMaxWidth()) {
        cells.forEach { cell ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = cell.value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cell.accent,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = cell.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
