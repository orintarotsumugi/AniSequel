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
 * The Continue Watching cards, one per [ContinueRailStyle].
 *
 * Split out of `NovaHomePieces.kt` because that file holds the whole Home
 * vocabulary and adding the card layouts there passed the size ceiling. The
 * rail itself stays beside the other pieces so its `.animateItem` placement
 * animation is still where the transition audit looks for it; only the cards
 * moved here.
 *
 * Every layout draws the same entry data - cover, episode label, title, count,
 * remaining line and progress fraction - and differs in where those lines sit.
 * Because the Settings preview mounts [NovaContinueCard] directly, a change to
 * one of these layouts cannot leave the preview promising a card Home never
 * draws.
 */
@Composable
internal fun NovaContinueCard(
    entry: MediaListEntryItem,
    style: ContinueRailStyle,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Whether the card reacts to taps. Home leaves this on; Settings turns it
     * off for its preview so the real drawing can be mounted without a click
     * that goes nowhere, a spring under a thumb, or a second copy of the Home
     * card's test tag while both screens are composed.
     */
    interactive: Boolean = true
) {
    val media = entry.media
    val progress = remember(entry) { continueProgressFor(entry) }
    val interactionSource = remember { MutableInteractionSource() }
    // Hex parsed once per card, not once per recomposition of the rail.
    val coverTint = remember(media.coverImage?.color) {
        media.coverImage?.color.toCoverColorOrNull()
    }
    val posterUrl = cardPosterUrl(media)
    val cardWidth = when (style) {
        ContinueRailStyle.POSTER, ContinueRailStyle.INSIDE, ContinueRailStyle.GLASS -> 132.dp
        ContinueRailStyle.WAVE -> 236.dp
        ContinueRailStyle.CINEMA -> 248.dp
        ContinueRailStyle.SPLIT -> 252.dp
    }

    val interactionModifier = if (interactive) {
        Modifier
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${media.displayName}",
                onClick = onOpen
            )
            .testTag("nova_continue_card_${media.namespaceKey}")
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .width(cardWidth)
            .then(interactionModifier)
    ) {
        when (style) {
            ContinueRailStyle.POSTER -> PosterContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
            ContinueRailStyle.INSIDE -> InsideContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
            ContinueRailStyle.WAVE -> WaveContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
            ContinueRailStyle.CINEMA -> CinemaContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
            ContinueRailStyle.GLASS -> GlassContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
            ContinueRailStyle.SPLIT -> SplitContinueCard(
                entry = entry,
                progress = progress,
                posterUrl = posterUrl,
                coverTint = coverTint,
                interactive = interactive
            )
        }
    }
}

/** The shipped layout: portrait cover with the caption, bar and count beneath it. */
@Composable
private fun PosterContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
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
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    interactive = interactive
                )
            )
    ) {
        ContinueArtwork(
            title = media.displayName,
            tint = coverTint,
            posterUrl = posterUrl
        )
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
    ContinueCountRow(
        progress = progress,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    )
}

/**
 * The inset-overlay layout: everything lives inside the poster.
 *
 * The episode label, title, count, remaining line and thin progress bar sit on
 * one bottom-aligned column over a dark gradient, so the artwork fills the
 * whole card and no caption hangs below it. The top capsule is gone on purpose:
 * one episode label is enough, and the gradient gives it a bed without a second
 * scrim competing with the artwork.
 */
@Composable
private fun InsideContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.70f)
            .shadow(2.dp, RoundedCornerShape(ExpressiveShapes.LargeCorner), clip = false)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
            )
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    interactive = interactive
                )
            )
    ) {
        ContinueArtwork(
            title = media.displayName,
            tint = coverTint,
            posterUrl = posterUrl
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Black.copy(alpha = 0.08f),
                        0.70f to Color.Black.copy(alpha = 0.52f),
                        1f to Color.Black.copy(alpha = 0.90f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        ) {
            progress.label?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = media.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (progress.countLabel != null || progress.remainingLabel != null) {
                Spacer(modifier = Modifier.height(3.dp))
                ContinueCountRow(
                    progress = progress,
                    onDark = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            ContinueProgressBar(fraction = progress.fraction, onDark = true)
        }
    }
}

/**
 * A wide card with the details beneath the still and the Material 3 wavy line
 * as the progress bar.
 *
 * The wavy indicator is the expressive counterpart of [PosterContinueCard]'s
 * flat track; it is determinate, so it shows the watched share instead of
 * running an endless loading wave. The artwork keeps the 16:9 still proportion
 * so a wide rail reads as a different card shape, not a stretched poster.
 */
@Composable
private fun WaveContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .shadow(2.dp, RoundedCornerShape(ExpressiveShapes.LargeCorner), clip = false)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
            )
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    interactive = interactive
                )
            )
    ) {
        ContinueArtwork(
            title = media.displayName,
            tint = coverTint,
            posterUrl = posterUrl
        )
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
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 2.dp)
    )
    Spacer(modifier = Modifier.height(5.dp))
    ContinueCountRow(
        progress = progress,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    )
    Spacer(modifier = Modifier.height(5.dp))
    ContinueWavyBar(
        fraction = progress.fraction,
        onDark = false,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    )
}

