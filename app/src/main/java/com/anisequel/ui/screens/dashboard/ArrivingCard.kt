package com.anisequel.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.ArrivingEntry
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.cards.SequelStatusChip
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.theme.AniSequelTheme

/**
 * Standard card for an airing or announced anime in "Currently arriving".
 *
 * Sits in the horizontal LazyRow when arriving section is in regular mode. It
 * wears the same rounded [NovaSurface] shell, portrait cover and title reserve as
 * the rest of Home's rails, with the status chip and countdown riding on the
 * artwork so the text block stays two clean lines and every card in the row is
 * the same height.
 */
@Composable
fun ArrivingCard(
    entry: ArrivingEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The clock the countdown pill is read against.
     *
     * Passed in rather than read here so every card in the row shares one
     * minute ticker. The section owns it; a per-card clock would let two pills
     * print different minutes for the same episode.
     */
    nowMillis: Long = System.currentTimeMillis()
) {
    val placeholderTint = entry.coverColor.toCoverColorOrNull()
    // Shared with the card's own clickable: without it `bouncyPress` installs a
    // second pointer loop that does not know a fling from a press, so a finger
    // resting on a card while the row scrolls left it squashed for the whole
    // gesture. See `Modifier.bouncyPress`.
    val interactionSource = remember { MutableInteractionSource() }
    // Resolved through the shared poster source, like the Schedule row and the
    // Continue rail, so this row honours the reader's poster choice too.
    val posterUrl = cardPosterUrl(
        mediaId = entry.mediaId,
        fallback = entry.coverUrl,
        title = entry.title,
        mediaType = entry.mediaType
    )
    val countdown = entry.nextAiringCountdown(nowMillis)

    NovaSurface(
        modifier = modifier
            .width(148.dp)
            .bouncyPress(pressedScale = 0.97f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${entry.title}",
                onClick = onClick
            )
            .testTag("arriving_card_${entry.mediaId}"),
        shape = RoundedCornerShape(18.dp),
        tonalElevation = true,
        // The group, not the card type: an airing card and an upcoming card keep
        // the same shape and cover; the airing tone is the one container colour
        // difference the row needs to show which half is already running.
        containerColor = if (entry.isAiring) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
        } else {
            null
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
            ) {
                PosterPlaceholder(
                    title = entry.title,
                    tint = placeholderTint,
                    modifier = Modifier.matchParentSize()
                )
                posterUrl?.let { url ->
                    PosterImage(
                        url = url,
                        // The title below names the card, so the artwork does not
                        // read the same name twice to TalkBack.
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                SequelStatusChip(
                    status = entry.status,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
                if (countdown != null) {
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    // Two lines reserved on every card, so a one-line title does not
                    // make its tile shorter than the one beside it.
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = arrivalMeta(entry),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The same list as [ArrivingCard] but without artwork, for lower data/battery consumption.
 *
 * Takes the same [ArrivingRow]s as the card layout, so the "separate groups"
 * choice reaches this mode too. Compact used to flatten the section, which made
 * the setting silently stop applying the moment the reader turned compact on.
 *
 * Each entry is still its own rounded surface row with the status chip and
 * schedule line, rather than flat rows split by rules, so compact changes the
 * artwork cost and not the visual language of the page.
 */
@Composable
fun CompactArrivingList(
    rows: List<ArrivingRow>,
    onEntryClick: (ArrivingEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("arriving_compact_list"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { row ->
            if (row.label != null) {
                ArrivingGroupLabel(
                    label = row.label,
                    airing = row.airing,
                    count = row.entries.size
                )
            }
            row.entries.forEach { entry ->
                CompactArrivingRow(
                    entry = entry,
                    onClick = { onEntryClick(entry) }
                )
            }
        }
    }
}

/** One artwork-free row: the title, its status chip and the schedule line. */
@Composable
private fun CompactArrivingRow(
    entry: ArrivingEntry,
    onClick: () -> Unit
) {
    val placeholderTint = entry.coverColor.toCoverColorOrNull()
    val interactionSource = remember { MutableInteractionSource() }
    NovaSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .bouncyPress(pressedScale = 0.985f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${entry.title}",
                onClick = onClick
            )
            .testTag("arriving_compact_row_${entry.mediaId}"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        placeholderTint ?: MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.Movie,
                    contentDescription = null,
                    // 0.55 of `onSurfaceVariant` is 2.2:1 on a light chip - under the
                    // 3:1 a glyph owes - so the fallback artwork for an arriving title
                    // was the least visible thing on the row.
                    tint = AniSequelTheme.emphasis.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SequelStatusChip(status = entry.status)
                    Text(
                        text = arrivalMeta(entry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Meta label on a card describing next episode or start schedule.
 */
fun arrivalMeta(entry: ArrivingEntry): String = when {
    entry.isAiring -> {
        val episode = entry.nextEpisodeNumber
        // Zero is AniList's "the length is not announced yet", not a length: an
        // unguarded total drew "Ep 4 / 0" and "Airing · 0 eps" for those shows.
        val total = entry.episodes?.takeIf { it > 0 }
        when {
            episode != null && total != null -> "Ep $episode / $total"
            episode != null -> "Ep $episode"
            total != null -> "Airing · $total ${if (total == 1) "ep" else "eps"}"
            else -> "Airing now"
        }
    }
    else -> entry.startLabel?.let { "Starts $it" } ?: "Start date TBA"
}
