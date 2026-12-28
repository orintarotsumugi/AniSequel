package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.displayName
import com.anisequel.data.model.posterColor
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.screens.profile.libraryProgressLabel
import com.anisequel.ui.components.expressive.ExpressiveShapes

@Composable
internal fun MiniCover(
    entry: MediaListEntryItem?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
) {
    // A preview with no library used to draw four flat grey boxes, so the reader
    // choosing a layout saw placeholders rather than poster-shaped covers. The
    // gradient is the same pair the app uses for cover fallbacks; it keeps the
    // shape readable without inventing a fake title.
    val cover = entry?.media?.posterColor.toCoverColorOrNull()
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (cover != null) {
                    Modifier.background(cover)
                } else {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.tertiaryContainer
                            )
                        )
                    )
                }
            )
    ) {
        // The same source the grid would draw. A preview that showed AniList
        // art while the reader's library showed btttr's would be answering a
        // question about a layout with somebody else's picture.
        // An empty library still gets a poster. The gradient below was a
        // placeholder for a cover, but every layout preview in Settings reads
        // this one cell, so an empty list made all of them look like the same
        // grey card and hid the difference between the modes.
        val url = entry?.media?.let { media -> cardPosterUrl(media) }
        // The shared cover path: measured to the cell and crossfaded over the
        // gradient. This built its own unsized request, so a 26dp list thumb
        // in a preview decoded the full-resolution cover - the most expensive
        // possible way to draw the smallest picture on the page.
        url?.let { posterUrl ->
            PosterImage(
                url = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

internal fun previewTitle(entry: MediaListEntryItem?): String =
    // Blank, not "Sample title": a null entry means "no cover is drawn in
    // this slot" (the reader's list ran out), and a fake name repeated over
    // every empty slot was the double-cover bug wearing a caption.
    entry?.media?.displayName ?: ""

/**
 * Sample entries for previews that have no real library data to draw from.
 *
 * Onboarding and an empty library need to show what a layout looks like, not a
 * row of anonymous placeholders: a title and a cover tint are enough for the
 * minis to demonstrate structure without pretending these are the reader's own
 * entries. Real entries always win when present.
 */
/** The blue of the first sample cover, shared by previews that tint from one. */
internal const val SAMPLE_PREVIEW_COVER_COLOR = "#5B8DEF"

private val samplePreviewEntries: List<MediaListEntryItem> = listOf(
    samplePreviewEntry(
        id = 1,
        title = "Example Series",
        color = SAMPLE_PREVIEW_COVER_COLOR
    ),
    samplePreviewEntry(
        id = 2,
        title = "Another Title",
        color = "#E06B8B"
    ),
    samplePreviewEntry(
        id = 3,
        title = "Sample Show",
        color = "#4DB6AC"
    ),
    samplePreviewEntry(
        id = 4,
        title = "Fourth Sample",
        color = "#8E6BC8"
    ),
    samplePreviewEntry(
        id = 5,
        title = "Fifth Sample",
        color = "#D98E4A"
    ),
    samplePreviewEntry(
        id = 6,
        title = "Sixth Sample",
        color = "#5BA85B"
    ),
    samplePreviewEntry(
        id = 7,
        title = "Seventh Sample",
        color = "#C96B6B"
    ),
    samplePreviewEntry(
        id = 8,
        title = "Eighth Sample",
        color = "#6B8FC9"
    ),
    samplePreviewEntry(
        id = 9,
        title = "Ninth Sample",
        color = "#B58A4A"
    ),
    samplePreviewEntry(
        id = 10,
        title = "Tenth Sample",
        color = "#7A6BC9"
    )
)

private fun samplePreviewEntry(id: Int, title: String, color: String): MediaListEntryItem =
    MediaListEntryItem(
        id = id,
        // Null past the first sample, not zero: a sample progress of 0 drew a
        // confident "Ep 0/24" pill, which is a number nobody recorded. Only the
        // first sample carries a progress, so a frame full of samples shows one
        // pill rather than six identical claims.
        progress = if (id == 1) 12 else null,
        media = MediaNode(
            id = id,
            title = MediaTitle(english = title, romaji = title, userPreferred = title),
            coverImage = MediaCoverImage(color = color),
            episodes = 24
        )
    )

/**
 * One of the reader's entries for preview slot [index], or null when the
 * list has fewer entries than slots. No slot ever repeats another slot's
 * title: with the covers the dashboard hands Settings, cycling drew
 * the first titles twice in the same frame (the doubled cover readers
 * reported in the Interface preview), and a repeated cover cannot be told
 * apart from a duplicate entry. Empty slots draw as gradient cells, which
 * keeps the mode's geometry without inventing a second copy of a title.
 *
 * The Shelf preview used to draw `entries.getOrNull(4)` and showed two empty
 * gradient slots whenever the dashboard held fewer than five covers - the mode
 * looked broken at exactly the moment the reader had a small library, which is
 * when they are most likely to be choosing a view. (That sentence's cure -
 * repeat the covers - is what the paragraph above replaces.) When there is
 * no library yet, ten sample entries keep the widest layout previews readable
 * instead of collapsing to anonymous placeholders.
 */
internal fun previewEntry(
    entries: List<MediaListEntryItem>,
    index: Int
): MediaListEntryItem? {
    val source = previewSourceEntries(entries)
    // No cycling: with the covers the dashboard hands Settings, a
    // modulo here drew the first titles again in the later slots of the
    // same frame - the doubled cover reported inside the Interface preview.
    // Null past the end draws an empty gradient cell (see the KDoc above,
    // rewritten to match), keeping the mode's geometry without repeating
    // anybody's title. Ten samples cover the widest frame with none repeated.
    return source.getOrNull(index)
}

/**
 * The entries a preview frame draws from: the reader's own when there are any,
 * the labelled samples when there are none.
 *
 * One answer for every mini, extracted so a frame that groups or counts entries
 * (Library view, the Nova shelf thumbs) reads the same source the per‑slot
 * [previewEntry] reads. Which of the two it returned is the caller's to label:
 * [previewIsSample] is the check, and a frame that says "your library" over
 * samples is the lie this function exists to make visible at the call site.
 */
internal fun previewSourceEntries(
    entries: List<MediaListEntryItem>
): List<MediaListEntryItem> =
    entries.ifEmpty { samplePreviewEntries }

/** Whether [entries] had to fall back to the built‑in samples (see above). */
internal fun previewIsSample(entries: List<MediaListEntryItem>): Boolean =
    entries.isEmpty()

/**
 * The reader's list status for [entry], in the Library's own words, or null when
 * the entry carries none (the samples do not).
 *
 * The Library layout minis used to print a status chosen by slot index, so the
 * second row read “Completed” whatever was drawn in it. The entry's own status
 * is the only status a preview may print; when it is absent there is no line,
 * not an invented one.
 */
internal fun previewStatusWord(entry: MediaListEntryItem?): String? =
    when (entry?.status?.uppercase()) {
        "CURRENT" -> "Watching"
        "COMPLETED" -> "Completed"
        "PLANNING" -> "Planning"
        "DROPPED" -> "Dropped"
        "PAUSED" -> "Paused"
        "REPEATING" -> "Repeating"
        else -> null
    }

/**
 * The caption line under a mini's title: the entry's status and progress, both
 * read off the entry itself, or null when the entry records neither.
 */
internal fun previewEntryMeta(entry: MediaListEntryItem?): String? =
    listOfNotNull(
        previewStatusWord(entry),
        entry?.let { libraryProgressLabel(it) }
    ).joinToString(" \u00b7 ").takeIf { it.isNotBlank() }

/** The progress pill a real poster wears for [entry], or null when it wears none. */
internal fun previewProgressLabel(entry: MediaListEntryItem?): String? =
    entry?.let { libraryProgressLabel(it) }

/**
 * A short sample row for a preview with no library behind it.
 *
 * First-run setup runs before the dashboard has fetched anything, but its card
 * preview is still the Settings component. This feeds that component a labelled
 * sample rather than teaching it a second empty state, and repeats the six
 * built-in entries when more cells are needed.
 */
internal fun previewSamples(count: Int = 6): List<MediaListEntryItem> =
    // Cycling is right *here*: this manufactures a sample list (first-run
    // setup has no library to draw from), it does not lay one out in a frame.
    // The no-repeat rule belongs to frames, not to sample generation.
    List(count.coerceAtLeast(1)) { index -> samplePreviewEntries[index % samplePreviewEntries.size] }
