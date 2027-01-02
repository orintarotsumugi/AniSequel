package com.anisequel.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.posterColor
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.ListOwner
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.cardCoverAspect
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.libraryRating
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.list.ListStatuses
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.detail.detailCoverPressOrigin
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.screens.profile.libraryProgressLabel

/**
 * The column arithmetic and row surfaces the Library, a profile's list and the
 * Settings previews share.
 *
 * A fixed three-column grid used to ignore the Interface page, so choosing "List"
 * or "Shelf" changed the preview and nothing on the page. Every surface now reads
 * [LibraryViewMode] through the same helpers, which is what makes the setting
 * mean one thing rather than several.
 */

/**
 * The columns a view mode asks for, narrowed until a compact cover is still readable.
 *
 * The mode's own count is the answer. It is deliberately not a starting point for the
 * card size to nudge: "Big cards" is two across and "Cover wall" three, and those are
 * the decisions the reader made on the Library page. Card size now shapes the cover's
 * proportions only - before 2.3.2 it added or removed a column, so picking Compact
 * under Big cards silently turned a two-up grid into three, which is the card design
 * overriding the view rather than the view choosing.
 *
 * Only the modes that deliberately cram covers - compact and shelf - are narrowed
 * further. A three-column poster grid at 96dp is already at the floor a cover can
 * show a face at; reducing it further would change the mode rather than make it fit.
 * The floor is the same 68dp the new Library documented.
 */
internal fun libraryColumns(
    mode: LibraryViewMode,
    width: Dp,
    horizontalPadding: Dp = 32.dp
): Int {
    var columns = mode.columns.coerceAtLeast(1)
    if (mode != LibraryViewMode.COMPACT && mode != LibraryViewMode.SHELF) {
        return columns
    }
    val usable = (width - horizontalPadding).coerceAtLeast(0.dp)
    // Down to one rather than stopping at three: on a narrow split-screen window
    // three covers are still unreadable, and the floor is the cover's own 68dp
    // minimum, not an arbitrary column count.
    while (columns > 1) {
        val gaps = 8.dp * (columns - 1).toFloat()
        val cell = (usable - gaps) / columns.toFloat()
        if (cell >= 68.dp) break
        columns -= 1
    }
    return columns
}

/** A completed entry with no explicit progress counts as fully watched. */
internal fun posterProgress(entry: MediaListEntryItem, total: Int?): Int? {
    val completed = entry.status.equals("COMPLETED", ignoreCase = true)
    return entry.progress ?: if (completed) total else null
}

/** The base width-over-height of a standard Library grid cell. */
internal const val POSTER_COVER_ASPECT = 0.68f

/** The base width-over-height of a Big cards cell, before the reader's size bias. */
internal const val LARGE_CARD_ASPECT = 0.74f

/**
 * The base aspect a poster cell hands to `MediaPosterCell`.
 *
 * `MediaPosterCell` multiplies this by the card design's cover bias, so the
 * landscape modes divide that bias back out to keep their own proportions - the
 * mode owns its arrangement, and a Mosaic banner is not stretched by the card size.
 * The same number is used by the grid, the skeleton and both previews so a wait or a
 * preview cannot reflow into a differently shaped card.
 */
internal fun posterBaseAspect(
    hero: Boolean,
    wide: Boolean,
    large: Boolean,
    design: CardDesign
): Float = when {
    hero -> MOSAIC_HERO_ASPECT / design.size.coverBias
    wide -> SPOTLIGHT_ASPECT / design.size.coverBias
    else -> if (large) LARGE_CARD_ASPECT else POSTER_COVER_ASPECT
}

/** The cover proportion each Library mode draws, including Mosaic's hero cell. */
internal fun posterAspectRatio(
    hero: Boolean,
    wide: Boolean,
    large: Boolean,
    design: CardDesign
): Float = cardCoverAspect(posterBaseAspect(hero, wide, large, design), design)

/**
 * One title as a dense row: the List mode.
 *
 * A fixed cover column, a title block that takes the remaining width, and one
 * progress column far enough right that the numbers line up down the page. The
 * score is a separate parameter rather than a second row type: Table and List are
 * the same row with one more column, and two composables would drift at the first
 * change to either.
 */
@Composable
internal fun LibraryListRow(
    entry: MediaListEntryItem,
    /**
     * Null when the row is an illustration, not a control - the settings
     * card-design preview passes null, and a preview row that pressed,
     * rippled and announced "Open …" while doing nothing was a fake
     * control wearing a real row's affordances.
     */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /**
     * Table adds the score and the format line. List does not: the mode is for
     * finding a title, and a third number on every row is noise while scanning.
     */
    detailed: Boolean = false,
    /**
     * Whose list this row is part of, which decides whose rating the score column
     * shows - the reader's on their own Library, the profile owner's on a profile.
     * Defaulted to the reader's because that is the larger list of callers, and a row
     * that is drawn without saying whose it is should print the number it always did.
     */
    owner: ListOwner = ListOwner.MINE
) {
    val media = entry.media
    val interactionSource = remember { MutableInteractionSource() }
    val coverColor = media.posterColor.toCoverColorOrNull()
    val posterUrl = cardPosterUrl(media)
    val progress = libraryProgressLabel(entry)
    val design = LocalCardDesign.current
    val score = libraryRating(entry, owner)?.takeIf { design.showScores }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.bouncyPress(pressedScale = 0.985f, interactionSource = interactionSource)
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Open ${media.displayName}",
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(if (detailed) "library_table_row" else "library_list_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                .background(coverColor ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                .detailCoverPressOrigin(posterUrl, RoundedCornerShape(ExpressiveShapes.SmallCorner))
        ) {
            AsyncImage(
                model = posterUrl,
                // The title below is the row's accessible name; a description on
                // the thumbnail makes TalkBack announce every title twice.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = media.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = buildList {
                    add(ListStatuses.label(entry.status, media.isManga))
                    if (detailed) add(media.formatLabel)
                }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            modifier = Modifier.width(if (detailed) 64.dp else 54.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = progress ?: "—",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        if (detailed && design.showScores) {
            Column(
                modifier = Modifier.width(44.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (score != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Star,
                            contentDescription = "Score",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = score.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            textAlign = TextAlign.End
                        )
                    }
                } else {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}

/**
 * The heading above a status group.
 *
 * Shared with the new Library's grouped view: one heading means the two looks
 * cannot spell a status or count it differently. A heading whose count disagreed
 * with the rows under it was the visible half of the old library-filter drift.
 */
@Composable
internal fun LibraryGroupHeading(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            // `Locale.ROOT`: this is a section label, not prose. Turkish would
            // fold the `i` in a status name to a dotted capital and change the
            // word on screen.
            text = label.uppercase(java.util.Locale.ROOT),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            shape = ExpressiveShapes.pill,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

/** The row of column names above a Table view, so the alignment is readable. */
@Composable
internal fun LibraryTableHeader(modifier: Modifier = Modifier) {
    val design = LocalCardDesign.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(modifier = Modifier.width(40.dp))
        Text(
            text = "Title",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "Progress",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.End
        )
        if (design.showScores) {
            Text(
                text = "Score",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(44.dp),
                textAlign = TextAlign.End
            )
        }
    }
}
