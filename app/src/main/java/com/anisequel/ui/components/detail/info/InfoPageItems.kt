package com.anisequel.ui.components.detail.info

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.anisequel.data.model.MediaExternalLink
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.STREAMING_LINK_TYPE
import com.anisequel.data.model.ThemeSong
import com.anisequel.data.model.alternativeTitleRows
import com.anisequel.data.model.characterList
import com.anisequel.data.model.genreList
import com.anisequel.data.model.hasProgressCard
import com.anisequel.data.model.hasRankings
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.progressCardStatesAiring
import com.anisequel.data.model.relatedMedia
import com.anisequel.data.model.staffList
import com.anisequel.data.model.streamingLinks
import com.anisequel.data.model.studioCredits
import com.anisequel.data.model.synonymList
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.AnimeRankingsSection
import com.anisequel.ui.components.detail.DetailActionRow
import com.anisequel.ui.components.detail.toParentSummary
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.viewmodel.QuickAddStatus

/**
 * What the Info page lists, and in which order.
 *
 * ## Why this is not inside [AnimeInfoPage]
 *
 * It used to be: the page function carried its state, its motion and all fifteen
 * `item { }` declarations in one body, and that body reached four hundred lines -
 * long enough that CodeFactor's Complex Method check failed the pull request for
 * it. Length was the symptom; the cause is that two different things had one
 * reason to change. [AnimeInfoPage] owns *how the page behaves* - what it derives
 * from scroll, what it fetches, what its floating bar does - and this file owns
 * *what the page draws and where*. Adding a section touches this file; retiming
 * the hero's collapse touches the page. When those are one function, every
 * change to either is a change to a 400-line body nobody can hold in their head.
 *
 * The split is a plain `LazyListScope` extension rather than a composable because
 * that is what a `LazyColumn`'s body already is: the items are declared against
 * the list, not composed by the page - the same shape as the `items { }` calls
 * this file is made of.
 *
 * ## Why sections pass `visible` instead of branching
 *
 * An item that draws nothing still costs a slot: `Arrangement.spacedBy` gives
 * every item its trailing 14dp gap whether or not its content produced anything,
 * so a section that returns early leaves a hole. Hence the gate on each below -
 * and hence the gate being an *argument* rather than an `if` around the call: with
 * the decision made at the call site, the list function itself has no branches to
 * count, and it stays a readable order-of-sections rather than a nesting problem.
 * The one exception is the parent card, which needs a non-null sequel and takes
 * the safe call instead - one branch, on the one item that cannot be drawn at all
 * without a value it may not have.
 *
 * The two helper functions at the bottom are the inset decision, which used to be
 * written out per section: a card takes the page's inset and joins the entrance
 * stagger, a row bleeds to the screen edge and draws its own heading inset - see
 * the note on [rowItem].
 */
