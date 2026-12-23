package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.BucketTally
import com.anisequel.domain.usecase.SegmentTally
import com.anisequel.domain.usecase.StatusDistribution
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.AniSequelTheme

/**
 * The palette the Stats tab's charts share.
 *
 * Six slots walked in order, so the first segment of the Status chart and the
 * first bar of the Format chart are the same colour - which is what makes the two
 * cards comparable at a glance. And they are the app's own roles rather than six
 * hardcoded hex values, because hardcoded ramps stop being readable on a light
 * theme with a wallpaper-derived palette.
 */
@Composable
internal fun chartSlotColor(slot: Int): Color {
    val scheme = MaterialTheme.colorScheme
    return when (slot % CHART_SLOTS) {
        0 -> scheme.primary
        1 -> scheme.secondary
        2 -> AniSequelTheme.statusColors.success
        3 -> scheme.tertiary
        4 -> AniSequelTheme.statusColors.info
        5 -> AniSequelTheme.statusColors.warning
        else -> scheme.primary
    }
}

private const val CHART_SLOTS = 6

/**
 * The Stats tab's card shell: an icon tile and a title.
 *
 * Every chart on that tab is this card with different content. Written once
 * because they were going to drift - four cards whose headers sat at three
 * different heights because three of them were written before the fourth.
 */
