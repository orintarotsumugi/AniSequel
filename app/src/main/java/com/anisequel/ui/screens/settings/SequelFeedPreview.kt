package com.anisequel.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.statusLabel
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import java.util.Locale
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The shapes the new Home's sequel list can take, drawn from the reader's own covers.
 *
 * Shares [MiniCover] with the layout previews, and the sample titles fall back to
 * the same place: a reader choosing between "Rows" and "Cards" is choosing how
 * much of a poster they get, which is exactly the thing a label cannot tell them.
 *
 * ## What the minis draw, and what they refuse to invent
 *
 * Every real style (`NovaSequelRow`, `NovaSequelCard`, the banner/ticket/print/
 * deck/film/spotlight/shelf cards) speaks the same vocabulary: an eyebrow label,
 * the title, a format · episodes · score line, the shared quick‑add control and a
 * hide cross. These minis draw that vocabulary at diagram size — including the
 * quick‑add's resting face ([MiniSequelAction]) — because the old minis drew
 * invented “Watch sequel” / “Later” buttons and invented meta (“84%”, “24 eps”)
 * that appear nowhere on Home. The real control is 44dp tall with a live hold
 * gesture; a diagram that mounted it verbatim would spend a fifth of the frame
 * on one button's chrome, so the mini draws its resting face (primary fill,
 * bookmark, “Add to Planning”) and leaves the gesture itself to the Quick add
 * preview, which mounts the real one.
 *
 * The eyebrow cannot be the real card's relation label — a preview entry is one
 * of the reader's own titles, not a sequel to anything — so it reads the entry's
 * own airing status instead, and disappears when the entry records none. The
 * meta line likewise reads only fields the entry carries.
 */
@Composable
internal fun SequelStylePreview(
    style: HomeSequelStyle,
    entries: List<MediaListEntryItem>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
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
                // Taller than the 160dp diagram it replaces: at 160 a row could hold
                // a name and a chip but not the second line that says what the row is
                // *for*, and the card mode could not show its caption and its action
                // button at all. 232dp is one real sequel card's height, so what the
                // reader picks here is what they scroll past on Home.
                .height(232.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(10.dp)
                .testTag("home_sequel_style_preview")
        ) {
            Crossfade(
                targetState = style,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "home_sequel_style_preview_mode"
            ) { current ->
                when (current) {
                    HomeSequelStyle.ROWS -> Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MiniSequelRow(
                            entry = previewEntry(entries, 0),
                            modifier = Modifier.weight(1f)
                        )
                        MiniSequelRow(
                            entry = previewEntry(entries, 1),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HomeSequelStyle.CARDS -> MiniSequelCard(entry = previewEntry(entries, 0))
                    HomeSequelStyle.BANNER -> MiniSequelBanner(entry = previewEntry(entries, 0))
                    HomeSequelStyle.SPOTLIGHT -> MiniSequelSpotlight(
                        entry = previewEntry(entries, 0)
                    )

                    HomeSequelStyle.SHELF -> MiniSequelShelf(entry = previewEntry(entries, 0))
                    HomeSequelStyle.TICKET -> TicketStylePreview(entry = previewEntry(entries, 0))
                    HomeSequelStyle.POLAROID -> PolaroidStylePreview(entry = previewEntry(entries, 0))
                    HomeSequelStyle.DECK -> DeckStylePreview(entry = previewEntry(entries, 0))
                    HomeSequelStyle.FILMSTRIP -> FilmstripStylePreview(entry = previewEntry(entries, 0))
                }
            }
        }
    }
}

/**
 * The eyebrow line an overlay style carries over its artwork: the entry's own
 * airing status, uppercased the way the real cards uppercase theirs. Null when
 * the entry records no status (the samples), so the slot is omitted rather
 * than filled with a word nobody can source.
 */
internal fun sequelPreviewEyebrow(entry: MediaListEntryItem?): String? =
    entry?.media?.status?.let { entry.media.statusLabel.uppercase(Locale.ROOT) }

/**
 * The meta line under a sequel title: format, episode count and community
 * score, every part read off the entry — the same three facts the real cards
 * join. Null when the entry carries none of them.
 */
