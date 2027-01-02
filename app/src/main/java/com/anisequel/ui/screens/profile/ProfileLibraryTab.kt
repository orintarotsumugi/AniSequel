package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.anisequel.ui.components.refresh.AniSequelPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.displayName
import com.anisequel.data.model.withListStatus
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.isManga
import com.anisequel.data.model.matchesTitleQuery
import com.anisequel.data.model.namespaceKey
import com.anisequel.domain.library.releaseYearOf as sharedReleaseYearOf
import com.anisequel.domain.list.ListStatusOption
import com.anisequel.domain.list.ListStatuses
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.screens.library.groupLibraryByStatus
import com.anisequel.ui.screens.library.unclassifiedLibraryEntries
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.LocalMediaCardStyle
import com.anisequel.ui.components.cards.ListOwner
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.MediaPosterCell
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.libraryRating
import com.anisequel.ui.components.cards.PosterSkeletonMosaic
import com.anisequel.domain.card.CardTitlePlacement
import com.anisequel.domain.card.PosterCorner
import com.anisequel.domain.card.metaCornerFor
import com.anisequel.ui.components.cards.toAlignment
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.screens.library.LibraryGroupHeading
import com.anisequel.ui.screens.library.LibraryListRow
import com.anisequel.ui.screens.library.MOSAIC_HERO_EVERY
import com.anisequel.ui.screens.library.LibraryTableHeader
import com.anisequel.ui.screens.library.libraryColumns
import com.anisequel.ui.screens.library.posterBaseAspect
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.LocalLibraryViewMode
import kotlinx.coroutines.launch
import java.util.Locale

/** Which media type the Library is showing. */
enum class LibraryType { ALL, ANIME, MANGA }

/**
 * How the Library is ordered.
 *
 * A grid needs an order the reader chose, because "the order AniList returned"
 * is an implementation detail of a paginated API rather than an answer to
 * anything. It matters most once a status filter is on: 131 completed entries in
 * no meaningful order is a wall, and which one you are looking for depends on
 * whether you are after the newest or the highest rated.
 *
 * [TITLE] is always ascending - "Z-A" would be a sort nobody asks for, and the
 * control that offered it would be busywork.
 */
enum class LibrarySort(val label: String) {
    /**
     * The order AniList returned, which is grouped by list status.
     *
     * This used to be called "Recent" and it was a lie. `MediaListCollection`
     * returns one list per *status group* - all Completed, then all Currently
     * Watching, then all Planning - with no timestamp on an entry and no sort
     * argument in the query. So "Recent" showed a status-grouped blob, and
     * toggling it did nothing at all, because the branch returned the input
     * unchanged.
     *
     * Renamed to say what it is rather than adding a fake date. A sort the user
     * can identify from the result is worth more than a plausible name, and the
     * real recency sort now exists beside it: [UPDATED_AT] reads the entry's own
     * update time, which is the thing "Recent" was pretending to be.
     */
    LIST_ORDER("List order"),

    /**
     * Your own last edit, newest first - "you last updated this on ...".
     *
     * The recency sort that "List order" never was. AniList's list entry carries
     * `updatedAt`: the moment the viewer last changed its progress, score or
     * status, which is the honest answer to "what have I been working on". A title
     * finished this week sits above one added in 2019, whatever status group each
     * happens to arrive in.
     */
    UPDATED_AT("Recently updated"),

    TITLE("A-Z"),
    SCORE("Score"),
    RELEASE_YEAR("Year");

    /** True when this sort has a meaningful ascending/descending direction. */
    val isDirectional: Boolean get() = this != LIST_ORDER
}

/**
 * Applies an ordering, and undoes it when asked for the same order twice.
 *
 * Tapping the active sort toggles its direction, which is the convention every
 * list header shares and the reason the reader does not have to hunt for a
 * separate ascending control. Returns the toggled order.
 */
internal fun toggleSort(current: LibrarySort, currentAscending: Boolean): Pair<LibrarySort, Boolean> =
    when (current) {
        LibrarySort.TITLE -> current to !currentAscending
        LibrarySort.RELEASE_YEAR -> current to !currentAscending
        // Entering Score opens *descending*: highest first. Keeping the previous
        // direction put the lowest-scored entry on top, so the first thing the
        // list showed was the show they liked least.
        LibrarySort.SCORE ->
            if (currentAscending) {
                LibrarySort.SCORE to false
            } else {
                LibrarySort.TITLE to true
            }
        // Same shape as Score: the newest update is the answer somebody sorting by
        // recency came for, so the first tap opens newest-first.
        LibrarySort.UPDATED_AT ->
            if (currentAscending) {
                LibrarySort.UPDATED_AT to false
            } else {
                LibrarySort.TITLE to true
            }
        // List order has no direction to toggle, so the tap moves on instead of
        // appearing to do nothing. Every control that visibly ignores a tap is a
        // control the reader learns to distrust.
        LibrarySort.LIST_ORDER -> LibrarySort.TITLE to true
    }

/**
 * The state a sort opens in when its chip is *selected*.
 *
 * Deliberately separate from [toggleSort], which answers the different question
 * "the reader tapped the sort that is already active". The chip row used to call
 * [toggleSort] for *every* chip, so pressing "Score" while "List order" was
 * active selected "A-Z" - the chip that was pressed and the sort that was applied
 * were different controls. Selecting a chip is not the same gesture as re-tapping
 * the active one.
 */
internal fun selectSort(sort: LibrarySort): Pair<LibrarySort, Boolean> = when (sort) {
    LibrarySort.LIST_ORDER -> LibrarySort.LIST_ORDER to true
    // Newest first: "recently updated" sorted oldest-first would open on the
    // titles the reader has not touched in years.
    LibrarySort.UPDATED_AT -> LibrarySort.UPDATED_AT to false
    LibrarySort.TITLE -> LibrarySort.TITLE to true
    LibrarySort.SCORE -> LibrarySort.SCORE to false
    // Newest release first, which is what "Year" is asked for in practice.
    LibrarySort.RELEASE_YEAR -> LibrarySort.RELEASE_YEAR to false
}

/**
 * Orders entries for display.
 *
 * Pure and separate from the chips so the rule can be pinned: the interesting
 * failure is a score sort that puts unrated entries *above* rated ones, because
 * a null coerced to zero is a perfect score's neighbour and a list of zeroes
 * looks like a list of favourites.
 */
internal fun sortLibrary(
    entries: List<MediaListEntryItem>,
    sort: LibrarySort,
    ascending: Boolean
): List<MediaListEntryItem> {
    val comparator: Comparator<MediaListEntryItem> = when (sort) {
        LibrarySort.LIST_ORDER ->
            // Deliberately untouched. This is the order AniList returned, and
            // the label says so - there is no date on an entry to reorder by,
            // so reversing it would only swap two status groups for two others.
            return entries
        LibrarySort.TITLE -> return sortedTitlesBlanksLast(entries, ascending)
        LibrarySort.SCORE -> return rankedBlanksLast(entries, { it.media.averageScore }, ascending)
        LibrarySort.RELEASE_YEAR -> return rankedBlanksLast(entries, ::releaseYearOf, ascending)
        LibrarySort.UPDATED_AT -> return rankedBlanksLast(entries, { it.updatedAt }, ascending)
    }
    return entries.sortedWith(if (ascending) comparator else comparator.reversed())
}

/**
 * Sorts by a number some entries may not have, putting those entries at the
 * bottom in *both* directions.
 *
 * The obvious spelling is `compareBy { it.value == null }` followed by
 * `.reversed()` for descending, and it is wrong in the way that reads as
 * right: reversing the comparator reverses the flag along with the value, so
 * descending puts every blank at the **top**. A library sorted by score then
 * opens on its unrated titles, which is indistinguishable from a list of
 * favourites - the exact failure the flag was added to prevent.
 *
 * So the flag leaves the comparator. Partitioning keeps the direction's reach
 * over the value and nothing else, and the unrankable are appended afterwards
 * where no direction can reach them.
 */
