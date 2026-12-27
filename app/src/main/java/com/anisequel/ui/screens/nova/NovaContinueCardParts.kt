package com.anisequel.ui.screens.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.domain.ui.ContinueRailStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.screens.profile.libraryProgressLabel

/**
 * The shared scaffolding every Continue card layout draws with: the press
 * origin, cover/placeholder stack, progress math and the flat, wavy and pill
 * indicators.
 *
 * Kept apart from the layout file so the six card layouts and their shared
 * primitives each have a single reason to change and stay under the file
 * ceiling.
 */
/** Records a press origin only for a card that can actually open a viewer. */
internal fun continuePressOrigin(
    url: String?,
    shape: Shape,
    interactive: Boolean
): Modifier = if (interactive) {
    Modifier.detailCoverPressOrigin(url, shape)
} else {
    Modifier
}

/** The cover, placeholder and image shared by all card layouts. */
@Composable
internal fun BoxScope.ContinueArtwork(
    title: String,
    tint: Color?,
    posterUrl: String?
) {
    // `tint ?: Color.Transparent` was a hole on a cold start: the rail is the
    // first thing Home draws, its covers are a disk read (or a round trip) away,
    // and a title whose cover carries no dominant colour had nothing behind it at
    // all. The initials land on the first frame instead.
    PosterPlaceholder(
        title = title,
        tint = tint,
        modifier = Modifier.matchParentSize()
    )
    posterUrl?.let { url ->
        PosterImage(
            url = url,
            // The card text names the card; a description on the artwork too made
            // TalkBack read every title twice in the rail.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Count on the left, remaining/done on the right; shared by every card layout. */
@Composable
internal fun ContinueCountRow(
    progress: ContinueProgress,
    modifier: Modifier = Modifier,
    onDark: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = progress.countLabel.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = if (onDark) {
                Color.White.copy(alpha = 0.82f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
                color = if (onDark) Color.White else MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

/** What a Continue card prints under its cover: badge, count, fill fraction, what is left. */
internal data class ContinueProgress(
    val label: String?,
    val countLabel: String?,
    val fraction: Float?,
    val remainingLabel: String?
)

/**
 * The number behind one Continue card, derived once per entry.
 *
 * The label keeps the Library's wording (`Ep 12/24`, `Ch 142`, the completed
 * fallback, and the repeating percentage). The count line is the bare
 * watched/total pair so the capsule on the artwork and the line beside it do
 * not say the same sentence twice. The fraction and the "N left" line need both
 * a real total and a real progress count; when AniList has not announced a total
 * the track stays empty and no remaining count is invented.
 */
internal fun continueProgressFor(entry: MediaListEntryItem): ContinueProgress {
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
internal fun ContinueProgressBar(
    fraction: Float?,
    onDark: Boolean = false
) {
    val track = if (onDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }
    val fill = if (onDark) Color.White else MaterialTheme.colorScheme.primary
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
internal fun ContinueProgressPill(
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
