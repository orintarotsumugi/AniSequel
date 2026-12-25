package com.anisequel.ui.screens.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterColor
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.cards.QuickAddPlanningButton
import com.anisequel.ui.components.cards.SequelStatusChip
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.screens.profile.libraryProgressLabel

/**
 * The pieces the new Home is assembled from.
 *
 * Kept apart from [NovaHomeScreen] because they are also the vocabulary the
 * Other hub and the Settings preview draw with: a shelf, a poster rail, a
 * shortcut card and a compact sequel row. The screen file then reads as the order
 * of its sections, which is the part a reader actually changes.
 */

/**
 * A horizontal poster rail of the entries the viewer is currently on.
 *
 * Every card is a portrait cover with the `Ep 12/24` capsule on it, the title
 * under it, then a thin progress bar and a count line (watched/total on the left,
 * what is left on the right). The card is poster-forward like the rest of the
 * rails instead of the old boxed surface: no outer card competes with the cover.
 * A two-line title reserve, a fixed-width card and one bar/count block on every
 * entry keep all cards level even when a title wraps or the total is unknown.
 */
@Composable
fun NovaContinueRail(
    title: String,
    entries: List<MediaListEntryItem>,
    onOpen: (MediaListEntryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        com.anisequel.ui.components.nova.NovaSectionHeading(
            title = title,
            count = entries.size,
            // `NovaSectionHeading` adds its own 4dp inset; 16 + 4 lines the text up
            // with the 20dp card row instead of leaving it indented beside it.
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = entries,
                // Namespace-qualified so an anime and a manga sharing an id
                // cannot collide on the rail's key.
                key = { entry -> entry.media.namespaceKey },
                contentType = { "continue_card" }
            ) { entry ->
                NovaContinueCard(
                    entry = entry,
                    onOpen = { onOpen(entry) },
                    // Placement, so a refresh that reorders the rail by recency
                    // slides the cards instead of swapping them in a frame.
                    modifier = Modifier.animateItem(
                        placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                        fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                        fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                    )
                )
            }
        }
    }
}