private fun rankedBlanksLast(
    entries: List<MediaListEntryItem>,
    value: (MediaListEntryItem) -> Int?,
    ascending: Boolean
): List<MediaListEntryItem> {
    val (rankable, blank) = entries.partition { value(it) != null }
    // `Int.MIN_VALUE` is unreachable - every element here has a value - and
    // exists only to give the selector a non-null return type.
    val byValue = compareBy<MediaListEntryItem> { value(it) ?: Int.MIN_VALUE }
    return rankable.sortedWith(if (ascending) byValue else byValue.reversed()) + blank
}

/** Alphabetical titles, with untitled/blank entries at the bottom in both directions. */
private fun sortedTitlesBlanksLast(
    entries: List<MediaListEntryItem>,
    ascending: Boolean
): List<MediaListEntryItem> {
    val (named, blank) = entries.partition {
        it.media.title?.bestTitleOrNull != null
    }
    val byTitle = compareBy<MediaListEntryItem> {
        it.media.title?.bestTitleOrNull?.lowercase(Locale.ROOT).orEmpty()
    }
    return named.sortedWith(if (ascending) byTitle else byTitle.reversed()) + blank
}

/**
 * The year a title first aired or was first published.
 *
 * Delegates to the shared release-year helper so the Library's advanced year
 * filter, its year picker and this sort cannot disagree about an entry.
 */
internal fun releaseYearOf(entry: MediaListEntryItem): Int? = sharedReleaseYearOf(entry)

/**
 * The list buckets the Library can be narrowed to.
 *
 * Dropped and Rewatching are here even though they are less prominent than the
 * rest. AniList records both, an account routinely has entries in both, and a
 * filter row that quietly omitted them would make those entries reachable only
 * under "All" - a list you cannot narrow is a list you cannot finish working
 * through.
 *
 * Every bucket that *is* an AniList status names its [statusToken] and takes its
 * wording from [ListStatuses] rather than spelling the words out again. The chips
 * used to carry their own labels, and they drifted from the entry editor and the
 * Stats tally: the chips said "Paused" and "Planning", the editor said "On-Hold"
 * and "Plan to Watch", so a reader who had just set a status in one place could
 * not find it under that name in the other. `ALL` and `FAVOURITES` are the two
 * chips that are not statuses - one is the absence of a filter, the other is a
 * membership test on a separate connection - so they are the only ones with a
 * label of their own.
 */
enum class LibraryFilter(
    /** The `MediaListStatus` this chip narrows to, or null for the non-status chips. */
    val statusToken: String?,
    /**
     * The label as written for a *reading* list, which is the wording people
     * recognise for both.
     *
     * A manga row labelled "Watching" is the same class of mistake as the one
     * `displayStatusFor` documents on the activity feed: the status is a single
     * enum on AniList and both media types share it, but nobody says they are
     * watching a book. [animeLabel] is the alternative, and
     * [labelFor] picks between them per entry.
     */
    val label: String = ListStatuses.label(statusToken, isManga = true),
    val animeLabel: String = ListStatuses.label(statusToken, isManga = false)
) {
    ALL(null, "All", "All"),
    WATCHING(ListStatuses.CURRENT),
    COMPLETED(ListStatuses.COMPLETED),
    PAUSED(ListStatuses.PAUSED),
    PLANNING(ListStatuses.PLANNING),
    DROPPED(ListStatuses.DROPPED),
    REWATCHING(ListStatuses.REPEATING),
    FAVOURITES(null, "Favourites", "Favourites");

    /** The chip label for a row whose media type is known. */
    fun labelFor(isManga: Boolean): String = if (isManga) label else animeLabel
}

/**
 * Which bucket an entry belongs to, or null when there is none to file it under.
 *
 * The match goes through [ListStatuses.normalize] rather than comparing the raw
 * wire string, because the buckets used to be spelled out here in lower case and
 * compared against `status?.lowercase()`: an entry carrying API v1's `ON_HOLD`, or
 * a cached `WATCHING`, matched no bucket at all and so vanished from every chip
 * while still counting under "All". Normalising folds those aliases onto the six
 * real statuses, and an unknown token still fails to match - it is not filed under
 * its nearest neighbour.
 */
internal fun libraryBucketOf(status: String?): LibraryFilter? =
    ListStatuses.normalize(status)?.let { token -> filterByStatusToken[token] }

private val filterByStatusToken: Map<String, LibraryFilter> =
    LibraryFilter.entries.mapNotNull { filter ->
        filter.statusToken?.let { it to filter }
    }.toMap()

/**
 * How many entries sit in each bucket, within one media type.
 *
 * Computed over the *unfiltered* set on purpose: a count that shrank as you
 * narrowed would make "Completed (0)" appear for a bucket you had merely excluded,
 * which reads as "you have completed nothing" rather than "you are not looking at
 * completed right now".
 */