internal fun LazyListScope.infoPageItems(
    args: InfoPageArgs,
    sections: InfoSections,
    themeSongs: List<ThemeSong>,
    context: Context,
    onOpenCover: () -> Unit
) {
    with(args) {
    val media = subject.media

    // The entrance identity for every section below. The item keys are constant
    // strings, so without this the saved "already played" flag from the title the
    // reader left would skip the stagger for the one they just opened - see
    // [sectionReveal]. The type is part of it because `anime/7` and `manga/7` are
    // different shows sharing a number.
    val revealKey = media.namespaceKey

    // Only a franchise recommendation has a parent; an arriving or activity row is
    // a show the viewer already tracks. The safe call is the one branch in this
    // list, and it earns itself: the card needs a non-null sequel, and there is no
    // honest `visible` flag for "there is no parent to draw".
    subject.sequel?.let { sequel ->
        cardItem(key = "parent", index = 1, entranceKey = revealKey) {
            InfoParentCard(
                sequel = sequel,
                // The parent is in no list this screen holds, so the tap hands
                // `onOpenMedia` the summary built from the four fields the relation
                // walk kept - the same route a dashboard relation banner takes.
                onOpenParent = { onOpenMedia(sequel.toParentSummary()) },
                modifier = it
            )
        }
    }

    // The actions are the first thing below the artwork, and they used to sit
    // directly on the page's backdrop with a transparent outlined button. At the
    // hero's bottom edge that read as a control cut in half - the artwork ended,
    // the button continued, and nothing drew a boundary between the two surfaces.
    // A card gives the row its own ground, so the hand-off from title art to page
    // UI is a card edge rather than a seam through a button.
    cardItem(key = "actions", index = 2, entranceKey = revealKey) {
        InfoCard(modifier = it) {
            DetailActionRow(
                subject = subject,
                canWriteToAniList = canWriteToAniList,
                quickAddStatus = quickAddStatus,
                onAddMediaToPlanning = onAddMediaToPlanning,
                onAddMediaToWatching = onAddMediaToWatching,
                onAddToPlanning = onAddToPlanning,
                onAddToWatching = onAddToWatching,
                isDetailLoading = isDetailLoading,
                holdDurationSeconds = holdDurationSeconds,
                swipeEnabled = swipeEnabled,
                onEditEntry = onEditEntry,
                // The page's own node, not the tap's: the sheet may have walked to
                // another title since it opened, and "find similar" must mean the
                // one currently on screen.
                onFindSimilar = onFindSimilar?.let { open -> { open(media) } },
                context = context
            )
        }
    }

    cardItem(
        key = "progress",
        index = 3,
        entranceKey = revealKey,
        visible = sections.hasProgressCard
    ) { InfoProgressCard(media = media, modifier = it) }

    // Right after the viewer's own progress: "has anyone I follow seen this" is
    // the same question the progress card answers about the viewer, and it is
    // worth more before the synopsis than after the credits. Shown while the
    // first answer is in flight too - the card then says it is checking rather
    // than leaving a hole where a row will appear. Hidden once both the request
    // and the row are empty - see [InfoFriendsCard].
    cardItem(
        key = "friends",
        index = 4,
        entranceKey = revealKey,
        visible = friends.isNotEmpty() || isFriendsLoading
    ) {
        InfoFriendsCard(
            friends = friends,
            media = media,
            modifier = it,
            isLoading = isFriendsLoading
        )
    }

    cardItem(
        key = "streaming",
        index = 5,
        entranceKey = revealKey,
        visible = sections.streamingLinks.isNotEmpty()
    ) {
        InfoWhereToWatchCard(
            links = sections.streamingLinks,
            modifier = it,
            isManga = media.isManga
        )
    }

    cardItem(key = "synopsis", index = 6, entranceKey = revealKey) {
        InfoSynopsisCard(media = media, isDetailLoading = isDetailLoading, modifier = it)
    }

    cardItem(key = "specs", index = 7, entranceKey = revealKey) {
        InfoSpecsCard(
            media = media,
            isDetailLoading = isDetailLoading,
            onOpenStudio = onOpenStudio,
            // This page has no stats strip, so the grid is the only place an
            // untracked title can state its next episode. "Tracked" is not the
            // question - `progressCardStatesAiring` asks whether the progress card
            // above will actually print the sentence, which also needs the episode
            // number and an airing time.
            showAiring = !media.progressCardStatesAiring,
            modifier = it
        )
    }

    // The reference's "Categories": genres, weighted tags, the Expand control and
    // the collapsible spoiler strip, in one section rather than the two cards
    // genres and tags used to be.
    cardItem(
        key = "categories",
        index = 8,
        entranceKey = revealKey,
        visible = sections.hasCategories
    ) { InfoCategoriesSection(media = media, modifier = it) }

    // Streaming links have their own card above; this is every *other* link
    // AniList files for the title.
    cardItem(
        key = "external_links",
        index = 9,
        entranceKey = revealKey,
        visible = sections.hasExternalLinks
    ) { InfoExternalLinksSection(media = media, modifier = it) }

    // Only added when the fetch landed with something: an empty item still costs
    // the page's `spacedBy` gap. The row is cached per title, so a re-open draws it
    // on the first pass.
    rowItem(
        key = "theme_songs",
        index = 10,
        entranceKey = revealKey,
        visible = themeSongs.isNotEmpty()
    ) { InfoThemeSongsSection(themes = themeSongs, modifier = it) }

    // Titles, Synonyms and Producers are disclosure rows rather than a card of
    // label/value pairs: each opens its own sheet with the complete list, which is
    // what keeps six producers and fifteen synonyms from doubling the page's length.
    cardItem(
        key = "meta_rows",
        index = 11,
        entranceKey = revealKey,
        visible = sections.hasMetaRows
    ) { InfoMetaRowsSection(media = media, modifier = it) }

    // The one section the reference has no equivalent for, and the reason it is
    // kept: an all-time AniList ranking is a fact about this title that nothing
    // else on the page can state.
    cardItem(
        key = "rankings",
        index = 12,
        entranceKey = revealKey,
        visible = sections.hasRankings
    ) { AnimeRankingsSection(media = media, modifier = it) }

    // The three artwork rows are `rowItem` rather than `cardItem`, and that is
    // deliberate: they are not cards, so they draw their own heading inset and
    // their own `LazyRow` content padding, and adding the page inset on top would
    // double it. See `InfoTalent.kt`.
    rowItem(
        key = "cast",
        index = 13,
        entranceKey = revealKey,
        visible = sections.hasCast
    ) { InfoCharactersSection(media = media, onOpenCharacter = onOpenCharacter, modifier = it) }

    rowItem(
        key = "relations",
        index = 14,
        entranceKey = revealKey,
        visible = sections.hasRelations
    ) { InfoRelationsSection(media = media, onOpen = onOpenMedia, modifier = it) }

    rowItem(
        key = "staff",
        index = 15,
        entranceKey = revealKey,
        visible = sections.hasStaff
    ) { InfoStaffSection(media = media, onOpenStaff = onOpenStaff, modifier = it) }

    cardItem(key = "extras", index = 16, entranceKey = revealKey) {
        InfoExtrasCard(media = media, onOpenCover = onOpenCover, modifier = it)
    }
    }
}