@Composable
private fun NovaContinueCard(
    entry: MediaListEntryItem,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val media = entry.media
    val progress = remember(entry) { continueProgressFor(entry) }
    val interactionSource = remember { MutableInteractionSource() }
    // Hex parsed once per card, not once per recomposition of the rail.
    val coverTint = remember(media.coverImage?.color) {
        media.coverImage?.color.toCoverColorOrNull()
    }
    val posterUrl = cardPosterUrl(media)

    Column(
        modifier = modifier
            .width(132.dp)
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${media.displayName}",
                onClick = onOpen
            )
            .testTag("nova_continue_card_${media.namespaceKey}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                // A hairline and a soft lift keep the cover from dissolving into
                // the page on either palette, the same edge the Nova surfaces
                // carry. The shadow is drawn outside the clip so the rounded
                // corners cast it rather than a square.
                .shadow(2.dp, RoundedCornerShape(ExpressiveShapes.LargeCorner), clip = false)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
                )
                .detailCoverPressOrigin(posterUrl, RoundedCornerShape(ExpressiveShapes.LargeCorner))
        ) {
            // `coverTint ?: Color.Transparent` was a hole on a cold start: the rail is
            // the first thing Home draws, its covers are a disk read (or a round trip)
            // away, and a title whose cover carries no dominant colour had nothing
            // behind it at all. The initials land on the first frame instead.
            PosterPlaceholder(
                title = media.displayName,
                tint = coverTint,
                modifier = Modifier.matchParentSize()
            )
            posterUrl?.let { url ->
                PosterImage(
                    url = url,
                    // The caption below names the card; a description on the artwork
                    // too made TalkBack read every title twice in the rail.
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // A short top scrim gives the episode capsule a quiet bed over bright
            // artwork; the capsule itself stays the Library's primaryContainer tone.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent)
                        )
                    )
            )
            if (progress.label != null) {
                ContinueProgressPill(
                    label = progress.label,
                    isManga = media.isManga,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = media.displayName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            // Two lines are reserved on every card so a one-line title does not
            // sit shorter than the one beside it.
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        ContinueProgressBar(fraction = progress.fraction)
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = progress.countLabel.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            progress.remainingLabel?.let { remaining ->
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = remaining,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

/** What a Continue card prints under its cover: badge, count, fill fraction, what is left. */
private data class ContinueProgress(
    val label: String?,
    val countLabel: String?,
    val fraction: Float?,
    val remainingLabel: String?
)

/**
 * The number behind one Continue card, derived once per entry.
 *
 * The label keeps the Library's wording (`Ep 12/24`, `Ch 142`, the completed
 * fallback, and the repeating percentage). The count line below the cover is
 * the bare watched/total pair so the capsule on the artwork and the line under
 * it do not say the same sentence twice. The fraction and the "N left" line
 * need both a real total and a real progress count; when AniList has not
 * announced a total the track stays empty and no remaining count is invented.
 */
private fun continueProgressFor(entry: MediaListEntryItem): ContinueProgress {
    val media = entry.media
    val isManga = media.isManga
    val unitTotal = (if (isManga) media.chapters else media.episodes)?.takeIf { it > 0 }
    val finished = entry.status.equals("completed", ignoreCase = true)
    val watched = entry.progress ?: if (finished) unitTotal else null
    val label = libraryProgressLabel(entry)
    if (watched == null) {
        return ContinueProgress(
            label = label,
            countLabel = null,
            fraction = null,
            remainingLabel = null
        )
    }
    val clamped = unitTotal?.let { watched.coerceIn(0, it) }
    val countLabel = if (clamped != null) "$clamped/$unitTotal" else watched.toString()
    if (unitTotal == null || clamped == null) {
        return ContinueProgress(
            label = label,
            countLabel = countLabel,
            fraction = null,
            remainingLabel = null
        )
    }
    val remaining = unitTotal - clamped
    val repeating = entry.status.equals("repeating", ignoreCase = true)
    val remainingLabel = when {
        // A completed entry whose progress is behind its total is still finished;
        // "12 left" would tell the reader the opposite of what the status records.
        finished -> "Done"
        remaining > 0 -> "$remaining left"
        // A rewatch sits at its finished progress while the status still says
        // REPEATING. "Done" there would tell the reader the opposite of what
        // the entry records, so the count line says what is actually happening.
        repeating -> "Rewatching"
        else -> "Done"
    }
    return ContinueProgress(
        label = label,
        countLabel = countLabel,
        fraction = clamped.toFloat() / unitTotal.toFloat(),
        remainingLabel = remainingLabel
    )
}

/** The thin fill under a Continue card: watched share on a quiet track. */
@Composable
private fun ContinueProgressBar(fraction: Float?) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val fill = MaterialTheme.colorScheme.primary
    val value = fraction?.coerceIn(0f, 1f) ?: 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(ExpressiveShapes.pill)
            .background(track)
            .then(
                if (fraction != null) {
                    Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value)
                    .height(4.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(fill)
            )
        }
    }
}

/** The `Ep 12/24` capsule on a Continue card, matching the Library's badge tone. */
@Composable
private fun ContinueProgressPill(
    label: String,
    isManga: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = ExpressiveShapes.pill,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
        modifier = modifier.widthIn(max = 116.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isManga) AppVectorIcons.SourceBook else AppVectorIcons.Play,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * One missed sequel, as a compact row on the new Home.
 *
 * The planning control is the shared [QuickAddPlanningButton], which is how the
 * tick/cross confirmation reaches this layout without a second implementation -
 * and why the row and the card share one control.
 */
@Composable
fun NovaSequelRow(
    sequel: MissedSequel,
    onOpen: () -> Unit,
    onAddToPlanning: () -> Unit,
    onAddToWatching: () -> Unit,
    onHide: () -> Unit,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    // The hide button's own source, shared with its `bouncyPress`. Without it the
    // press fell back to a second pointer-input node that springs the icon on every
    // pointer-down - twice per gesture, and an extra coroutine per row of the feed.
    val hideSource = remember { MutableInteractionSource() }

    NovaSurface(
        modifier = modifier
            .fillMaxWidth()
            .bouncyPress(pressedScale = 0.985f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${sequel.sequelTitle}",
                onClick = onOpen
            )
            .testTag("nova_sequel_row_${sequel.sequelId}"),
        tonalElevation = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(62.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                    .detailCoverPressOrigin(sequel.sequelCoverUrl, RoundedCornerShape(ExpressiveShapes.SmallCorner))
            ) {
                PosterPlaceholder(
                    title = sequel.sequelTitle,
                    tint = sequel.sequelMedia.posterColor.toCoverColorOrNull(),
                    modifier = Modifier.matchParentSize()
                )
                sequel.sequelCoverUrl?.let { url ->
                    PosterImage(
                        url = url,
                        contentDescription = sequel.sequelTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sequel.relationLabel.uppercase(java.util.Locale.ROOT),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    sequel.sequelMedia.status
                        ?.takeIf { it.isNotBlank() }
                        ?.let { status ->
                            SequelStatusChip(
                                status = status,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                    IconButton(
                        onClick = onHide,
                        interactionSource = hideSource,
                        modifier = Modifier
                            .size(28.dp)
                            .bouncyPress(pressedScale = 0.88f, interactionSource = hideSource)
                            .testTag("nova_sequel_hide_${sequel.sequelId}")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Close,
                            contentDescription = "Not interested",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = sequel.sequelTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        sequel.format.takeIf { it.isNotBlank() },
                        sequel.episodes.takeIf { it.isNotBlank() && it != "-" },
                        sequel.score.takeIf { it.isNotBlank() }
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                QuickAddPlanningButton(
                    mediaId = sequel.sequelId,
                    isAddedToPlanning = sequel.isAddedToPlanning,
                    isAddedToWatching = sequel.isAddedToWatching,
                    isBusy = sequel.isSavingToList,
                    onAddToPlanning = onAddToPlanning,
                    onAddToWatching = onAddToWatching,
                    holdDurationSeconds = holdDurationSeconds,
                    swipeEnabled = swipeEnabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * One missed sequel as a poster card: the same row, with the artwork given the
 * room it needs to be recognised.
 *
 * The second of the two shapes [com.anisequel.domain.ui.HomeSequelStyle] offers.
 * Everything it draws is the row's own vocabulary - the relation label, the
 * title, the compact metadata line, the shared planning button and the hide
 * cross - so switching between them changes the picture and not the behaviour.
 * The cover is the only part that is genuinely new, and it is drawn from the
 * URL the row already had; no request is made for this layout either.
 */
@Composable
fun NovaSequelCard(
    sequel: MissedSequel,
    onOpen: () -> Unit,
    onAddToPlanning: () -> Unit,
    onAddToWatching: () -> Unit,
    onHide: () -> Unit,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    // Shared by the hide button and its press animation - see [NovaSequelRow].
    val hideSource = remember { MutableInteractionSource() }
    val coverTint = remember(sequel.sequelMedia.posterColor) {
        sequel.sequelMedia.posterColor.toCoverColorOrNull()
    }

    NovaSurface(
        modifier = modifier
            .fillMaxWidth()
            .bouncyPress(pressedScale = 0.985f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${sequel.sequelTitle}",
                onClick = onOpen
            )
            .testTag("nova_sequel_card_${sequel.sequelId}"),
        tonalElevation = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .detailCoverPressOrigin(sequel.sequelCoverUrl, RoundedCornerShape(ExpressiveShapes.LargeCorner))
            ) {
                PosterPlaceholder(
                    title = sequel.sequelTitle,
                    tint = coverTint,
                    modifier = Modifier.matchParentSize()
                )
                sequel.sequelCoverUrl?.let { url ->
                    PosterImage(
                        url = url,
                        contentDescription = sequel.sequelTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                SequelArtBadges(
                    sequel = sequel,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                        // The one label on the artwork, and the reason the card
                        // can say "this is a sequel to a show you finished"
                        // without a second column of text.
                        modifier = Modifier.testTag("nova_sequel_card_relation")
                    ) {
                        Text(
                            text = sequel.relationLabel.uppercase(java.util.Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = onHide,
                        interactionSource = hideSource,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                            )
                            .bouncyPress(pressedScale = 0.88f, interactionSource = hideSource)
                            .testTag("nova_sequel_card_hide_${sequel.sequelId}")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Close,
                            contentDescription = "Not interested",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
            ) {
                Text(
                    text = sequel.sequelTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = listOfNotNull(
                        sequel.format.takeIf { it.isNotBlank() },
                        sequel.episodes.takeIf { it.isNotBlank() && it != "-" },
                        sequel.score.takeIf { it.isNotBlank() }
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                QuickAddPlanningButton(
                    mediaId = sequel.sequelId,
                    isAddedToPlanning = sequel.isAddedToPlanning,
                    isAddedToWatching = sequel.isAddedToWatching,
                    isBusy = sequel.isSavingToList,
                    onAddToPlanning = onAddToPlanning,
                    onAddToWatching = onAddToWatching,
                    holdDurationSeconds = holdDurationSeconds,
                    swipeEnabled = swipeEnabled,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * The search field and the one filter control above a new-layout list.
 *
 * A field that is always there rather than a search icon that swaps the header:
 * typing is how a reader finds a half-remembered title, and hiding it behind a
 * tap made the page feel like it was saving space it had.
 */
@Composable
fun NovaSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search your list"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 0.dp)
                .testTag("nova_search_input"),
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            shape = ExpressiveShapes.pill,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            ),
            leadingIcon = {
                Icon(
                    imageVector = AppVectorIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = AppVectorIcons.Close,
                            contentDescription = "Clear search",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        )

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .size(48.dp)
                .bouncyPress(pressedScale = 0.9f)
                .testTag("nova_filter_button")
        ) {
            IconButton(onClick = onOpenFilter) {
                Icon(
                    imageVector = AppVectorIcons.Filter,
                    contentDescription = "Filter and sort",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** A quiet sentence where a list would be, with no fake cards around it. */
@Composable
fun NovaEmptyNote(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