internal fun libraryCounts(
    entries: List<MediaListEntryItem>,
    favouriteIds: Set<String>
): Map<LibraryFilter, Int> {
    val counts = mutableMapOf<LibraryFilter, Int>()
    counts[LibraryFilter.ALL] = entries.size
    entries.forEach { entry ->
        libraryBucketOf(entry.status)?.let { bucket ->
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
    }
    if (entries.any { it.media.namespaceKey in favouriteIds }) {
        counts[LibraryFilter.FAVOURITES] = entries.count {
            it.media.namespaceKey in favouriteIds
        }
    }
    return counts
}

/**
 * Narrows the library to one media type, one bucket and a search string.
 *
 * Free functions rather than composable state so the rule can be pinned by a unit
 * test. The failure this replaces was not that the filters looked wrong, it was
 * that "Manga" still showed anime because the filter compared the entry's status
 * but never the media's own `type`, and the check only ever ran on the first
 * screenful that happened to be composed.
 *
 * Favourites is a *membership* test rather than a bucket: AniList models a pinned
 * favourite as its own connection, not as a list status, so there is no status
 * string to match. Testing the media id against the ids the profile already holds
 * is also what stops a favourite the person has removed from their list still
 * showing under "Favourites".
 */
internal fun filterLibrary(
    entries: List<MediaListEntryItem>,
    type: LibraryType,
    filter: LibraryFilter,
    favouriteIds: Set<String> = emptySet(),
    query: String = ""
): List<MediaListEntryItem> {
    val trimmed = query.trim()
    return entries.filter { entry ->
        val typeMatches = when (type) {
            LibraryType.ALL -> true
            LibraryType.ANIME -> !entry.media.isManga
            LibraryType.MANGA -> entry.media.isManga
        }
        val filterMatches = when (filter) {
            LibraryFilter.ALL -> true
            LibraryFilter.FAVOURITES -> entry.media.namespaceKey in favouriteIds
            else -> libraryBucketOf(entry.status) == filter
        }
        val queryMatches = entry.media.matchesTitleQuery(trimmed)
        typeMatches && filterMatches && queryMatches
    }
}

/**
 * How far through it a list entry is, in the words that fit the type.
 *
 * "Ep 12/24" for anime and "Ch 142" for manga, because a manga badge reading
 * "Ep 142" is the one inconsistency a person who reads both notices immediately.
 * Returns null when AniList recorded no progress, so a poster is never given a
 * progress badge it does not have.
 */
internal fun libraryProgressLabel(entry: MediaListEntryItem): String? {
    val isManga = entry.media.isManga
    val unit = if (isManga) "Ch" else "Ep"
    val total = if (isManga) entry.media.chapters else entry.media.episodes
    val progress = entry.progress

    if (progress == null) {
        // A completed entry with no progress is the common case, not an edge
        // case: AniList does not fill `progress` from the episode count when a
        // title is marked finished, so `status` becomes "completed" while
        // `progress` stays null. The badge therefore vanished at exactly the
        // moment the person had finished watching something - the one time they
        // most want to see the number.
        //
        // Falling back to the total shows what they actually know ("24/24"),
        // and is only claimed when the entry really is complete.
        val finished = entry.status.equals("completed", ignoreCase = true)
        return if (finished && total != null && total > 0) "$unit $total/$total" else null
    }

    // A rewatch sits at its finished progress while `status` says `REPEATING`, so
    // "24/24" is the badge for a person who is on episode 3 of a show they have
    // already finished once - it says they are done, which is the opposite of what
    // `REPEATING` records. The percentage is the only number that stays true.
    if (entry.status.equals("repeating", ignoreCase = true) && total != null && total > 0) {
        val percent = progress.coerceAtMost(total) * 100 / total
        return "$unit $percent%"
    }

    return if (total != null && total > 0) "$unit $progress/$total" else "$unit $progress"
}

/**
 * The reader's library: every anime and manga on their AniList, as posters.
 *
 * It is the same composable the profile's fourth tab always was - only the page
 * it hangs off moved, from a profile (which could be anybody's) to the app's main
 * bar, where the reader's own things live.
 *
 * ## Posters, not rows
 *
 * A browsable library is a *recognising* task - the person is looking for a title
 * they half-remember, the way the followers grid is a face-recognising task. A
 * row spends a third of the screen on two lines of text to show what a cover
 * already says, and at 271 entries that is the difference between seeing a shelf
 * and reading a list.
 *
 * ## Where the anime comes from
 *
 * Nowhere near the network. The Stats tab already forces the whole anime list to
 * be fetched and chunk-merged, because AniList publishes no aggregate for country
 * of origin, release year, watch year or episode bands - and this screen was
 * discarding all of it the moment it had counted what it needed. The list is now
 * carried in the state, so a tab that browses hundreds of entries costs zero extra
 * requests, which is the whole game while AniList is serving 30 a minute.
 *
 * ## Why manga is fetched but not waited for
 *
 * Manga is the one half nothing else on the screen needed. It is requested the
 * first time somebody filters to it, behind a spinner on that chip, and never
 * again - the repository caches it and the ViewModel refuses a second call.
 *
 * ## Why the title sits *under* the poster
 *
 * Overlaying it on the cover is the obvious design and this app already tried it.
 * [FavouriteMediaRow]'s comment records why it was undone: AniList covers carry
 * the series' own typography, frequently vertical and running to the edges, and a
 * caption on top of that is unreadable - and a gradient under twelve covers at
 * once is a stripe across the screen rather than a shadow. The progress badge
 * survives on the cover because it sits in the top-left corner, which is empty
 * padding on almost every cover; a two-line title does not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileLibraryTab(
    animeEntries: List<MediaListEntryItem>,
    mangaEntries: List<MediaListEntryItem>?,
    favouriteIds: Set<String>,
    isLoadingManga: Boolean,
    /**
     * Whether the anime list is still on its way.
     *
     * The Library reads entries the Stats tab's tallies forced a download for, so
     * it used to inherit two possible states - here, or not yet - and rendered the
     * second as "Nothing in this list yet" over an account with 900 entries. Null
     * entries cannot express the difference, so the flag does. Defaulted because a
     * caller that does not know is a caller whose list is already in hand.
     */
    isAnimeLoading: Boolean = false,
    /**
     * Why the anime list could not be read, or null when it was.
     *
     * Distinct from [isAnimeLoading] on purpose: a list that is still arriving is
     * "counting", and a list that could not be read is "unknown". Rendering the
     * second as the first - or as an empty list - states a fact about the account
     * that nothing established.
     */
    libraryError: String? = null,
    /**
     * Why the manga half could not be read, or null when it was.
     *
     * The on-demand twin of [libraryError]. It is shown only while the Manga
     * filter is selected: the other scopes draw anime entries, and a failure to
     * load a list the reader has not asked for is not their answer.
     */
    mangaError: String? = null,
    onLoadManga: () -> Unit,
    /**
     * Re-asks for the manga half when the reader pulls to refresh.
     *
     * [onLoadManga] is guarded because the type chip calls it on every switch;
     * a refresh needs the fetch even when rows are already in memory, or the
     * manga grid stays at the version the reader pulled to replace. Defaults to
     * the guarded call so a caller that does not refresh manga keeps working.
     */
    onRefreshManga: () -> Unit = onLoadManga,
    /**
     * The grid's own padding, computed by the caller.
     *
     * Not defaulted and not built here: the bottom has to clear the app's main
     * bar - `mainBarClearance` - and only the Library screen knows whether that
     * bar is above it, in the same way the profile's tabs know through their own
     * list padding.
     */
    contentPadding: PaddingValues,
    onOpenDetail: (MediaNode) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The remembered view, resolved one level up.
     *
     * Not defaulted: a caller that forgot it would silently never remember, which
     * looks identical to the bug this whole path exists for. Resolved by the caller -
     * the Library screen's route - rather than here: leaving the route disposes this
     * composable, so a collection living here would re-ask DataStore on every visit.
     * See [RememberedLibraryView].
     */
    remembered: RememberedLibraryView,
    gridState: LazyGridState = rememberLazyGridState(),
    /**
     * Whose list this grid is showing.
     *
     * The reader's own Library page shows their entries and ratings; a borrowed
     * profile list shows somebody else's. Defaulted to THEIRS so existing callers
     * that render another person's list keep their behavior.
     */
    listOwner: ListOwner = ListOwner.THEIRS,
    /**
     * A refresh the reader asked for with the pull gesture.
     *
     * The page had no way to ask for a new list at all: the only refresh lived on
     * the dashboard, so reading the Library after finishing a show meant leaving
     * the page and pulling there. The gesture is the one every scrollable page in
     * this app already uses for the same question, and the profile's refresh bar
     * still carries the progress - this only gives the page a way to start it.
     */
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    /**
     * A media type asked for from outside this page, or null for none.
     *
     * The profile header's Anime/Manga count tiles name the half they count,
     * and a tap there opens this grid (on somebody else's profile) already
     * scoped to it - without this, the tap would land on the remembered type,
     * which for a borrowed list is the ANIME default, and "Manga: 412" would
     * open the anime list. Only the borrowed tab passes it; the reader's own
     * Library page asks through [RememberedLibraryView] instead, which is its
     * adoption effect below. A change here is a switch like the type chip's:
     * the scroll resets with it (see the chip's own comment on why the reset
     * rides the callback/effect that changes the type), and the manga half is
     * fetched by the `LaunchedEffect(type)` under it, as any switch is.
     */
    forcedType: LibraryType? = null
) {
    val scope = rememberCoroutineScope()
    /**
     * The media type, status filter and sort, remembered across visits.
     *
     * All three used to be plain state inside this composable, and that dies with
     * it: a page left from the app's main bar is disposed, exactly as this one was
     * when it was the profile's fourth tab and that screen's `AnimatedContent`
     * animated it away. Only scroll position survived (it is hoisted), so every
     * trip to the profile and back reset a narrowed "Completed, newest first" view
     * to "All, list order" - the reader's decision silently unmade because the
     * state lived somewhere a transition could reach. The type already lived in
     * DataStore; the filter and sort now live beside it.
     *
     * The initializers read the *resolved* remembered view rather than defaults,
     * which is what makes a re-entry start on the reader's own view in the first
     * frame. The four flows used to be collected here instead - one level lower than
     * the disposal - so every visit to the page re-asked DataStore and drew the
     * resolving spinner until the answer came back: a preference that had not changed
     * looked like a load, again and again. See [RememberedLibraryView] for the whole
     * failure.
     *
     * [rememberedTypePending] is now "DataStore has not answered yet", not "the
     * reader has never chosen": this app has no stored answer to distinguish the two,
     * and the old spelling meant an account that never picked a type sat under the
     * spinner forever.
     */
    var choiceMade by rememberSaveable { mutableStateOf(false) }
    // A forced type beats the remembered one from the first frame: the header
    // tap that asked for Manga should not flash the borrowed ANIME default
    // while an effect decides otherwise a frame later.
    var type by rememberSaveable { mutableStateOf(forcedType ?: remembered.type ?: LibraryType.ALL) }
    var filter by rememberSaveable { mutableStateOf(remembered.filter ?: LibraryFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(remembered.sort ?: LibrarySort.LIST_ORDER) }
    var sortAscending by rememberSaveable { mutableStateOf(remembered.sortAscending ?: true) }
    val rememberedTypePending = !remembered.answered

    LaunchedEffect(remembered.type, remembered.filter, remembered.sort, remembered.sortAscending) {
        // Once anything on screen has been chosen, later emissions are echoes of
        // this screen's own writes and applying them would be at best a no-op and
        // at worst a stale value overwriting a newer local one.
        if (choiceMade) return@LaunchedEffect
        // Stays for the one window where the page is already on screen when DataStore
        // answers; every later visit finds the answer in the initializers above.
        remembered.type?.let { stored ->
            // Also the dashboard's "Manga List" shortcut: a type that arrives from
            // outside a tap is still a switch, so the saved position - which
            // belongs to the other list - is not where this one should open.
            if (stored != type) gridState.requestScrollToItem(0)
            type = stored
        }
        remembered.filter?.let { stored -> filter = stored }
        remembered.sort?.let { stored ->
            sort = stored
            // The direction is written in the same edit as the sort, so a stored
            // sort without one cannot come from this app; `?: true` is only a
            // floor for that impossible pair.
            sortAscending = remembered.sortAscending ?: true
        }
    }

    // The header-count counterpart of the adoption effect above, for a type
    // that arrives after this page first composed. Usually the tap that
    // forces a type is also the tap that switches to this tab, so the first
    // composition carries it through the initializer instead; this covers
    // the recomposition where the tab was already alive underneath. Switches
    // and scrolls back to the top exactly as the stored-type adoption does,
    // and marks the choice made so a later DataStore echo cannot argue with
    // an explicit tap.
    LaunchedEffect(forcedType) {
        val asked = forcedType ?: return@LaunchedEffect
        if (asked == type) return@LaunchedEffect
        gridState.requestScrollToItem(0)
        type = asked
        choiceMade = true
    }

    // The type scope decides what the counts describe, so it is applied first and
    // the counts are tallied over that - never over the already-narrowed set.
    val scoped = remember(animeEntries, mangaEntries, type) {
        scopedLibraryEntries(type, animeEntries, mangaEntries)
    }
    val counts = remember(scoped, favouriteIds) { libraryCounts(scoped, favouriteIds) }

    // Only a scope that reads the anime list is waiting on it: a Manga-only view
    // is waiting on its own, separate request, and a spinner for the wrong one
    // would be a second, quieter version of the same lie as the zeroes.
    val awaitingAnime = isAnimeLoading && type != LibraryType.MANGA
    // The failure that belongs to whichever half is on screen. "All" merges both
    // lists, so report whichever scoped fetch failed; manga-only failures matter in
    // ALL because manga titles may be missing from the combined view.
    val scopedError = scopedLibraryError(type, libraryError, mangaError)
    val visible = remember(scoped, type, filter, favouriteIds, query, sort, sortAscending) {
        sortLibrary(
            filterLibrary(scoped, type, filter, favouriteIds, query),
            sort,
            sortAscending
        )
    }
    // The retry has to ask for the half that failed. Calling only the anime
    // refresh on a manga failure left the empty state's new button unable to
    // change what it was looking at.
    val retryScopedFailure = scopedFailureRetry(
        type = type,
        scopedError = scopedError,
        awaitingAnime = awaitingAnime,
        onRefresh = onRefresh,
        onRefreshManga = onRefreshManga
    )
    // The Interface page's Library view applies here too. It used to be read only
    // by the Library page, so choosing "List" or "Shelf" changed that page and
    // nothing on a profile's list. The grouping is the same status order the
    // Library uses, computed once per filtered list.
    val viewMode = LocalLibraryViewMode.current
    val grouped = remember(visible) { groupLibraryByStatus(visible) }
    val unclassified = remember(visible) { unclassifiedLibraryEntries(visible) }
    // Mosaic's wide cells, by key rather than by index: the span lambda and the cell
    // both need the answer, and looking it up with `indexOf` walked the list once per
    // visible poster.
    val heroKeys = remember(visible, viewMode) { mosaicHeroKeys(visible, viewMode) }

    // Switching type replaces the visible list. The scroll reset happens in the
    // type chip's own callback (see `LibraryControls`' `onType`), not here: an
    // effect watching `type` runs on the frame *after* the one that swapped the
    // item set, so the grid laid the new list out at the old list's scroll index
    // and was then jumped - with a spring on every cell, which is why two quick
    // switches left posters drawn across each other and over the page's header.
    LaunchedEffect(type, rememberedTypePending) {
        // Wait for DataStore: `type` starts at ALL while the remembered type is
        // unresolved, so running here on the first frame spent the manga request
        // even when the stored scope was ANIME.
        if (rememberedTypePending) return@LaunchedEffect
        // Manga is fetched on demand. The "All" scope merges anime and manga, so it
        // must ask for manga too; otherwise the combined view silently omits manga
        // titles until the reader visits the Manga filter.
        if (type == LibraryType.MANGA || type == LibraryType.ALL) onLoadManga()
    }

    // Nothing at all until DataStore has answered, because `type` is `ALL` for exactly
    // that window and `ALL` is the list the person chose to avoid remembering a
    // narrower type for. Drawn **instead of** the grid, not beside it: the old spinner
    // was one item on top of a grid already drawn in the default view, so a remembered
    // "Manga" flashed every anime entry before the answer landed - and because "not
    // answered" and "never chosen" looked identical, an account that had never picked
    // a type sat under it forever. It is one brief window per visit to the page now,
    // and a spinner rather than an empty state because an empty grid would be
    // indistinguishable from the account having no library.
    if (rememberedTypePending) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(vertical = 48.dp)
                .testTag("library_resolving_type"),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(30.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }
        return
    }

    // The refresh indicator is drawn over the grid rather than above it, so
    // pulling does not move the posters the reader is looking at - the same rule
    // the dashboard follows. `modifier` moves to the wrapper; the grid keeps its
    // own fill so the two cannot disagree about the available height.
    AniSequelPullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { refreshVisibleHalves(type, onRefresh, onRefreshManga) },
        modifier = modifier.fillMaxSize()
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // The mode's own column count, narrowed only where the mode asks for a
    // compact wall; the width comes from the constraint rather than from the
    // device, so a split-screen window gets the same honest answer as a phone.
    // Not sized by the card design: the view mode owns the grid on a profile for
    // the same reason it does on the Library, and a card size that changed it would
    // be the card design overriding the view the reader picked.
    // The grid's own side inset, not a guessed 32dp: the Library page sits on
    // the page padding while this grid's caller decides its insets.
    val layoutDirection = LocalLayoutDirection.current
    val horizontalPadding = contentPadding.calculateStartPadding(layoutDirection) +
        contentPadding.calculateEndPadding(layoutDirection)
    val columns = libraryColumns(
        mode = viewMode,
        width = maxWidth,
        horizontalPadding = horizontalPadding
    )
    // A fresh lazy layout per media type, for the reason `NovaLibraryGrid` records
    // beside the same block: the lazy layout keeps per-key animation and
    // measurement state, and a type switch removes every key it was about. One
    // layout handed a different list drew the outgoing posters over the incoming
    // cells and left rows at offsets that belonged to the other list.
    key(type) {
        LazyVerticalGrid(
            // `Fixed` rather than `Adaptive`, for the reason the followers grid is:
            // the grid must not reflow when the window changes, because the person's
            // scroll position would no longer be the entry they were looking at.
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .testTag("library_grid"),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "library_controls", contentType = "controls") {
                LibraryControls(
                    type = type,
                    filter = filter,
                    counts = counts,
                    scopeSize = scoped.size,
                    scopeIsManga = type == LibraryType.MANGA,
                    sort = sort,
                    sortAscending = sortAscending,
                    onSortChange = { nextSort, nextAscending ->
                        choiceMade = true
                        sort = nextSort
                        sortAscending = nextAscending
                        scope.launch {
                            remembered.preferences.setSort(nextSort.name, nextAscending)
                        }
                    },
                    isLoadingManga = isLoadingManga,
                    query = query,
                    onType = { chosen ->
                        choiceMade = true
                        type = chosen
                        // Reset here, with the data change, so the grid's next measure
                        // pass lays the new list out at the top instead of at the old
                        // list's index. `requestScrollToItem` is not a coroutine, so a
                        // second tap cannot cancel it, and it applies to the same frame
                        // that swaps the items rather than one later.
                        gridState.requestScrollToItem(0)
                        // Recorded on the tap, not on a save button: the memory is
                        // there so they are not asked again, and asking them to
                        // confirm the choice would defeat it.
                        query = ""
                        scope.launch { remembered.preferences.setType(chosen.name) }
                    },
                    onFilter = { chosen ->
                        choiceMade = true
                        filter = chosen
                        scope.launch { remembered.preferences.setFilter(chosen.name) }
                    },
                    onQueryChange = { query = it }
                )
            }

            libraryContentItems(
                visible = visible,
                animeEntries = animeEntries,
                grouped = grouped,
                unclassified = unclassified,
                viewMode = viewMode,
                type = type,
                listOwner = listOwner,
                favouriteIds = favouriteIds,
                heroKeys = heroKeys,
                columns = columns,
                awaitingAnime = awaitingAnime,
                isLoadingManga = isLoadingManga,
                mangaEntries = mangaEntries,
                scopedError = scopedError,
                retryScopedFailure = retryScopedFailure,
                query = query,
                filter = filter,
                onOpenDetail = onOpenDetail
            )
        }
    }
    }
    }
}