/**
 * Wide artwork with the episode, title, count and wavy line over the bottom.
 *
 * The cinematic counterpart of [InsideContinueCard]: the same overlay grammar,
 * on a wider still and with the wavy progress bar so the two wide styles carry
 * the expressive indicator.
 */
@Composable
private fun CinemaContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .shadow(2.dp, RoundedCornerShape(ExpressiveShapes.LargeCorner), clip = false)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
            )
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                    interactive = interactive
                )
            )
    ) {
        ContinueArtwork(
            title = media.displayName,
            tint = coverTint,
            posterUrl = posterUrl
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.44f to Color.Black.copy(alpha = 0.08f),
                        0.72f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.90f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
        ) {
            progress.label?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = media.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (progress.countLabel != null || progress.remainingLabel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                ContinueCountRow(
                    progress = progress,
                    onDark = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            ContinueWavyBar(
                fraction = progress.fraction,
                onDark = true,
                barHeight = 10.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * A portrait cover with a frosted glass panel floating over its lower edge.
 *
 * The panel is a translucent surfaceContainerHigh sheet with an outline hairline,
 * so the artwork stays visible through the bottom third instead of being cut off
 * by an opaque caption. Everything - episode label, title, count and the flat
 * progress track - lives inside that one panel; there is no top capsule or
 * separate caption below the cover.
 */
@Composable
private fun GlassContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
    val cardShape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    val panelShape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.70f)
            .shadow(2.dp, cardShape, clip = false)
            .clip(cardShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = cardShape
            )
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = cardShape,
                    interactive = interactive
                )
            )
    ) {
        ContinueArtwork(
            title = media.displayName,
            tint = coverTint,
            posterUrl = posterUrl
        )
        // The frosted panel sits on bright artwork; a soft bottom scrim keeps
        // its hairline and text readable without darkening the whole cover.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.38f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(8.dp)
                .shadow(3.dp, panelShape, clip = false)
                .clip(panelShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = panelShape
                )
                .padding(horizontal = 8.dp, vertical = 7.dp)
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
                text = media.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                minLines = 2,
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
    }
}

/**
 * A horizontal card: the cover on the left, the details beside it on the right.
 *
 * Unlike the wide styles, the text never sits over the artwork, so the cover can
 * stay a narrow portrait strip while the details column gets the full card
 * surface for its label, title, count and flat progress line.
 */
@Composable
private fun SplitContinueCard(
    entry: MediaListEntryItem,
    progress: ContinueProgress,
    posterUrl: String?,
    coverTint: Color?,
    interactive: Boolean
) {
    val media = entry.media
    val cardShape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    val cardSurface = MaterialTheme.colorScheme.surfaceContainerLow
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .shadow(2.dp, cardShape, clip = false)
            .clip(cardShape)
            .background(cardSurface)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = cardShape
            )
            .then(
                continuePressOrigin(
                    url = posterUrl,
                    shape = cardShape,
                    interactive = interactive
                )
            )
    ) {
        Box(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight()
        ) {
            ContinueArtwork(
                title = media.displayName,
                tint = coverTint,
                posterUrl = posterUrl
            )
            // Fade the cover's right edge into the card surface so the artwork
            // meets the details column without a hard vertical cut.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(18.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                cardSurface.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            coverTint?.copy(alpha = 0.08f) ?: Color.Transparent,
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center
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
                text = media.displayName,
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
    }
}

/**
 * The Material 3 Expressive wavy progress line for the two wide cards.
 *
 * Determinate by construction: the lambda returns the watched share, so the
 * indicator draws a wave up to that point and never runs the indeterminate
 * travelling loop. A missing fraction passes zero, matching the empty track
 * [ContinueProgressBar] draws when AniList has no total yet. Colour is chosen
 * for the surface: scheme primary on the page, white over artwork.
 */
@Composable
internal fun ContinueWavyBar(
    fraction: Float?,
    onDark: Boolean,
    modifier: Modifier = Modifier,
    barHeight: Dp = 12.dp
) {
    val value = fraction?.coerceIn(0f, 1f) ?: 0f
    val color = if (onDark) Color.White else MaterialTheme.colorScheme.primary
    val track = if (onDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    }
    WavyProgressBar(
        progress = { value },
        modifier = modifier
            .height(barHeight)
            .then(
                if (fraction != null) {
                    Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    }
                } else {
                    Modifier
                }
            ),
        color = color,
        trackColor = track
    )
}
