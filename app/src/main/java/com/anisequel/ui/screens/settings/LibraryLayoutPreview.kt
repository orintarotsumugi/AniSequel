package com.anisequel.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.components.cards.ListOwner
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.cardCoverAspect
import com.anisequel.ui.components.cards.libraryRating
import com.anisequel.ui.components.expressive.ExpressiveMotion

/**
 * One Library mode, drawn as the page it produces.
 *
 * ## Why the preview is a page with a header
 *
 * The seven modes differ in more than density: the grouped list has headings, the
 * table has a header row, the cover wall has no captions at all. Drawn without the
 * page around them, they read as seven arrangements of the same grey rows - the one
 * thing a reader choosing a mode already knows. So the miniature opens with the
 * header every mode shares, and each mode then draws its own shape underneath: the
 * heading, the aligned columns, the captions.
 *
 * ## Why 300dp
 *
 * 168dp was one row of covers and their names. 236dp was chosen for a full row of a
 * grid "with its caption", but the arithmetic never held at the page width these
 * previews are drawn at: a two-up poster is about 210dp tall before its two caption
 * lines, so Big cards' caption - and with it the one difference between Big cards and
 * Cover wall - was clipped out of its own preview. 300dp keeps a two-up row and its
 * caption whole, and gives the list modes enough room to show the rows they promise.
 * The height is a frame, not a measurement of the device: the covers still keep their
 * own proportions inside it.
 */