internal fun sequelPreviewMeta(entry: MediaListEntryItem?): String? {
    val media = entry?.media ?: return null
    return listOfNotNull(
        media.formatLabel.takeIf { it.isNotBlank() },
        media.episodes?.takeIf { it > 0 }?.let { count ->
            if (count == 1) "1 episode" else "$count episodes"
        },
        media.averageScore?.takeIf { it > 0 }?.let { "$it%" }
    ).joinToString(" \u00b7 ").takeIf { it.isNotBlank() }
}

/**
 * The quick‑add button's resting face at diagram size: primary fill, bookmark,
 * “Add to Planning” — the exact face `QuickAddButtonFace` draws at rest. The
 * real control's hold/swipe/confirm behaviour is previewed live on the Quick
 * add page; drawing it here at 44dp would distort every mini it sits in.
 */
@Composable
internal fun MiniSequelAction(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppVectorIcons.BookmarkAdd,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(10.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Add to Planning",
            style = miniCaptionStyle(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

/** The hide cross every real style carries, at the size a mini can read. */
@Composable
internal fun MiniSequelHide(onArt: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(if (onArt) 20.dp else 14.dp)
            .clip(CircleShape)
            .background(if (onArt) Color.Black.copy(alpha = 0.38f) else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppVectorIcons.Close,
            contentDescription = null,
            tint = if (onArt) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(if (onArt) 11.dp else 12.dp)
        )
    }
}

/** Cards: wide artwork on top, then the reading column — never a portrait poster. */
@Composable
private fun MiniSequelCard(entry: MediaListEntryItem?) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
        ) {
            MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
            sequelPreviewEyebrow(entry)?.let { eyebrow ->
                Text(
                    text = eyebrow,
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.94f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            MiniSequelHide(
                onArt = true,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = previewTitle(entry),
            style = miniBodyStyle(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        sequelPreviewMeta(entry)?.let { meta ->
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = meta,
                style = miniCaptionStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        MiniSequelAction(modifier = Modifier.fillMaxWidth())
    }
}

/** Banners: the reading column over the artwork, quick‑add included. */
@Composable
private fun MiniSequelBanner(entry: MediaListEntryItem?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {
        MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.72f)
                .padding(10.dp)
        ) {
            sequelPreviewEyebrow(entry)?.let { eyebrow ->
                Text(
                    text = eyebrow,
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
            }
            Text(
                text = previewTitle(entry),
                style = miniTitleStyle(),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            sequelPreviewMeta(entry)?.let { meta ->
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = meta,
                    style = miniCaptionStyle(),
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            MiniSequelAction(modifier = Modifier.fillMaxWidth())
        }
        MiniSequelHide(
            onArt = true,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
        )
    }
}

/** Spotlight: the still is the card, the action strip measured below it. */
@Composable
private fun MiniSequelSpotlight(entry: MediaListEntryItem?) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
        ) {
            MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.8f)
                    .padding(9.dp)
            ) {
                sequelPreviewEyebrow(entry)?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        maxLines = 1
                    )
                }
                Text(
                    text = previewTitle(entry),
                    style = miniBodyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MiniSequelAction(modifier = Modifier.weight(1f))
            MiniSequelHide(onArt = false)
        }
    }
}

/** Shelf: one horizontal card — poster left, reading column, hide at the end. */
@Composable
private fun MiniSequelShelf(entry: MediaListEntryItem?) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniCover(
                entry = entry,
                modifier = Modifier
                    .width(62.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
            )
            Column(modifier = Modifier.weight(1f)) {
                sequelPreviewEyebrow(entry)?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = previewTitle(entry),
                    style = miniBodyStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                sequelPreviewMeta(entry)?.let { meta ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = meta,
                        style = miniCaptionStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                MiniSequelAction(modifier = Modifier.fillMaxWidth())
            }
            MiniSequelHide(onArt = false)
        }
    }
}

@Composable
private fun MiniSequelRow(
    entry: MediaListEntryItem?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiniCover(
            entry = entry,
            modifier = Modifier
                .width(52.dp)
                .fillMaxHeight()
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                sequelPreviewEyebrow(entry)?.let { eyebrow ->
                    Text(
                        text = eyebrow,
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                } ?: Spacer(modifier = Modifier.weight(1f))
                MiniSequelHide(onArt = false)
            }
            Text(
                text = previewTitle(entry),
                style = miniBodyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            sequelPreviewMeta(entry)?.let { meta ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = miniCaptionStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            MiniSequelAction(modifier = Modifier.fillMaxWidth())
        }
    }
}
