/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23 (Stats redesign): added the People cards (voice actors,
 * staff and studios) with avatar rows, animated share bars and person/studio
 * navigation. Built with AniSequel's Material 3 Expressive card, motion tokens
 * and vector icons; no upstream Compose code was copied.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.domain.usecase.PeopleTally
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * The Voice Actors, Staff and Studios cards.
 *
 * Each row shows the person or studio avatar (or a themed vector fallback),
 * their share of the largest row, and the selected metric. A row is only
 * tappable when the use case carried an id and the host supplied somewhere to
 * open - a row that looks tappable and does nothing is worse than one that does
 * not look tappable at all.
 */
@Composable
fun PeopleChartCard(
    title: String,
    icon: ImageVector,
    rows: List<PeopleTally>,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentSlot: Int = 0,
    onOpen: ((PeopleTally) -> Unit)? = null
) {
    ChartCard(
        title = title,
        icon = icon,
        modifier = modifier,
        trailing = rows.size.takeIf { it > 0 }?.toString(),
        accentSlot = accentSlot
    ) {
        if (rows.isEmpty()) {
            EmptyChartNote("Nothing recorded yet")
            return@ChartCard
        }

        rows.forEachIndexed { index, row ->
            // Keyed so a metric or media switch that reorders the rows moves
            // their bar animation and interaction state with the person
            // instead of leaving it on the old slot.
            key(row.id, row.label) {
                PeopleRow(
                    row = row,
                    fallbackIcon = fallbackIcon,
                    color = chartSlotColor(index),
                    accent = chartSlotColor(accentSlot),
                    onOpen = onOpen?.takeIf { row.id != null }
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

@Composable
private fun PeopleRow(
    row: PeopleTally,
    fallbackIcon: ImageVector,
    color: Color,
    accent: Color,
    onOpen: ((PeopleTally) -> Unit)?
) {
    // Draw-phase read like BarRow: the bar length follows the share without
    // recomposing the row on every spring frame, and Settle avoids overshoot
    // briefly claiming a larger share than the data has.
    val width = animateFloatAsState(
        targetValue = row.share.coerceIn(MIN_PEOPLE_BAR_SHARE, 1f),
        animationSpec = ExpressiveMotion.SettleSpatial,
        label = "people_bar_${row.label}"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val canOpen = onOpen != null
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(
                if (canOpen) {
                    Modifier.bouncyPress(
                        pressedScale = 0.97f,
                        interactionSource = interactionSource
                    )
                } else {
                    Modifier
                }
            )
            .clip(MaterialTheme.shapes.medium)
            // High, not Low: ChartCard is already surfaceContainerLow, so a
            // Low row background was invisible against its own card and the
            // tappable rows looked identical to plain ones.
            .background(
                if (canOpen) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
            )
            .clickable(
                enabled = canOpen,
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = if (canOpen) "Open ${row.label}" else null
            ) {
                onOpen?.invoke(row)
            }
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("bar_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(21.dp)
            )
            if (!row.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = row.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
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
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = row.value.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 42.dp)
        )
    }
}

// Matches BarRow's floor so a tiny row is still visible without inflating it
// to a sixteenth of the track.
private const val MIN_PEOPLE_BAR_SHARE = 0.02f
