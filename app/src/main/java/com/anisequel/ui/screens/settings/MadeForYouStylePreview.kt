package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.formatLabel
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * A miniature of the shelf each [MadeForYouStyle] draws, at the real shapes'
 * proportions. No item is interactive: this is the shape the reader is choosing.
 *
 * The real rail (`MadeForYouCards`) is a horizontal LazyRow: COMPACT posters are
 * 96×136 with a match badge, a two‑line title and a meta line; MINI posters are
 * 72×102 with the badge and title only; ROWS cards are wide 208×84 cards with a
 * 54×72 poster. The first drawing of this preview got all three wrong — squat
 * near‑square covers, and ROWS as stacked full‑width strips, a page Home never
 * produces — so the minis below keep each card's aspect and contents (cover,
 * badge slot, title lines, meta presence) and let the frame clip the rail the
 * way the real one clips at the screen edge.
 *
 * The badge pill shows the entry's community score. A preview entry carries no
 * match percentage to show, and the pill's job here is the badge slot's shape
 * and tone; the number in it is a real field of the drawn cover, never invented.
 */
@Composable
internal fun MadeForYouStylePreview(
    style: MadeForYouStyle,
    entries: List<MediaListEntryItem> = emptyList()
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Preview \u00b7 ${style.displayName}" +
                if (previewIsSample(entries)) " \u00b7 sample covers" else "",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (style == MadeForYouStyle.ROWS) 104.dp else 148.dp)
                // One step below the enclosing SectionCard's extraLarge corners,
                // per the M3 guidance to vary radii when surfaces are nested.
                .clip(ExpressiveShapes.largeIncreased)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(12.dp)
                .testTag("made_for_you_style_preview")
        ) {
            when (style) {
                MadeForYouStyle.COMPACT -> CompactPreview(entries)
                MadeForYouStyle.ROWS -> RowsPreview(entries)
                MadeForYouStyle.MINI -> MiniPreview(entries)
            }
        }
    }
}

/** The badge slot every real card wears, filled with the entry's own score. */
@Composable
private fun MiniMatchBadge(entry: MediaListEntryItem?, modifier: Modifier = Modifier) {
    entry?.media?.averageScore?.takeIf { it > 0 }?.let { score ->
        Text(
            text = "$score%",
            style = miniCaptionStyle(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            modifier = modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

/** The meta line's shape (one quiet line under the title), from the entry itself. */
private fun madeForYouMeta(entry: MediaListEntryItem?): String? =
    listOfNotNull(
        entry?.media?.genres?.firstOrNull(),
        entry?.media?.formatLabel?.takeIf { it.isNotBlank() }
    ).joinToString(" \u00b7 ").takeIf { it.isNotBlank() }

@Composable
private fun CompactPreview(entries: List<MediaListEntryItem>) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // As many whole covers as the frame width holds at the real card's
        // proportions, like the rail excerpt this is. A fixed count of three
        // left half the frame empty on wide pages.
        val count = (maxWidth / 74.dp).toInt().coerceIn(3, 5)
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index ->
                val entry = previewEntry(entries, index)
                Column(modifier = Modifier.width(64.dp)) {
                    Box {
                        MiniCover(
                            entry = entry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(96f / 136f)
                        )
                        MiniMatchBadge(
                            entry = entry,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = previewTitle(entry),
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    madeForYouMeta(entry)?.let { meta ->
                        Text(
                            text = meta,
                            style = miniCaptionStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowsPreview(entries: List<MediaListEntryItem>) {
    // The rail excerpt, not a stack: wide cards side by side, the second one
    // clipped at the frame's edge the way the real LazyRow clips at the screen.
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(2) { index ->
            val entry = previewEntry(entries, index)
            Row(
                modifier = Modifier
                    // `requiredWidth`, not `width`: inside a Row a plain width
                    // is coerced to the space left, which squeezed the peek
                    // card into a sliver instead of clipping it at the frame
                    // edge the way the real rail clips at the screen.
                    .requiredWidth(232.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    MiniCover(
                        entry = entry,
                        modifier = Modifier
                            .width(40.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                    )
                    MiniMatchBadge(
                        entry = entry,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(2.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = previewTitle(entry),
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    madeForYouMeta(entry)?.let { meta ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = meta,
                            style = miniCaptionStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPreview(entries: List<MediaListEntryItem>) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val count = (maxWidth / 52.dp).toInt().coerceIn(4, 6)
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            repeat(count) { index ->
                val entry = previewEntry(entries, index)
                Column(modifier = Modifier.width(44.dp)) {
                    Box {
                        MiniCover(
                            entry = entry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(72f / 102f)
                        )
                        MiniMatchBadge(
                            entry = entry,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = previewTitle(entry),
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