/** The type scope decides what the counts describe, so it is applied before filtering. */
private fun scopedLibraryEntries(
    type: LibraryType,
    animeEntries: List<MediaListEntryItem>,
    mangaEntries: List<MediaListEntryItem>?
): List<MediaListEntryItem> = when (type) {
    LibraryType.ANIME -> animeEntries
    LibraryType.MANGA -> mangaEntries.orEmpty()
    LibraryType.ALL -> animeEntries + mangaEntries.orEmpty()
}

/** The failure that belongs to whichever half the selected type draws. */
private fun scopedLibraryError(
    type: LibraryType,
    libraryError: String?,
    mangaError: String?
): String? = when {
    type == LibraryType.MANGA -> mangaError
    type == LibraryType.ALL -> libraryError ?: mangaError
    else -> libraryError
}

private fun mosaicHeroKeys(
    visible: List<MediaListEntryItem>,
    viewMode: LibraryViewMode
): Set<String> =
    if (viewMode != LibraryViewMode.MOSAIC) {
        emptySet()
    } else {
        visible.filterIndexed { index, _ -> index % MOSAIC_HERO_EVERY == 0 }
            .map { it.media.namespaceKey }
            .toSet()
    }

/**
 * Everything the grid draws below its controls: pending notes, the failure note,
 * the empty state or the selected view mode. Extracted from [ProfileLibraryTab]
 * so the screen keeps the state and this keeps the layout branches.
 */
