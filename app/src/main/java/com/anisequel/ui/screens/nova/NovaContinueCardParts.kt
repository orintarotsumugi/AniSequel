package com.anisequel.ui.screens.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.isManga
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.screens.profile.libraryProgressLabel

/**
 * The shared scaffolding every Continue card layout draws with: the press
 * origin, cover/placeholder stack, progress math and the flat, wavy and pill
 * indicators.
 *
 * Kept apart from the layout file so the five card layouts and their shared
 * primitives each have a single reason to change and stay under the file
 * ceiling.
 */

/**
 * The shared card frame every artwork layout draws: soft lift, rounded clip,
 * optional surface fill, hairline edge and press origin. The shadow is drawn
 * outside the clip so the rounded corners cast it rather than a square.
 */
@Composable
internal fun Modifier.continueCardFrame(
    shape: Shape,
    posterUrl: String?,
    interactive: Boolean,
    background: Color? = null
): Modifier {
    val edge = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    return this
        .shadow(2.dp, shape, clip = false)
        .clip(shape)
        .then(if (background != null) Modifier.background(background) else Modifier)
        .border(width = 1.dp, color = edge, shape = shape)
        .then(
            continuePressOrigin(
                url = posterUrl,
                shape = shape,
                interactive = interactive
            )
        )
}

/**
 * An artwork card: the shared frame, the cover and placeholder stack, and a
 * content slot for the overlays a particular layout puts over the cover.
 */
@Composable
internal fun ContinueArtworkCard(
    shape: Shape,
    title: String,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Box(
        modifier = modifier.continueCardFrame(
            shape = shape,
            posterUrl = posterUrl,
            interactive = interactive
        )
    ) {
        ContinueArtwork(
            title = title,
            tint = coverTint,
            posterUrl = posterUrl
        )
        content()
    }
}

/**
 * The short top scrim and episode capsule shared by the layouts that print the
 * title beneath the cover. The capsule stays the Library's primaryContainer tone.
 */
@Composable
internal fun BoxScope.ContinueTopScrim(label: String?, isManga: Boolean) {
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
    if (label != null) {
        ContinueProgressPill(
            label = label,
            isManga = isManga,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        )
    }
}

/**
 * The caption beneath a portrait or wide cover: reserved title height, count row
 * and the layout's own progress indicator.
 */
@Composable
internal fun ContinueCaptionBelow(
    title: String,
    progress: ContinueProgress,
    countTopSpacing: Dp,
    indicator: @Composable (Modifier) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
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
        Spacer(modifier = Modifier.height(countTopSpacing))
        ContinueCountRow(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        indicator(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

/**
 * The dark gradient that gives white overlay text a readable bed. The wide
 * cinematic still starts lower than the portrait poster because its shorter
 * aspect ratio leaves less room above the details.
 */
@Composable
internal fun BoxScope.ContinueBottomScrim(wide: Boolean) {
    val gradient = if (wide) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.20f to Color.Black.copy(alpha = 0.06f),
            0.46f to Color.Black.copy(alpha = 0.54f),
            0.72f to Color.Black.copy(alpha = 0.86f),
            1f to Color.Black.copy(alpha = 0.96f)
        )
    } else {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.30f to Color.Black.copy(alpha = 0.06f),
            0.52f to Color.Black.copy(alpha = 0.50f),
            0.76f to Color.Black.copy(alpha = 0.84f),
            1f to Color.Black.copy(alpha = 0.94f)
        )
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(gradient)
    )
}

/**
 * The details column of the split card, on the card surface rather than over
 * artwork: primary episode line, onSurface title, count row and flat progress.
 */
@Composable
internal fun ContinueSplitDetails(
    title: String,
    progress: ContinueProgress
) {
    progress.label?.let { label ->
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        minLines = 1,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    if (progress.countLabel != null || progress.remainingLabel != null) {
        Spacer(modifier = Modifier.height(3.dp))
        ContinueCountRow(
            progress = progress,
            modifier = Modifier.fillMaxWidth()
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    ContinueProgressBar(fraction = progress.fraction)
}

/**
 * Bottom-aligned overlay details shared by the poster and wide overlay cards:
 * episode line, title, count row and the layout's progress indicator.
 */
@Composable
internal fun BoxScope.ContinueOverlayDetails(
    title: String,
    progress: ContinueProgress,
    horizontalPadding: Dp,
    countTopSpacing: Dp,
    barTopSpacing: Dp,
    indicator: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, bottom = 10.dp)
    ) {
        progress.label?.let { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (progress.countLabel != null || progress.remainingLabel != null) {
            Spacer(modifier = Modifier.height(countTopSpacing))
            ContinueCountRow(
                progress = progress,
                onDark = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(barTopSpacing))
        indicator()
    }
}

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
    onDark: Boolean = false,
    modifier: Modifier = Modifier
) {
    val track = if (onDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }
    val fill = if (onDark) Color.White else MaterialTheme.colorScheme.primary
    val value = fraction?.coerceIn(0f, 1f) ?: 0f
    Box(
        modifier = modifier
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
