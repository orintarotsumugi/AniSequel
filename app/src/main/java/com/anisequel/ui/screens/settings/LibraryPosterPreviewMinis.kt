package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.card.CardScorePlacement
import com.anisequel.domain.card.CardTitlePlacement
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.card.metaCornerFor
import com.anisequel.domain.card.scoreCornerOf
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.ListOwner
import com.anisequel.ui.components.cards.libraryRating
import com.anisequel.ui.components.cards.toAlignment
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The shape a card's artwork takes: the reader's corner radius, in one place.
 *
 * The previews used to clip every mini cover to ExtraSmallCorner regardless of the
 * card design, so dragging the corner slider moved the real grid while the page
 * promising to show it stayed square.
 */
internal fun libraryCoverShape(design: CardDesign): Shape =
    RoundedCornerShape(design.cornerRadius.dp)

/**
 * A miniature of [com.anisequel.ui.components.cards.MediaPosterCell]'s artwork box.
 *
 * Mirrors the real cell's overlay order and placement: an overlaid title sits on
 * the foot of the cover, a poster score badge takes [scoreCornerOf], and the
 * progress pill takes [metaCornerFor] - so a style that parks the rating top-start
 * moves the pill in the preview exactly as it does in the Library.
 */
@Composable
internal fun MiniPosterCover(
    entry: MediaListEntryItem?,
    design: CardDesign,
    style: MediaCardStyle,
    titleVisible: Boolean,
    modifier: Modifier = Modifier,
    coverModifier: Modifier = Modifier,
    progressPadding: Dp = 3.dp
) {
    val shownTitle = titleVisible && design.showTitles
    val titleOverlaid = shownTitle && style.titlePlacement == CardTitlePlacement.OVERLAY_BOTTOM
    Box(modifier = modifier) {
        MiniCover(
            entry = entry,
            shape = libraryCoverShape(design),
            modifier = coverModifier
        )
        if (titleOverlaid) {
            Text(
                text = previewTitle(entry),
                style = miniCaptionStyle(),
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        if (design.showScores && entry != null) {
            scoreCornerOf(style)?.let { corner ->
                MiniScoreBadge(
                    entry = entry,
                    modifier = Modifier
                        .align(corner.toAlignment())
                        .padding(progressPadding)
                )
            }
        }
        previewProgressLabel(entry)?.let { label ->
            MiniProgressPill(
                label = label,
                modifier = Modifier
                    .align(metaCornerFor(style).toAlignment())
                    .padding(progressPadding)
            )
        }
    }
}

/**
 * A miniature of `MediaPosterCell`'s body caption.
 *
 * The body title, score and meta line follow the style's placement switches so the
 * preview cannot show a title under a Cover-only card or a second score beside a
 * poster badge.
 */
@Composable
internal fun MiniPosterCaption(
    entry: MediaListEntryItem?,
    design: CardDesign,
    style: MediaCardStyle,
    titleVisible: Boolean,
    large: Boolean = false,
    showMeta: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shownTitle = titleVisible && design.showTitles
    val titleOverlaid = shownTitle && style.titlePlacement == CardTitlePlacement.OVERLAY_BOTTOM
    val titleHidden = !shownTitle || style.titlePlacement == CardTitlePlacement.HIDDEN
    val scoreCorner = if (design.showScores) scoreCornerOf(style) else null
    Column(modifier = modifier) {
        if (!titleOverlaid && !titleHidden) {
            MiniCaptionTitle(entry = entry, large = large)
        }
        if (design.showScores && scoreCorner == null && !titleHidden) {
            MiniCaptionScore(entry = entry, style = style)
        }
        if (showMeta && design.printsText && large &&
            style.titlePlacement != CardTitlePlacement.HIDDEN
        ) {
            MiniCaptionMeta(entry = entry)
        }
    }
}

@Composable
private fun MiniCaptionTitle(entry: MediaListEntryItem?, large: Boolean) {
    Spacer(Modifier.height(3.dp))
    Text(
        text = previewTitle(entry),
        style = miniCaptionStyle(),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = if (large) 2 else 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun MiniCaptionScore(entry: MediaListEntryItem?, style: MediaCardStyle) {
    val rating = entry?.let { libraryRating(it, ListOwner.MINE) } ?: return
    val banner = style.scorePlacement == CardScorePlacement.BANNER_BELOW_TITLE
    val bannerShape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
    Spacer(Modifier.height(1.dp))
    val scoreColor = if (banner) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (banner) {
            Modifier
                .fillMaxWidth()
                .clip(bannerShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 3.dp, vertical = 1.dp)
        } else {
            Modifier
        }
    ) {
        Icon(
            imageVector = AppVectorIcons.Star,
            contentDescription = null,
            tint = scoreColor,
            modifier = Modifier.size(10.dp)
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = rating.label,
            style = miniCaptionStyle(),
            fontWeight = FontWeight.Bold,
            color = scoreColor,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniCaptionMeta(entry: MediaListEntryItem?) {
    Text(
        text = previewEntryMeta(entry) ?: "",
        style = miniCaptionStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

/** The rating as a tiny corner capsule on a preview cover. */
@Composable
internal fun MiniScoreBadge(
    entry: MediaListEntryItem?,
    modifier: Modifier = Modifier
) {
    val rating = entry?.let { libraryRating(it, ListOwner.MINE) } ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Icon(
            imageVector = AppVectorIcons.Star,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(9.dp)
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = rating.label,
            style = miniCaptionStyle(),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}