private fun LazyGridScope.libraryContentItems(
    visible: List<MediaListEntryItem>,
    animeEntries: List<MediaListEntryItem>,
    grouped: List<Pair<ListStatusOption, List<MediaListEntryItem>>>,
    unclassified: List<MediaListEntryItem>,
    viewMode: LibraryViewMode,
    type: LibraryType,
    listOwner: ListOwner,
    favouriteIds: Set<String>,
    heroKeys: Set<String>,
    columns: Int,
    awaitingAnime: Boolean,
    isLoadingManga: Boolean,
    mangaEntries: List<MediaListEntryItem>?,
    scopedError: String?,
    retryScopedFailure: (() -> Unit)?,
    query: String,
    filter: LibraryFilter,
    onOpenDetail: (MediaNode) -> Unit
) {
    if (awaitingAnime) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "library_pending", contentType = "state") {
            PendingDataNote("Still fetching this list - these counts are not final yet")
        }
    }
    if (type == LibraryType.ALL && isLoadingManga && mangaEntries == null) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "library_pending_manga", contentType = "state") {
            PendingDataNote("Still fetching manga titles for the combined list")
        }
    }

    // A failed fetch, said plainly, in place of "nothing here".
    //
    // These two were the same message for every account whose list could not be
    // read - a private list, a rate limit, a dropped connection all produced
    // "Nothing in this list yet" and chips reading (0), which is the app
    // asserting the one thing it has the least evidence for. The counts below
    // are still zeroes for the same reason and are not faked here.
    if (shouldShowLibraryError(scopedError, awaitingAnime, visible.isNotEmpty())) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "library_error", contentType = "state") {
            PendingDataNote(
                "Couldn't load this list - $scopedError. Your bio, " +
                    "favourites and stats are still here.",
                // A failure is an answer. Drawn with the default this spun a
                // loader beside the message, promising a result that had already
                // arrived and *was* the failure.
                busy = false
            )
        }
    }

    if (visible.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "library_empty", contentType = "state") {
            LibraryEmptyState(
                type = type,
                isLoadingManga = isLoadingManga,
                awaitingAnime = awaitingAnime,
                animeEntries = animeEntries,
                columns = columns,
                scopedError = scopedError,
                retryScopedFailure = retryScopedFailure,
                query = query,
                filter = filter
            )
        }
    } else {
        when (viewMode) {
            LibraryViewMode.TABLE -> {
                item(
                    span = { GridItemSpan(maxLineSpan) },
                    key = "library_table_header",
                    contentType = "controls"
                ) {
                    // `columns` is one in this mode, so the header spans the
                    // single table column and its labels sit above the same
                    // trailing numbers every row draws.
                    LibraryTableHeader()
                }
                items(
                    items = visible,
                    key = { it.media.namespaceKey },
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "library_table_row" }
                ) { entry ->
                    LibraryListRow(
                        entry = entry,
                        detailed = true,
                        owner = listOwner,
                        onClick = { onOpenDetail(entry.media.withListStatus(entry.status)) },
                        modifier = animateLibraryItem()
                    )
                }
            }
            LibraryViewMode.LIST -> {
                items(
                    items = visible,
                    key = { it.media.namespaceKey },
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "library_list_row" }
                ) { entry ->
                    LibraryListRow(
                        entry = entry,
                        owner = listOwner,
                        onClick = { onOpenDetail(entry.media.withListStatus(entry.status)) },
                        modifier = animateLibraryItem()
                    )
                }
            }
            LibraryViewMode.GROUPED -> {
                grouped.forEach { (option, entries) ->
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "library_group_${option.apiValue}",
                        contentType = "header"
                    ) {
                        LibraryGroupHeading(
                            label = option.labelFor(type == LibraryType.MANGA),
                            count = entries.size,
                            modifier = animateLibraryItem()
                        )
                    }
                    items(
                        items = entries,
                        key = { it.media.namespaceKey },
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "library_grouped_row" }
                    ) { entry ->
                        LibraryListRow(
                            entry = entry,
                            owner = listOwner,
                            onClick = { onOpenDetail(entry.media.withListStatus(entry.status)) },
                            modifier = animateLibraryItem()
                        )
                    }
                }
                if (unclassified.isNotEmpty()) {
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "library_group_other",
                        contentType = "header"
                    ) {
                        LibraryGroupHeading(
                            label = "Other",
                            count = unclassified.size,
                            modifier = animateLibraryItem()
                        )
                    }
                    items(
                        items = unclassified,
                        key = { it.media.namespaceKey },
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "library_grouped_row" }
                    ) { entry ->
                        LibraryListRow(
                            entry = entry,
                            owner = listOwner,
                            onClick = { onOpenDetail(entry.media.withListStatus(entry.status)) },
                            modifier = animateLibraryItem()
                        )
                    }
                }
            }
            LibraryViewMode.GROUPED_COVERS -> {
                // The same headings the row grouping draws, over the grid the reader
                // chose. Drawn with the profile's own poster cell rather than the
                // Library's: the cell is what carries the owner's rating and the
                // favourite mark on this page.
                grouped.forEach { (option, entries) ->
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "library_group_covers_${option.apiValue}",
                        contentType = "header"
                    ) {
                        LibraryGroupHeading(
                            label = option.labelFor(type == LibraryType.MANGA),
                            count = entries.size,
                            modifier = animateLibraryItem()
                        )
                    }
                    items(
                        items = entries,
                        key = { it.media.namespaceKey },
                        contentType = { "library_group_covers" }
                    ) { entry ->
                        LibraryPoster(
                            entry = entry,
                            owner = listOwner,
                            isFavourite = entry.media.namespaceKey in favouriteIds,
                            modifier = Modifier
                                .widthIn(max = ProfileMaxContentWidth)
                                .fillMaxWidth()
                                .then(animateLibraryItem()),
                            onClick = {
                                onOpenDetail(entry.media.withListStatus(entry.status))
                            }
                        )
                    }
                }
                if (unclassified.isNotEmpty()) {
                    item(
                        span = { GridItemSpan(maxLineSpan) },
                        key = "library_group_covers_other",
                        contentType = "header"
                    ) {
                        LibraryGroupHeading(
                            label = "Other",
                            count = unclassified.size,
                            modifier = animateLibraryItem()
                        )
                    }
                    items(
                        items = unclassified,
                        key = { it.media.namespaceKey },
                        contentType = { "library_group_covers" }
                    ) { entry ->
                        LibraryPoster(
                            entry = entry,
                            owner = listOwner,
                            isFavourite = entry.media.namespaceKey in favouriteIds,
                            modifier = Modifier
                                .widthIn(max = ProfileMaxContentWidth)
                                .fillMaxWidth()
                                .then(animateLibraryItem()),
                            onClick = {
                                onOpenDetail(entry.media.withListStatus(entry.status))
                            }
                        )
                    }
                }
            }
            else -> {
                items(
                    items = visible,
                    // The namespace and the id, because this grid is the merged one:
                    // `animeEntries + mangaEntries` under the ALL scope, and the two
                    // namespaces share their numbers. Two rows claiming one key is not a
                    // duplicated badge, it is the lazy layout failing on a duplicate key.
                    key = { it.media.namespaceKey },
                    span = { entry ->
                        if (entry.media.namespaceKey in heroKeys) {
                            GridItemSpan(maxLineSpan)
                        } else {
                            GridItemSpan(1)
                        }
                    },
                    contentType = { "library_${viewMode.storageValue}" }
                ) { entry ->
                    LibraryPoster(
                        entry = entry,
                        owner = listOwner,
                        isFavourite = entry.media.namespaceKey in favouriteIds,
                        // The mode answers whether a caption is printed, the same
                        // property the Nova library grid and both Settings previews
                        // read - Shelf and Cover wall are the caption-free modes.
                        showTitle = viewMode.showsCaption,
                        hero = entry.media.namespaceKey in heroKeys,
                        wide = viewMode.usesWideStill,
                        large = viewMode == LibraryViewMode.CARDS,
                        modifier = Modifier
                            .widthIn(max = ProfileMaxContentWidth)
                            .fillMaxWidth()
                            // Filtering, sorting and searching all rewrite this grid in
                            // place, so without this every poster jumped to its new cell
                            // on the frame the choice was made. `animateItem` slides the
                            // survivors on the spatial spring and fades the ones the new
                            // filter removed, which is what makes a filter feel like a
                            // rearrangement rather than a redraw. Spring tokens, not
                            // durations, for the reason the rest of the app uses them.
                            .then(animateLibraryItem()),
                        onClick = { onOpenDetail(entry.media.withListStatus(entry.status)) }
                    )
                }
            }
        }
    }
}


