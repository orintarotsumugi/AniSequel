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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.discovery.DiscoveryFact
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface

/**
 * The card both the deck and the random picker draw.
 *
 * One composable for both surfaces on purpose: a picker card that dropped the
 * studio row or the synopsis would be a second, quieter feature, and a reader
 * comparing the two would think the data had failed to load. Only the trailing
 * "open details" affordance and the surrounding controls differ.
 *
 * The synopsis is always visible but bounded. A Planning synopsis is frequently
 * several paragraphs; letting it size the card made the stack jump and pushed the
 * deck's action buttons off a small screen. Three lines say what the title is,
 * while the whole card stays one tap target for the shared info page: an in-card
 * "More" used to sit inside the same click target and made a tap mean two things.
 */
@Composable
fun DiscoveryCard(
    media: DiscoveryMedia,
    facts: List<DiscoveryFact>,
    /** Null makes the card a non-interactive preview, as the exit overlay needs. */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    testTag: String = "next_up_card"
) {
    val score = media.averageScore
    val interaction = if (onClick != null) {
        Modifier
            .clickable(onClickLabel = "Open full info", onClick = onClick)
            // The card is one control, not a pile of loose text nodes: the
            // title, description and footer are announced together, and there
            // is no nested click target for TalkBack to get lost in.
            .semantics(mergeDescendants = true) {}
    } else {
        // The swiped-away copy is decoration over state that already moved on.
        // It used to stay in the semantics tree as a button with an empty click.
        Modifier.clearAndSetSemantics {}
    }

    NovaSurface(
        modifier = modifier
            .testTag(testTag)
            .then(interaction),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeIncreasedCorner)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                NextUpCover(
                    media = media,
                    modifier = Modifier.fillMaxSize(),
                    corner = ExpressiveShapes.NoneCorner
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
                // The top chips sit on whatever the cover happens to be, so they
                // get their own short scrim rather than relying on the poster.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(
                        start = 14.dp,
                        top = 14.dp,
                        end = if (score != null) 78.dp else 14.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NextUpTypeChip(media.type)
                    media.format?.let { format ->
                        Surface(
                            shape = ExpressiveShapes.pill,
                            color = Color.Black.copy(alpha = 0.46f),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = media.node.formatLabelForCard(media.type),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                score?.let { value ->
                    Surface(
                        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "$value%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = "SCORE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 17.dp, end = 17.dp, top = 14.dp, bottom = 13.dp)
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
                        text = facts.take(4).joinToString("  ·  ") { it.value },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(11.dp))
                Surface(
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.66f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(13.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "ABOUT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = media.synopsis?.takeIf { it.isNotBlank() }
                                ?: "No synopsis on AniList yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (media.type == DiscoveryMediaType.ANIME) {
                            "PLANNING · ANIME"
                        } else {
                            "PLANNING · MANGA"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Full info",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = AppVectorIcons.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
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
