package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.anisequel.data.model.MediaExternalLink
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.STREAMING_LINK_TYPE
import com.anisequel.data.model.alternativeTitleRows
import com.anisequel.data.model.characterList
import com.anisequel.data.model.genreList
import com.anisequel.data.model.hasRankings
import com.anisequel.data.model.relatedMedia
import com.anisequel.data.model.staffList
import com.anisequel.data.model.streamingLinks
import com.anisequel.data.model.studioCredits
import com.anisequel.data.model.synonymList
import com.anisequel.ui.components.expressive.ExpressiveMotion

/**
 * The list's entrance-stagger ordinal.
 *
 * Each added card or row takes the next place in the opening stagger, so the
 * delay follows the order the reader actually sees. Every call site used to pass
 * its own index; a conditional section that did not draw left a gap in the
 * sequence, and two visible sections could share a number. A skipped item does
 * not consume a place here, so the sections that are drawn step evenly.
 *
 * The hero stays outside this scope and keeps the page's own entrance; the first
 * card is therefore ordinal one, the same 42ms first step the stagger always had.
 * The scope is built while the list's DSL is assembled rather than remembered:
 * an ordinal only means something for the pass that adds the items.
 */
internal class InfoSectionScope(private val list: LazyListScope) {
    private var nextOrdinal = 1

    fun cardItem(
        key: String,
        entranceKey: Any? = null,
        visible: Boolean = true,
        content: @Composable (Modifier) -> Unit
    ) {
        if (!visible) return
        val ordinal = nextOrdinal++
        list.item(key = key, contentType = "info_card") {
            content(sectionPlacement().infoSection(ordinal, entranceKey))
        }
    }

    /**
     * A section that is a **row**: artwork that bleeds to the screen edge, so it must
     * not take the page's inset on top of the one it draws itself. It still joins the
     * entrance stagger through `sectionReveal`, which is the same modifier
     * [cardItem] applies - only the inset differs. `contentType` groups the three
     * artwork rows for the same reuse reason [cardItem] documents.
     *
     * The heading and content padding belong to the row (see `InfoTalent.kt` and
     * `InfoThemeSongsSection.kt`); this function is only where that split is decided.
     */
    fun rowItem(
        key: String,
        entranceKey: Any? = null,
        visible: Boolean = true,
        content: @Composable (Modifier) -> Unit
    ) {
        if (!visible) return
        val ordinal = nextOrdinal++
        list.item(key = key, contentType = "info_row") {
            content(sectionPlacement().sectionReveal(ordinal, entranceKey))
        }
    }
}

/**
 * The gap a section leaves, closed by an animation instead of a jump.
 *
 * Six of this page's sections are drawn by the *detail* fetch, not by the summary
 * node the sheet opens with - categories, external links, the cast, the relations,
 * the crew, the rankings - plus the Friends card, which its own request adds and
 * removes. Every one of them appearing used to move every section below it up or
 * down by a card's height in a single frame: the reader was reading a line and the
 * line was somewhere else on the next frame.
 *
 * `animateItem`'s placement spring is what turns that into the page closing a gap.
 * It is the same token the library, the dashboard and the schedule use, so a card
 * arriving here moves the way a row arriving there does.
 *
 * ## Why the entrance fade is *not* this
 *
 * `fadeInSpec` is deliberately null. [sectionReveal] already fades and rises every
 * section, keyed per title and staggered by position; enabling `animateItem`'s own
 * fade as well would multiply the two alphas and make a newly arrived section
 * arrive at half speed, while the sections that were already on screen before the
 * detail landed would get the same treatment twice over. The exit is kept, because
 * a section on its way *out* has no `sectionReveal` left to run - the item is gone
 * from the list by then.
 */
private fun LazyItemScope.sectionPlacement(): Modifier = Modifier.animateItem(
    fadeInSpec = null,
    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
)

/**
 * The page's inset and its place in the entrance stagger, in one call.
 *
 * Every card but the hero takes exactly this, and writing it out fifteen times is
 * how they drift apart.
 *
 * [PAGE_INSET] is the one in `InfoCards.kt`, not a second literal: the artwork
 * rows draw their own inset from that same value, and it used to exist twice in
 * two files.
 */
@Composable
private fun Modifier.infoSection(ordinal: Int, entranceKey: Any? = null): Modifier =
    padding(horizontal = PAGE_INSET).sectionReveal(ordinal, entranceKey)

/**
 * The page's section decisions, taken once per [MediaNode].
 *
 * Every field is a derived read - the getters this walks all compute something -
 * and the page's body recomposes several times while the sheet opens. Nothing here
 * can change while the node it was derived from is the same object, so the work
 * belongs in one `remember(media)` on the page rather than in the item-listing
 * lambda that runs again on each pass. The booleans are stored rather than the
 * lists they were read from because that is all this file does with them - the one
 * exception is `streamingLinks`, which is kept as the list because the card is
 * handed it straight.
 *
 * Every field is a flag or that one list: which sections draw is decided here, what
 * they draw is each section's own business. The gates have to be able to answer
 * *before* the list is built, because `Arrangement.spacedBy` charges every item its
 * gap whether or not the item's content went on to draw anything.
 */
internal data class InfoSections(
    val hasMetaRows: Boolean,
    val streamingLinks: List<MediaExternalLink>,
    val hasCategories: Boolean,
    val hasExternalLinks: Boolean,
    val hasRankings: Boolean,
    val hasCast: Boolean,
    val hasRelations: Boolean,
    val hasStaff: Boolean
)

/** Builds [InfoSections] for one title. Pure, and separate so the page can
 * remember it in one call: the decisions are walks over the node - genres, tags,
 * links, credits - and each one is a branch the page function used to carry. */
internal fun infoSectionsFor(media: MediaNode): InfoSections = InfoSections(
    hasMetaRows = media.alternativeTitleRows.isNotEmpty() ||
        media.synonymList.isNotEmpty() ||
        media.studioCredits.any { !it.isMain },
    streamingLinks = media.streamingLinks,
    // Genres and AniList's tag list share one section now, and either is enough to
    // draw it. The tags are read from `media.tags`, not from a pre-filtered list:
    // the spoiler tags are part of the section's own collapsible strip, so a title
    // whose only tags are spoilers still has a Categories section worth showing.
    //
    // A tag with no name is filtered here for the same reason the section filters
    // it: `!tags.isNullOrEmpty()` counted a payload of nameless tags as a reason
    // to add an item the section then refused to draw, which is a 14dp hole.
    hasCategories = media.genreList.isNotEmpty() ||
        media.tags.orEmpty().any { !it.name.isNullOrBlank() },
    // Streaming links have their own card; this is every *other* link AniList
    // files for the title.
    hasExternalLinks = media.externalLinks.orEmpty().any {
        !it.site.isNullOrBlank() &&
            !it.url.isNullOrBlank() &&
            !it.type.equals(STREAMING_LINK_TYPE, ignoreCase = true)
    },
    hasRankings = media.hasRankings,
    hasCast = media.characterList.isNotEmpty(),
    hasRelations = media.relatedMedia.isNotEmpty(),
    hasStaff = media.staffList.isNotEmpty()
)