/** The list's empty, pending or failed state, with one place for its copy. */
@Composable
private fun LibraryEmptyState(
    type: LibraryType,
    isLoadingManga: Boolean,
    awaitingAnime: Boolean,
    animeEntries: List<MediaListEntryItem>,
    columns: Int,
    scopedError: String?,
    retryScopedFailure: (() -> Unit)?,
    query: String,
    filter: LibraryFilter
) {
    LibraryEmpty(
        isLoading = ((type == LibraryType.MANGA || type == LibraryType.ALL) && isLoadingManga) ||
            (awaitingAnime && animeEntries.isEmpty()),
        columns = columns,
        // A failed fetch is not an empty list. Saying "nothing here"
        // when the truth is "we could not read it" is the false answer
        // this whole path exists to stop.
        failedMessage = if (scopedError != null && !awaitingAnime) {
            "Couldn't load this list - $scopedError"
        } else {
            null
        },
        onRetry = retryScopedFailure,
        query = query,
        // A status or favourites chip narrows the list even when the
        // search box is empty, so the empty state has to say that
        // rather than claiming the whole list is empty.
        isFiltered = filter != LibraryFilter.ALL
    )
}

/**
 * The list animation every Library row and poster shares.
 *
 * It was copied into five call sites and missing from a sixth - the rows under the
 * "Other" heading, which snapped into place while the groups above them slid - which
 * is what five copies of one set of spring tokens produces. One definition instead of
 * six, and the sixth cannot be forgotten again.
 *
 * Call it as `animateLibraryItem()`, not `Modifier.animateLibraryItem()`: this is a
 * top-level extension, so its only receiver is the grid item scope, and writing a
 * `Modifier` in front of it asks for a `LazyGridItemScope` receiver of type `Modifier`
 * and does not compile. That is not a style point - it was written the other way, it
 * failed CI's Kotlin compile at all four call sites, and the fix is the bare call.
 */
private fun LazyGridItemScope.animateLibraryItem(): Modifier = Modifier.animateItem(
    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
)

