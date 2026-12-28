package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.WrapUpLifetimeStats
import com.anisequel.domain.usecase.WrapUpLibraryHighlights
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Wrapped-inspired distribution cards: top genres, list statuses and the
 * score histogram.
 *
 * Each is a ranked list of labelled bars rather than a pie chart because the
 * question is "which one leads and by how much", and three cards share the
 * same row geometry so they read as one family instead of three experiments.
 */

/**
 * A horizontal pill bar that animates its fill in the draw phase.
 *
 * The old bars in this family either animated `fillMaxWidth` (which re-ran
 * layout every animation frame) or did not animate at all. Reading the spring
 * inside [Canvas] keeps the animation on the draw phase, and the reveal starts
 * from zero so scrolling a card into view feels alive instead of stamped in.
 */
@Composable
internal fun WrapUpAnimatedBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    animationSpec: FiniteAnimationSpec<Float> = ExpressiveMotion.DefaultSpatial,
    label: String = "wrapup_bar"
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val progress = animateFloatAsState(
        targetValue = if (revealed) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = animationSpec,
        label = label
    )
    Canvas(modifier = modifier) {
        val height = size.height
        val capsule = CornerRadius(height / 2f, height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = capsule)
        if (fraction <= 0f) return@Canvas
        val value = progress.value.coerceIn(0f, 1f)
        if (value <= 0f) return@Canvas
        val barWidth = size.width * value.coerceAtLeast(0.04f).coerceAtMost(1f)
        val radius = min(height, barWidth) / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset.Zero,
            size = Size(barWidth, height),
            cornerRadius = CornerRadius(radius, radius)
        )
    }
}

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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(112.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        WrapUpAnimatedBar(
            fraction = fraction,
            color = accent,
            modifier = Modifier
                .weight(1f)
                .height(14.dp),
            label = "wrapup_breakdown_${label}"
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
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
    WrapUpCard(
        title = "Top genres",
        icon = AppVectorIcons.StatGenre,
        modifier = modifier,
        accentSlot = 1,
        trailing = "Lifetime",
        description = "The genres that appear most across your anime and manga lists, " +
            "merged into one ranking so the card describes your whole profile."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            genres.forEachIndexed { index, genre ->
                WrapUpBreakdownRow(
                    label = genre.name,
                    value = genre.count.toString(),
                    fraction = genre.count.toFloat() / max,
                    accent = chartSlotColor(index)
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
    val trailing = lifetime.completionRate?.let { rate ->
        val percent = (rate * 100f).coerceIn(0f, 100f).roundToInt()
        "$percent% completed"
    }
    WrapUpCard(
        title = "List status",
        icon = AppVectorIcons.StatStatus,
        modifier = modifier,
        accentSlot = 2,
        trailing = trailing,
        description = "Every entry on your lists grouped by status. The header pill shows " +
            "the share that reached Completed across both anime and manga."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            statuses.forEachIndexed { index, row ->
                WrapUpBreakdownRow(
                    label = row.name,
                    value = row.count.toString(),
                    fraction = row.count.toFloat() / total,
                    accent = chartSlotColor(index)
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
    WrapUpCard(
        title = title,
        icon = AppVectorIcons.StatScore,
        modifier = modifier,
        accentSlot = accentSlot,
        trailing = "${library.scoredCount} scored",
        description = "Scored entries split into five out-of-ten bands, so you can see " +
            "whether your ratings cluster high, sit in the middle, or spread out."
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            bands.forEachIndexed { index, band ->
                WrapUpBreakdownRow(
                    label = band.name,
                    value = band.count.toString(),
                    fraction = band.count.toFloat() / max,
                    accent = chartSlotColor(index)
                )
            }
        }
    }
}