@Composable
fun ChartCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    maxWidth: Dp = ProfileMaxContentWidth,
    trailing: String? = null,
    accentSlot: Int = 0,
    content: @Composable () -> Unit
) {
    val accent = chartSlotColor(accentSlot)
    Card(
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("chart_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            accent.copy(alpha = 0.30f)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (trailing != null) {
                    Text(
                        text = trailing,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(ExpressiveShapes.pill)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

/**
 * Status Distribution: a scrolling row of count chips and one strip beneath them.
 *
 * The strip rather than four more bars, because the question the card answers is
 * "what is this list made of" and the answer is a share of a whole. Four separate
 * bars would make the same 122-versus-108 comparison four times and hide that
 * together they are one number.
 *
 * The chips scroll horizontally instead of wrapping. A status label is one or two
 * words; wrapping would push the strip down by a whole line on one account and
 * not on the next, so the same card would be a different height for every user.
 */
@Composable
fun StatusDistributionCard(
    distribution: StatusDistribution,
    modifier: Modifier = Modifier
) {
    ChartCard(
        title = "Status Distribution",
        icon = AppVectorIcons.StatStatus,
        modifier = modifier,
        accentSlot = 2
    ) {
        if (distribution.isEmpty) {
            EmptyChartNote("No list statuses to show")
            return@ChartCard
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            distribution.segments.forEach { SegmentChip(segment = it) }
        }

        Spacer(modifier = Modifier.height(14.dp))

        SegmentStrip(segments = distribution.segments)

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Total entries: ${distribution.total}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SegmentChip(
    segment: SegmentTally,
    modifier: Modifier = Modifier
) {
    val color = chartSlotColor(segment.slot)
    Text(
        text = "${segment.count} ${segment.label}",
        style = MaterialTheme.typography.labelLarge,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(ExpressiveShapes.pill)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("status_segment_chip")
    )
}

/**
 * One strip, one segment per status.
 *
 * Each segment's width is its share of the total, and every segment has a floor -
 * a status with one entry in three hundred is 0.3% of the strip, about a pixel on
 * a phone, and a zero-width segment is a segment that is not there. `weight`
 * rather than a fixed width, because a fixed width would make a 1% segment as
 * wide as a 40% one.
 */
@Composable
internal fun SegmentStrip(
    segments: List<SegmentTally>,
    modifier: Modifier = Modifier
) {
    val segmentColors = segments.map { chartSlotColor(it.slot) }
    // One description for the whole strip, the way the activity heatmap does it:
    // the colours are a picture of the shares, and a screen reader cannot see a
    // picture. The chips above already read individually; this is the summary the
    // strip itself is.
    val summary = segments.joinToString(", ") { "${it.count} ${it.label}" }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            .testTag("status_segment_strip")
            .semantics { contentDescription = "Distribution: $summary" }
    ) {
        val visibleSegments = segments.withIndex().filter { it.value.share > 0f }
        if (visibleSegments.isNotEmpty()) {
            val total = visibleSegments.sumOf { it.value.share.toDouble() }.toFloat()
                .coerceAtLeast(0.0001f)
            // Give every non-empty category a small visible width, then distribute
            // the remaining space proportionally. The strip always ends at its
            // exact width, even when many tiny categories are present.
            val floorWidth = minOf(
                size.width * MIN_SEGMENT_SHARE,
                size.width / visibleSegments.size
            )
            val proportionalWidth = (size.width - floorWidth * visibleSegments.size)
                .coerceAtLeast(0f)
            var currentX = 0f
            visibleSegments.forEach { (index, segment) ->
                val segWidth = floorWidth + proportionalWidth * (segment.share / total)
                drawRect(
                    color = segmentColors.getOrElse(index) { Color.Gray },
                    topLeft = Offset(currentX, 0f),
                    size = Size(segWidth, size.height)
                )
                currentX += segWidth
            }
        }
    }
}

private const val MIN_SEGMENT_SHARE = 0.01f

/**
 * A horizontal bar chart: a label, a bar, and a count.
 *
 * The bar's width is [BucketTally.share] - its fraction of the largest row in the
 * same chart - computed in the use case rather than here, so every chart on the
 * tab scales the same way and a bar chart of years is directly comparable to a
 * bar chart of episodes.
 *
 * Bars below [MIN_BAR_SHARE] get that floor for the same reason segments do: one
 * entry beside a hundred still has to be visible.
 */
@Composable
fun BarChartCard(
    title: String,
    icon: ImageVector,
    rows: List<BucketTally>,
    modifier: Modifier = Modifier,
    labelWidth: Dp = 56.dp,
    subtitle: String? = null,
    trailing: String? = null,
    barColor: Color? = null,
    accentSlot: Int = 0
) {
    ChartCard(
        title = title,
        icon = icon,
        modifier = modifier,
        trailing = trailing,
        accentSlot = accentSlot
    ) {
        if (rows.isEmpty()) {
            EmptyChartNote("Nothing recorded yet")
            return@ChartCard
        }

        rows.forEachIndexed { index, row ->
            // Keyed so filtering or reordering rows on a metric switch keeps
            // each bar's spring state with its own row.
            key(row.label) {
                BarRow(
                    row = row,
                    labelWidth = labelWidth,
                    color = barColor ?: chartSlotColor(index)
                )
            }
        }

        if (subtitle != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One row of a bar chart. Shared with the score chart, which is the same row with
 * a different colour per row.
 */
@Composable
internal fun BarRow(
    row: BucketTally,
    labelWidth: Dp,
    color: Color,
    modifier: Modifier = Modifier
) {
    // The value only paints the bar. Keeping the State object and reading it in
    // drawBehind avoids recomposing the whole chart row on every spring frame.
    // Settle, not Fast: the bar's length is the row's share, so an overshoot
    // briefly claims a larger share than the data has.
    val width = animateFloatAsState(
        targetValue = row.share.coerceIn(MIN_BAR_SHARE, 1f),
        animationSpec = ExpressiveMotion.SettleSpatial,
        label = "bar_${row.label}"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .testTag("bar_row")
            // One stop and one sentence. The label and the count are two `Text`s
            // with a picture between them, so a screen reader used to announce
            // "2024" and "40" as unrelated numbers; the bar itself has no text at
            // all. Clearing and setting the row is the same rule the heatmap and
            // the status strip follow.
            .clearAndSetSemantics { contentDescription = "${row.label}: ${row.count}" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = row.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(labelWidth)
        )
        Spacer(modifier = Modifier.width(10.dp))
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(ExpressiveShapes.pill)
                .background(trackColor)
                .drawBehind {
                    val barWidth = size.width * width.value
                    if (barWidth > 0f) {
                        drawRoundRect(
                            color = color,
                            size = Size(barWidth, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                        )
                    }
                }
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = row.count.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 42.dp)
        )
    }
}

private const val MIN_BAR_SHARE = 0.02f

@Composable
internal fun EmptyChartNote(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("chart_empty_note")
    )
}