@Composable
private fun LibraryControls(
    type: LibraryType,
    filter: LibraryFilter,
    counts: Map<LibraryFilter, Int>,
    /** Size of the current type scope, so the search row can decide for itself. */
    scopeSize: Int,
    /**
     * Whether the current scope is manga, so the filter chips can say "Reading"
     * rather than "Watching". Under "All" the chips are worded for anime, because
     * that is the majority of any list and the alternative would mislabel every
     * manga row above it.
     */
    scopeIsManga: Boolean,
    sort: LibrarySort,
    sortAscending: Boolean,
    onSortChange: (LibrarySort, Boolean) -> Unit,
    isLoadingManga: Boolean,
    query: String,
    onType: (LibraryType) -> Unit,
    onFilter: (LibraryFilter) -> Unit,
    onQueryChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryType.entries.forEach { option ->
                val selected = option == type
                ExpressiveStateChip(
                    label = when {
                        option != LibraryType.MANGA -> option.name
                            .lowercase(java.util.Locale.ROOT)
                            .replaceFirstChar { it.uppercase(java.util.Locale.ROOT) }
                        isLoadingManga && selected -> "Loading..."
                        else -> "Manga"
                    },
                    selected = selected,
                    onClick = { onType(option) },
                    // 44dp, the floor the rest of this app's chips and icon buttons
                    // use: the filter row under it already had it, and these two rows
                    // were left at 40 - the type chip a reader hits to load a whole
                    // manga list is the last control that should need aiming.
                    minTouchTargetHeight = 48.dp,
                    modifier = Modifier.testTag("library_type_${option.name.lowercase(java.util.Locale.ROOT)}")
                )
            }
        }

        // Search only earns its row on a list long enough to need one. It is the
        // fastest route to a half-remembered title, and useless on nine entries.
        if (scopeSize > SEARCH_THRESHOLD) {
            LibrarySearchField(query = query, onQueryChange = onQueryChange)
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LibraryFilter.entries, key = { it.name }, contentType = { "filter_option" }) { option ->
                val count = counts[option] ?: 0
                ExpressiveStateChip(
                    label = "${option.labelFor(scopeIsManga)} ($count)",
                    selected = option == filter,
                    onClick = { onFilter(option) },
                    minTouchTargetHeight = 48.dp,
                    modifier = Modifier.testTag("library_filter_${option.name.lowercase(java.util.Locale.ROOT)}")
                )
            }
        }

        // Sort sits on its own row rather than in the filter row, because it
        // answers a different question: the filters say *which* entries, this
        // says *in what order*. Under 12 entries the order is obvious without
        // being asked for.
        if (scopeSize > SEARCH_THRESHOLD) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Sort",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // A scrolling row rather than a plain one. There are five sorts
                // now and "Recently updated" is a long label; laid out edge to
                // edge they overflowed the screen and the last chip was simply
                // unreachable.
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LibrarySort.entries, key = { it.name }, contentType = { "sort_option" }) { option ->
                        val active = option == sort
                        ExpressiveStateChip(
                            // The direction icon is only on the chip that is
                            // already active, so it cannot contradict itself: the
                            // chip you did not touch has no direction to show. It
                            // used to be drawn on every directional chip, which
                            // claimed each one would sort the way the current sort
                            // does. It is a vector rather than a text arrow so a
                            // screen reader never announces the glyph.
                            label = option.label,
                            icon = if (active && option.isDirectional) {
                                if (sortAscending) {
                                    AppVectorIcons.SortAscending
                                } else {
                                    AppVectorIcons.SortDescending
                                }
                            } else {
                                null
                            },
                            selected = active,
                            onClickLabel = if (active && option.isDirectional) {
                                "Reverse ${option.label} order"
                            } else {
                                "Sort by ${option.label}"
                            },
                            // Selecting a chip is not the same gesture as re-tapping
                            // the active one. Every chip used to call `toggleSort`
                            // with the *current* sort, so pressing "Score" while
                            // "List order" was active selected "A-Z" - the chip
                            // pressed and the sort applied were different controls.
                            onClick = {
                                val next = if (active) {
                                    toggleSort(sort, sortAscending)
                                } else {
                                    selectSort(option)
                                }
                                onSortChange(next.first, next.second)
                            },
                            // 44dp for the same reason the type chip above says.
                            minTouchTargetHeight = 48.dp,
                            modifier = Modifier.testTag("library_sort_${option.name.lowercase(java.util.Locale.ROOT)}")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Above this many entries the search field appears.
 *
 * Twelve is not arbitrary in the sense that matters: below it, scrolling reaches
 * the end faster than typing does, and a field that takes two thirds of a screen
 * to find something in the first row is in the way.
 */
private const val SEARCH_THRESHOLD = 12

@Composable
private fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    // The filter is live, so there is nothing to submit; the action key's job is
    // to put the keyboard away and give the list back its screen space. Left as
    // the default it did neither, and the field kept focus until something else
    // was tapped.
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_search_input"),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        placeholder = {
            Text(
                text = "Search this list...",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        leadingIcon = {
            Icon(
                imageVector = AppVectorIcons.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                androidx.compose.material3.IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = AppVectorIcons.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        shape = ExpressiveShapes.pill,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

/**
 * One poster, placed by the reader's chosen card style.
 *
 * The layout lives in [MediaPosterCell], shared with the Library grid and with the
 * picker's own preview, so the three cannot each draw a different idea of the same
 * style. What stays here is what only the Library has: the progress count,
 * the favourite mark, and the format line a card falls back to when there is no
 * rating to show.
 *
 * The progress pill moves corner when the style puts the rating where it used to
 * sit - see [metaCornerFor]. Two capsules stacked in one corner is not a layout, and
 * the one that disappears is the number the reader was scanning for. The favourite
 * mark is the second badge with that problem: it lives in the top-end corner, which is
 * exactly where two styles put the pill, so the two share that corner as one row there
 * rather than drawing over each other.
 */
@Composable
private fun LibraryPoster(
    entry: MediaListEntryItem,
    /**
     * Whose rating the poster prints.
     *
     * Passed in rather than assumed - see [libraryRating]. It used to be hardcoded to
     * [ListOwner.THEIRS] here, so the same grid drew the list owner's score on this tab
     * (correct) and on the reader's own Library page (where the settings say to show
     * the community average, and the card the reader taps into shows that instead). Two
     * surfaces disagreeing about one number is the failure [ListOwner] exists to stop.
     */
    owner: ListOwner,
    isFavourite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Cover wall hides the caption. It still draws the same cell, because the
     * artwork, its tint and the chosen card style are what that mode is for - only
     * the repeated name is removed.
     */
    showTitle: Boolean = true,
    /**
     * Mosaic's full-width cell, drawn landscape.
     *
     * The mode owns its arrangement - it already owns the columns and the caption
     * policy - so the wide tile's proportion belongs to it rather than to the card
     * design, which would stretch a full-width poster to twice the height of a phone
     * screen.
     */
    hero: Boolean = false,
    /**
     * Spotlight's wide still: one per row, at the Library's own landscape shape.
     *
     * Without this the profile page drew the new mode as a single 2:3 poster per
     * row - a column of posters twice the height of the screen, which is the shape
     * the mode is defined against.
     */
    wide: Boolean = false,
    /**
     * Big cards' roomier proportion. Hero and wide cells keep the mode's own
     * landscape shape regardless, through [posterBaseAspect].
     */
    large: Boolean = false
) {
    val media = entry.media
    val interactionSource = remember { MutableInteractionSource() }
    val design = LocalCardDesign.current
    val style = LocalMediaCardStyle.current
    val title = media.displayName
    // A list entry carries the *owner's* score when AniList returns one, which is the
    // number that matters on somebody else's profile. It used to be preferred here
    // unconditionally while the reader's own grid showed the community average only, so
    // the same poster said two different things depending on whose page it was on; the
    // shared helper now makes both answer to the reader's switches, and an unrated entry
    // still falls back to the average so a poster never loses its only number.
    val score = libraryRating(entry, owner)

    Column(
        modifier = modifier
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("library_poster")
    ) {
        MediaPosterCell(
            // The same poster source the Library draws: this is somebody else's card,
            // but it is still a card.
            coverUrl = cardPosterUrl(media),
            coverColor = media.coverImage?.color.toCoverColorOrNull(),
            title = title,
            score = score,
            style = style,
            titleVisible = showTitle,
            // The same base aspect the Library grid passes: MediaPosterCell
            // applies the card design's cover bias once, in one place.
            aspect = posterBaseAspect(hero, wide, large, design),
            modifier = Modifier.fillMaxWidth(),
            overlay = {
                val progress: String? = libraryProgressLabel(entry)
                val metaCorner = metaCornerFor(style)
                // The pill and the heart are both this surface's own marks, and a style
                // can park the pill in the top-end corner (see [metaCornerFor]: MODERN and
                // STAMP both do, because their rating owns the top-start one). The heart
                // was drawn at top-end unconditionally, so on those two styles it sat on
                // top of the progress number - two overlays in one corner, which is the
                // collision `metaCornerFor` exists to prevent, reintroduced by the badge
                // that did not go through it. They share the corner as one row instead:
                // the pill keeps the number it was drawn for and the heart moves beside it.
                val heartSharesCorner = isFavourite && progress != null &&
                    metaCorner == PosterCorner.TOP_END
                if (heartSharesCorner) {
                    Row(
                        modifier = Modifier
                            .align(metaCorner.toAlignment())
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LibraryFavouriteMark()
                        LibraryProgressPill(progress, isManga = entry.media.isManga)
                    }
                } else {
                    progress?.let { label ->
                        Box(
                            modifier = Modifier
                                .align(metaCorner.toAlignment())
                                .padding(5.dp)
                        ) {
                            LibraryProgressPill(label, isManga = entry.media.isManga)
                        }
                    }
                    if (isFavourite) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                        ) {
                            LibraryFavouriteMark()
                        }
                    }
                }
            }
        )

        // The format line, which is what this card drew under a poster when there was
        // no rating to put there. Only when it says something the title does not: a
        // second title-shaped string under a poster in a grid is the poster repeated,
        // not information.
        // The format line lives under the caption. With the caption hidden there is
        // no "under" for it to belong to, and Cover only promised no repeated label;
        // it was still drawing "TV" beneath a captionless poster, which read as a
        // stray fragment rather than as a card style.
        if (showTitle && design.showTitles && score == null &&
            style.titlePlacement != CardTitlePlacement.HIDDEN
        ) {
            val format = media.formatLabel.takeIf { it.isNotBlank() }
            if (format != null && !title.contains(format, ignoreCase = true)) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = format,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * The watched/chapter count on a poster: the one number a Library grid draws per row.
 *
 * Extracted so the favourite mark beside it (see [LibraryPoster]) can be laid out in the
 * same corner without a second copy of this capsule.
 */
@Composable
private fun LibraryProgressPill(label: String, isManga: Boolean) {
    Row(
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            // Opaque enough to read a number over a pale cover, and
            // translucent enough that the artwork still shows through.
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            // A chapter count does not get a play triangle: see
            // [com.anisequel.ui.components.AppVectorIcons.ChapterProgress].
            imageVector = if (isManga) AppVectorIcons.ChapterProgress else AppVectorIcons.Play,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(9.dp)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}

/** The pinned-favourite mark. See [LibraryProgressPill] for why it is its own composable. */
@Composable
private fun LibraryFavouriteMark() {
    Icon(
        imageVector = AppVectorIcons.FavouriteAnime,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.size(16.dp)
    )
}

/**
 * Pull-to-refresh refreshes the half the current type is showing. Anime always
 * had this path; a manga pull used to return from the guarded loader and leave
 * the grid it was pulled to replace unchanged.
 */
private fun refreshVisibleHalves(
    type: LibraryType,
    onRefresh: () -> Unit,
    onRefreshManga: () -> Unit
) {
    onRefresh()
    if (type == LibraryType.MANGA || type == LibraryType.ALL) onRefreshManga()
}

/**
 * True when the scoped failure belongs in the list as a notice.
 *
 * An empty failed grid draws its own failure card; showing this note there as
 * well was the same reason twice, and the card is the one with the retry.
 */
private fun shouldShowLibraryError(
    scopedError: String?,
    awaitingAnime: Boolean,
    hasRows: Boolean
): Boolean = scopedError != null && !awaitingAnime && hasRows

/**
 * The callback an empty failed grid should offer, or null when it has nothing
 * to retry. The half selected by [type] decides which fetch is asked for again;
 * the combined view asks for both because either half may be the missing one.
 */
private fun scopedFailureRetry(
    type: LibraryType,
    scopedError: String?,
    awaitingAnime: Boolean,
    onRefresh: () -> Unit,
    onRefreshManga: () -> Unit
): (() -> Unit)? {
    if (scopedError == null || awaitingAnime) return null
    return when (type) {
        LibraryType.MANGA -> onRefreshManga
        LibraryType.ALL -> {
            {
                onRefresh()
                onRefreshManga()
            }
        }
        LibraryType.ANIME -> onRefresh
    }
}

@Composable
private fun LibraryEmpty(
    isLoading: Boolean,
    /** The column count the grid is using, so the waiting posters line up with it. */
    columns: Int,
    query: String,
    /** Why the list could not be read, or null when it was. Never both empty and failed. */
    failedMessage: String? = null,
    /** Retries the list that failed, or null when there is nothing to retry. */
    onRetry: (() -> Unit)? = null,
    /** True when a status/favourite chip is excluding entries as well as (or instead of) text. */
    isFiltered: Boolean = false
) {
    if (isLoading) {
        // A grid that is waiting for its list is waiting for posters, so it holds the
        // grid's own shape open - at the column count it is about to use - rather than
        // drawing one spinner on an empty page. One shimmer clock for the whole
        // mosaic; `rememberShimmerPhase` already stops it when the screen is not
        // resumed or the reader asked for instant motion.
        //
        // Only the poster modes: a table, a list or a grouped view waits in rows, and
        // a mosaic of 2:3 posters is not the shape of a one-column row. Those keep the
        // indicator, and `columns` is the modes' own answer about which one they are.
        if (columns > 1) {
            PosterSkeletonMosaic(
                columns = columns,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp)
                    .testTag("library_skeleton")
            )
        } else {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ExpressiveLoadingIndicator(
                    modifier = Modifier.size(30.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val failed = failedMessage != null
        val searched = query.isNotBlank()
        val narrowed = searched || isFiltered
        ExpressiveEmptyOrb(
            icon = when {
                failed -> AppVectorIcons.Info
                // A plain empty list is a list; a search or a filter that
                // matched nothing is a search. The two used to share this orb
                // with the Activity tab's comment bubble, so "empty list" looked
                // like three different states across one screen.
                narrowed -> AppVectorIcons.Search
                else -> AppVectorIcons.List
            },
            containerColor = AniSequelTheme.statusColors.infoContainer,
            iconTint = AniSequelTheme.statusColors.info
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            // A failed read is never "nothing here". These are different facts
            // about the account and only one of them is a thing about the person,
            // so they are different sentences.
            text = when {
                failed -> failedMessage
                searched -> "No matches for \"$query\""
                isFiltered -> "No titles match these filters"
                else -> "Nothing in this list yet"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        // A failed empty grid used to have no control on it: the only refresh
        // was a gesture over a page that had nothing to pull, and the top bar
        // belongs to the whole profile. This retries the half that failed.
        if (failed) {
            onRetry?.let { retry ->
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = retry) {
                    Text("Try again")
                }
            }
        }
    }
}
