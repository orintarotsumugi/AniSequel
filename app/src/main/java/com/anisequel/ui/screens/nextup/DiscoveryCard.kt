package com.anisequel.ui.screens.nextup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.discovery.DiscoveryFact
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The card both the deck and the random picker draw.
 *
 * One composable for both surfaces on purpose: a picker card that dropped the
 * studio row or the synopsis would be a second, quieter feature, and a reader
 * comparing the two would think the data had failed to load. Only the trailing
 * "open details" affordance and the surrounding controls differ.
 *
 * The synopsis starts collapsed. A Planning synopsis is frequently several
 * paragraphs; letting it size the card makes the stack jump and pushes the deck's
 * action buttons off a small screen. "More" expands in place to a bounded number
 * of lines, and the info page remains the place to read all of it.
 */
@Composable
fun DiscoveryCard(
    media: DiscoveryMedia,
    facts: List<DiscoveryFact>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "next_up_card"
) {
    NovaSurface(
        modifier = modifier
            .testTag(testTag)
            .clickable(onClickLabel = "Open details", onClick = onClick),
        shape = RoundedCornerShape(30.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                NextUpCover(
                    media = media,
                    modifier = Modifier.fillMaxSize(),
                    corner = 0.dp
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.12f),
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NextUpTypeChip(media.type)
                    media.format?.let { format ->
                        Surface(
                            shape = ExpressiveShapes.pill,
                            color = Color.Black.copy(alpha = 0.46f)
                        ) {
                            Text(
                                text = media.node.formatLabelForCard(media.type),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                media.averageScore?.let { score ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "$score%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp)
            ) {
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (facts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = facts.take(4).joinToString(" · ") { it.value },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val synopsis = media.synopsis
                if (!synopsis.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = synopsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) 9 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (expanded) "Less" else "More",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(ExpressiveShapes.pill)
                            .clickable(onClick = onToggleExpanded)
                            .padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (media.type == DiscoveryMediaType.ANIME) {
                            "Planning · anime"
                        } else {
                            "Planning · manga"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = AppVectorIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * The format word on the poster's corner.
 *
 * A one-line helper rather than the full adapter facts because the card's top
 * chip has no room for the "Format" label; the value is the whole text.
 */
private fun com.anisequel.data.model.MediaNode.formatLabelForCard(
    type: DiscoveryMediaType
): String = com.anisequel.data.model.formatLabelOf(format, isManga = type == DiscoveryMediaType.MANGA)
