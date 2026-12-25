package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpLibraryHighlights
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import kotlin.math.roundToInt

/**
 * The Wrapped-inspired distribution cards: top genres, list statuses and the
 * score histogram.
 *
 * Each is a ranked list of labelled bars rather than a pie chart because the
 * question is "which one leads and by how much", and three cards share the
 * same row geometry so they read as one family instead of three experiments.
 */
@Composable
internal fun WrapUpBreakdownRow(
    label: String,
    value: String,
    fraction: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceIn(0.04f, 1f))
                        .clip(ExpressiveShapes.pill)
                        .background(accent)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(62.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

/** Lifetime genre leaders, with bars scaled to the biggest genre. */
@Composable
internal fun WrapUpGenresCard(
    lifetime: WrapUpLifetimeStats,
    modifier: Modifier = Modifier
) {
    val genres = lifetime.topGenres
    if (genres.isEmpty()) return
    val max = genres.maxOf { it.count }.coerceAtLeast(1)
    val accent = chartSlotColor(1)
    WrapUpCard(
        title = "Top genres",
        icon = AppVectorIcons.StatGenre,
        modifier = modifier,
        accentSlot = 1,
        trailing = "Lifetime"
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            genres.forEach { genre ->
                WrapUpBreakdownRow(
                    label = genre.name,
                    value = genre.count.toString(),
                    fraction = genre.count.toFloat() / max,
                    accent = accent
                )
            }
        }
    }
}

/** List status split, with the completion rate in the header pill. */
@Composable
internal fun WrapUpStatusCard(
    lifetime: WrapUpLifetimeStats,
    modifier: Modifier = Modifier
) {
    val statuses = lifetime.listStatuses
    if (statuses.isEmpty()) return
    val total = statuses.sumOf { it.count }.coerceAtLeast(1)
    val accent = chartSlotColor(2)
    val trailing = lifetime.completionRate?.let { rate ->
        val percent = (rate * 100f).coerceIn(0f, 100f).roundToInt()
        "$percent% completed"
    }
    WrapUpCard(
        title = "List status",
        icon = AppVectorIcons.StatStatus,
        modifier = modifier,
        accentSlot = 2,
        trailing = trailing
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            statuses.forEach { row ->
                WrapUpBreakdownRow(
                    label = row.name,
                    value = row.count.toString(),
                    fraction = row.count.toFloat() / total,
                    accent = accent
                )
            }
        }
    }
}

/** How scored anime or manga are spread across out-of-ten bands. */
@Composable
internal fun WrapUpScoreDistributionCard(
    library: WrapUpLibraryHighlights,
    modifier: Modifier = Modifier,
    title: String = "Score distribution",
    accentSlot: Int = 4
) {
    val bands = library.scoreBands
    if (bands.isEmpty()) return
    val max = bands.maxOf { it.count }.coerceAtLeast(1)
    val accent = chartSlotColor(accentSlot)
    WrapUpCard(
        title = title,
        icon = AppVectorIcons.StatScore,
        modifier = modifier,
        accentSlot = accentSlot,
        trailing = "${library.scoredCount} scored"
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            bands.forEach { band ->
                WrapUpBreakdownRow(
                    label = band.name,
                    value = band.count.toString(),
                    fraction = band.count.toFloat() / max,
                    accent = accent
                )
            }
        }
    }
}