/**
 * A section that is a **card**: it takes the page's inset and joins the entrance
 * stagger. The modifier is handed to the content rather than taken by it, because
 * the inset and the stagger are the page's decisions - a section that added its
 * own would double the inset, which is exactly how [PAGE_INSET] came to exist
 * twice in two files.
 *
 * [visible] skips the item entirely rather than drawing nothing, for the reason
 * [infoPageItems] gives: an empty slot is still a gap.
 *
 * `contentType` is what lets the list recycle a slot after a fast fling instead
 * of disposing it: every card shares the same shell (the same `InfoCard` and the
 * same inset), so a scrolled-away card and an arriving one are the same kind of
 * slot to reuse.
 */
internal fun LazyListScope.cardItem(
    key: String,
    index: Int,
    entranceKey: Any? = null,
    visible: Boolean = true,
    content: @Composable (Modifier) -> Unit
) {
    if (!visible) return
    item(key = key, contentType = "info_card") {
        content(sectionPlacement().infoSection(index, entranceKey))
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
internal fun LazyListScope.rowItem(
    key: String,
    index: Int,
    entranceKey: Any? = null,
    visible: Boolean = true,
    content: @Composable (Modifier) -> Unit
) {
    if (!visible) return
    item(key = key, contentType = "info_row") {
        content(sectionPlacement().sectionReveal(index, entranceKey))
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
private fun Modifier.infoSection(index: Int, entranceKey: Any? = null): Modifier =
    padding(horizontal = PAGE_INSET).sectionReveal(index, entranceKey)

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
 * gap whether or not the item's content went on to draw anything (see
 * [infoPageItems]).
 */
internal data class InfoSections(
    val hasMetaRows: Boolean,
    val streamingLinks: List<MediaExternalLink>,
    val hasCategories: Boolean,
    val hasExternalLinks: Boolean,
    val hasProgressCard: Boolean,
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
    hasProgressCard = media.hasProgressCard,
    hasRankings = media.hasRankings,
    hasCast = media.characterList.isNotEmpty(),
    hasRelations = media.relatedMedia.isNotEmpty(),
    hasStaff = media.staffList.isNotEmpty()
)