@Composable
internal fun LibraryViewPreview(
    mode: LibraryViewMode,
    entries: List<MediaListEntryItem>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Preview \u00b7 ${mode.displayName}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(10.dp)
                .testTag("library_view_preview")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LibraryPreviewHeader(mode, sample = previewIsSample(entries))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Crossfade(
                        targetState = mode,
                        animationSpec = ExpressiveMotion.FastEffects,
                        label = "library_view_preview_mode"
                    ) { current ->
                        when (current) {
                            // The caption flag and the column count are the mode's
                            // own answers, not copies written here: the Compact
                            // grid used to draw without the names the Library
                            // prints under it (and every count below was a literal
                            // that would have silently survived a change to
                            // `LibraryViewMode.columns`). See `LibraryViewMode`.
                            LibraryViewMode.GRID,
                            LibraryViewMode.COMPACT,
                            LibraryViewMode.CARDS,
                            LibraryViewMode.SHELF -> MiniGrid(
                                entries,
                                current.columns,
                                current.showsCaption,
                                large = current == LibraryViewMode.CARDS
                            )
                            LibraryViewMode.LIST -> MiniList(entries)
                            LibraryViewMode.GROUPED -> MiniGrouped(entries)
                            LibraryViewMode.TABLE -> MiniTable(entries)
                            LibraryViewMode.COVERS -> MiniCoverWall(entries, current.columns)
                            LibraryViewMode.MOSAIC -> MiniMosaic(entries, current.columns)
                            LibraryViewMode.GROUPED_COVERS -> MiniGroupedCovers(
                                entries,
                                current.columns
                            )
                            LibraryViewMode.SPOTLIGHT -> MiniSpotlight(entries)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The bar every mode sits under, with the mode's own density in it.
 *
 * The count on the right is the one thing the header can say that a picture cannot:
 * five across a shelf is a decision about how many titles fit a screen, and "5
 * across" is the number the reader would use to describe it.
 */
@Composable
private fun LibraryPreviewHeader(mode: LibraryViewMode, sample: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "My library",
                style = miniBodyStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                // Samples are labelled as samples. With no library behind the
                // preview the covers are stand-ins, and saying "your library"
                // over them was the one dishonest line in this frame.
                text = if (sample) "Sample covers" else "Preview of your library",
                style = miniCaptionStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Text(
            text = if (mode.columns <= 1) mode.displayName else "${mode.columns} across",
            style = miniCaptionStyle(),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}

/**
 * The poster modes: one row of covers, each with its caption.
 *
 * The cover sits in a clipped slot that takes whatever the caption leaves, and the
 * caption is measured first. That is the fix for the preview that made this file
 * worth opening: the cover used to be sized by its own 2:3 ratio, which at two and
 * three across was taller than the whole frame, so the caption - the thing that
 * separates Big cards from Cover wall - was pushed out of the picture entirely.
 *
 * The progress pill is the same one the real poster prints, in the same corner and
 * colour, because it is the only mark on a Cover wall cover and the fastest thing to
 * read on a Big cards one.
 */
@Composable
private fun MiniGrid(
    entries: List<MediaListEntryItem>,
    columns: Int,
    showTitle: Boolean,
    large: Boolean
) {
    val design = LocalCardDesign.current
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(columns) { index ->
            // Null past the reader's last cover: the slot still draws (as an
            // empty gradient cell with blank caption lines) so the mode's
            // density stays honest, but it no longer repeats an earlier
            // title - the doubled cover this preview used to show.
            val entry = previewEntry(entries, index)
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clipToBounds()
                ) {
                    MiniCover(
                        entry = entry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                cardCoverAspect(if (large) 0.74f else 0.68f, design)
                            )
                    )
                    // The entry's own progress, in the Library's own wording:
                    // the pill used to print `index + 1 of 24`, a number off the
                    // slot rather than the title, on every cover in every mode.
                    previewProgressLabel(entry)?.let { label ->
                        MiniProgressPill(
                            label = label,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                        )
                    }
                }
                if (showTitle) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = previewTitle(entry),
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = previewEntryMeta(entry) ?: "",
                        style = miniCaptionStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * The progress capsule a real poster wears, drawn at the size a preview can read.
 *
 * `primaryContainer` is `NovaProgressPill`'s own tone, not a second badge invented
 * here - the previews used to print a plain `"4/24"` on a scrim, which is a
 * different mark from the one the Library draws. The label itself is the entry's
 * own (`libraryProgressLabel`), handed in by the caller: this mini only draws it.
 * Internal so the Nova shelf thumbs in `InterfaceNovaHome` wear the same pill.
 */
@Composable
internal fun MiniProgressPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = label,
        style = miniCaptionStyle(),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

/**
 * The grouped mode, drawn as two headings over two rows each.
 *
 * A miniature of the real thing: the heading carries the same weight and a count, so
 * the choice is "a list with sections" rather than "another density of grid". The
 * preview box is too short for all six statuses, and showing the first two is exactly
 * what the first screen of the real list does.
 *
 * The headings are the statuses the drawn entries actually carry, counted off
 * those entries: this used to print "Watching · 2" and "Completed · 2" whatever
 * the entries were, and file the first four entries under them by position.
 * Entries with no status (the samples) form one unlabelled-by-status group
 * rather than borrowing a status name.
 */
@Composable
private fun MiniGrouped(entries: List<MediaListEntryItem>) {
    val groups = previewGroups(entries)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        groups.forEachIndexed { groupIndex, (heading, group) ->
            Text(
                text = "$heading \u00b7 ${group.size}".uppercase(),
                style = miniCaptionStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = if (groupIndex == 0) 0.dp else 2.dp)
            )
            // One group only when every drawn entry shares a status: show
            // four of its rows then, or the frame is half empty under one
            // heading - the sparse half-empty miniature this replaced had
            // invented a second heading to fill it.
            group.take(if (groups.size == 1) 4 else 2).forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniCover(
                        entry = entry,
                        modifier = Modifier.width(26.dp).fillMaxHeight()
                    )
                    Column(modifier = Modifier.padding(horizontal = 7.dp)) {
                        Text(
                            text = previewTitle(entry),
                            style = miniCaptionStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = previewEntryMeta(entry) ?: "",
                            style = miniCaptionStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * The drawn entries grouped by their own status, first two groups shown.
 *
 * Shared by the two grouped minis so they cannot disagree about what a group
 * is. The fallback heading for entries with no recorded status is the honest
 * "Your titles" - the same words the card-design preview uses for the same
 * reason (a handful of recent entries is not a status group).
 */
internal fun previewGroups(
    entries: List<MediaListEntryItem>
): List<Pair<String, List<MediaListEntryItem>>> {
    val source = previewSourceEntries(entries)
    val byStatus = source.groupBy { previewStatusWord(it) ?: "Your titles" }
    return byStatus.entries.take(2).map { (heading, group) -> heading to group }
}

/**
 * A table miniature: one header and three aligned rows.
 *
 * The point of the mode is that the numbers line up, so the preview draws the header
 * even at this size. Three rows is enough to see a column; a fourth would be a smudge.
 */
@Composable
private fun MiniTable(entries: List<MediaListEntryItem>) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.width(28.dp))
            Text(
                text = "TITLE",
                style = miniCaptionStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "PROGRESS",
                style = miniCaptionStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "SCORE",
                style = miniCaptionStyle(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        repeat(3) { index ->
            val entry = previewEntry(entries, index)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniCover(
                    entry = entry,
                    modifier = Modifier.width(28.dp).fillMaxHeight()
                )
                Text(
                    text = previewTitle(entry),
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 7.dp)
                )
                // The entry's own progress and score, in the Library's wording.
                // These columns used to print `index`-derived fiction (`12/24`,
                // `88%`, `83%`...), so the table previewed numbers no row held.
                Text(
                    text = previewProgressLabel(entry) ?: "",
                    style = miniCaptionStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = entry?.let { libraryRating(it, ListOwner.MINE)?.label } ?: "",
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, end = 7.dp)
                )
            }
        }
    }
}

/** Caption-free covers at the mode's own column count: the wall's whole argument. */
@Composable
private fun MiniCoverWall(entries: List<MediaListEntryItem>, columns: Int) {
    val design = LocalCardDesign.current
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(columns) { index ->
            val entry = previewEntry(entries, index)
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                MiniCover(
                    entry = entry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(cardCoverAspect(0.68f, design))
                )
                previewProgressLabel(entry)?.let { label ->
                    MiniProgressPill(
                        label = label,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    )
                }
            }
        }
    }
}

/**
 * The list mode: a cover, a name, and the line under it.
 *
 * The grey bar this replaces said "there is a second line". A real progress line says
 * what the second line is and how far it sits from the name, which is what a reader
 * comparing List with Table is actually looking at.
 */
@Composable
private fun MiniList(entries: List<MediaListEntryItem>) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(3) { index ->
            val entry = previewEntry(entries, index)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniCover(
                    entry = entry,
                    modifier = Modifier.width(36.dp).fillMaxHeight()
                )
                Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = previewTitle(entry),
                        style = miniBodyStyle(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // The entry's own status and progress. This line used to be
                    // chosen by slot index, so row two always read "Completed"
                    // and row one always read "episode 12" whatever was drawn.
                    Text(
                        text = previewEntryMeta(entry) ?: "",
                        style = miniCaptionStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Mosaic: one wide anchor cover over a row of two.
 *
 * The preview has room for one repetition of the pattern, which is enough - the
 * thing being chosen is the rhythm, and a second hero row would show the same
 * rhythm twice.
 */
@Composable
private fun MiniMosaic(entries: List<MediaListEntryItem>, columns: Int) {
    val design = LocalCardDesign.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1.15f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .clip(RoundedCornerShape(10.dp))
            ) {
                val hero = previewEntry(entries, 0)
                MiniCover(
                    entry = hero,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.55f)
                )
                previewProgressLabel(hero)?.let { label ->
                    MiniProgressPill(
                        label = label,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            // The hero is a card too: the Library prints its name and its status
            // line like any other poster, and the preview used to show a bare
            // picture - the one thing that made Mosaic look like a banner instead
            // of the first cell of a repeating rhythm.
            Text(
                text = previewTitle(previewEntry(entries, 0)),
                style = miniCaptionStyle(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = previewEntryMeta(previewEntry(entries, 0)) ?: "",
                style = miniCaptionStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(columns) { index ->
                val entry = previewEntry(entries, index + 1)
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds()
                    ) {
                        MiniCover(
                            entry = entry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(cardCoverAspect(0.68f, design))
                        )
                        previewProgressLabel(entry)?.let { label ->
                            MiniProgressPill(
                                label = label,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = previewTitle(previewEntry(entries, index + 1)),
                        style = miniCaptionStyle(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Grouped covers: the status headings of Grouped, with poster rows under them.
 *
 * Two headings with one row each rather than one heading with two: the mode's whole
 * claim is that the wall is *sorted*, and a single section cannot show that.
 *
 * The headings, counts and rows are the drawn entries grouped by their own
 * status (see [previewGroups]): this used to print "Watching"/"Completed" with
 * a hard-coded count of 3 and file entries under them by position.
 */
@Composable
private fun MiniGroupedCovers(entries: List<MediaListEntryItem>, columns: Int) {
    val design = LocalCardDesign.current
    val groups = previewGroups(entries)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        groups.forEachIndexed { _, (heading, group) ->
            // The heading carries the count, and the pill is the app's own tone:
            // `LibraryGroupHeading` draws both, so a preview without the number
            // was showing a heading the Library never prints.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = heading.uppercase(),
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = group.size.toString(),
                    style = miniCaptionStyle(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(columns) { index ->
                    val entry = group.getOrNull(index)
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clipToBounds()
                        ) {
                            MiniCover(
                                entry = entry,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(cardCoverAspect(0.68f, design))
                            )
                            previewProgressLabel(entry)?.let { label ->
                                MiniProgressPill(
                                    label = label,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        // Grouped covers is a poster grid, not a wall: the Library
                        // prints a name under every cover in this mode.
                        Text(
                            text = previewTitle(entry),
                            style = miniCaptionStyle(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Spotlight: one wide still, with the caption the Library prints underneath it.
 *
 * One cover, not a grid - the mode's column count is one, and a preview that drew a
 * row of posters under the Spotlight name would be Big cards with a different label.
 */
@Composable
private fun MiniSpotlight(entries: List<MediaListEntryItem>) {
    val entry = previewEntry(entries, 0)
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .clip(RoundedCornerShape(10.dp))
        ) {
            MiniCover(
                entry = entry,
                modifier = Modifier.fillMaxWidth().aspectRatio(1.55f)
            )
            previewProgressLabel(entry)?.let { label ->
                MiniProgressPill(
                    label = label,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = previewTitle(entry),
            style = miniBodyStyle(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = previewEntryMeta(entry) ?: "",
            style = miniCaptionStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
