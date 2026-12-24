package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.repository.AniThemes
import com.anisequel.data.repository.ThemeSongsFetch
import com.anisequel.data.repository.themeSongsEligible

/**
 * The rail's load, in the four states it can actually be in.
 *
 * [Loading] is distinct from [Loaded] with no cards: one is "still asking", the
 * other is "AnimeThemes has none here", and a rail that drew both as absent was
 * the reason a slow request looked exactly like a title with no themes. [Failed]
 * is distinct from both so the failure can offer a retry instead of a hole.
 */
@Immutable
internal sealed interface ThemeSongsState {
    data object NotApplicable : ThemeSongsState
    data object Loading : ThemeSongsState

    /**
     * The themes, with how the answer was reached.
     *
     * [isStale] is the cached answer past its freshness window (shown while
     * the refresh runs, kept if it fails); [refreshFailed] says that refresh
     * was attempted and missed, so the section can say so without swapping
     * working themes for an error panel. Both ride along because the old
     * four states could not tell "fresh", "stale but present" and "kept
     * after a failed refresh" apart, and the rail guessed wrong at all
     * three.
     */
    data class Loaded(
        val themes: List<AnimeTheme>,
        val isStale: Boolean = false,
        val refreshFailed: Boolean = false,
        /**
         * The answer arrived with GraphQL errors that may have swallowed
         * themes: shown, but never masquerading as the complete list the
         * cache holds for seven days. The heading says so.
         */
        val isPartial: Boolean = false
    ) : ThemeSongsState

    data object Failed : ThemeSongsState
}

/**
 * Whether the rail has anything to draw, including its own waiting and failure.
 *
 * Loading and Failed both keep the slot: one has a skeleton to draw, the other a
 * retry, and collapsing either before the answer arrives is the page jump this
 * state exists to avoid. A settled empty answer is still absent, because there is
 * no card to draw.
 */
internal fun ThemeSongsState.hasThemeRail(): Boolean = when (this) {
    ThemeSongsState.NotApplicable -> false
    ThemeSongsState.Loading, ThemeSongsState.Failed -> true
    is ThemeSongsState.Loaded -> themes.isNotEmpty()
}

/**
 * The load plus the one action the rail can take on it.
 *
 * A stable object rather than a bare [ThemeSongsState] because the retry has to
 * re-run the effect, and the section has to be skippable while the rest of the
 * page recomposes: an interface with a lambda field would be read as unstable and
 * redraw the whole rail on every scroll-derived frame.
 */
@Immutable
internal data class ThemeSongsUiState(
    val state: ThemeSongsState,
    /**
     * The title this load belongs to, stable across a cache revalidation.
     *
     * The section keys its open-sheet state on this, not on the themes list:
     * [state] is replaced wholesale when the network answer lands over a
     * cached paint, and keying on that list closed an open browser/detail
     * sheet (and cleared the filter and the playing selection) mid-use.
     */
    val subjectKey: String,
    /**
     * The page's artwork as it is now, not as it was when the request left.
     *
     * A summary opens with a cover and the detail arrives with a banner, so the art
     * can improve one frame after the fetch started. Carrying it beside the state
     * lets the cards repaint against the better image without asking AnimeThemes
     * again - and without the skeleton that a restart showed for the cache hit.
     */
    val artworkUrl: String?,
    /** AniList's episode total, for drawing episode coverage honestly (an open range ends at the bar's end, never past known episodes). */
    val episodeCount: Int?,
    val retry: () -> Unit
)

@Composable
internal fun rememberThemeSongs(media: MediaNode): ThemeSongsUiState {
    val artwork = media.bannerImage?.takeIf { it.isNotBlank() }
        ?: media.coverImage?.bestUrl
    // The namespace, not the raw type: a summary's missing type and the detail's
    // ANIME resolve to the same namespace, so keying the effect on the type made
    // every cold open fetch themes twice on the null -> ANIME fill. An unknown
    // type that turns out to be MANGA changes the namespace, so that fill does
    // restart the effect and the eligibility check inside it drops the rail as
    // NotApplicable instead of leaving a loading state under a manga.
    //
    // The artwork is deliberately *not* a key. It is only the card's backdrop, and
    // the detail replacing a summary's cover with a banner used to restart this
    // effect: the rail briefly flashed its skeleton for a request the repository
    // answered from cache. The latest value is read when the request starts and the
    // section draws the live one, so a better image is a repaint, not a refetch.
    // The state object itself, not a delegated local: the retry lambda below
    // captures this object, so it always increments the attempt this title's
    // effect is watching. A lambda capturing the delegated variable captured
    // the delegate of the composition that created it, and the remembered
    // ui-state survived a relation hop whenever load, artwork and episode
    // count happened to match the previous title's - its retry then
    // incremented a dead state and the button did nothing.
    val attemptState = remember(media.namespaceKey) { mutableIntStateOf(0) }
    val retry = remember(attemptState) { { attemptState.intValue += 1 } }
    var load by remember(media.namespaceKey) {
        mutableStateOf(
            if (themeSongsEligible(media.type)) ThemeSongsState.Loading
            else ThemeSongsState.NotApplicable
        )
    }
    // The application context only derives the snapshot directory inside the
    // repository; it is never retained by the store.
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(media.namespaceKey, attemptState.intValue) {
        if (!themeSongsEligible(media.type)) {
            load = ThemeSongsState.NotApplicable
            return@LaunchedEffect
        }
        val repository = AniThemes.repository(appContext)
        // Paint from cache before asking: a title opened yesterday renders
        // its rail on the first frame (fresh, or stale-while-revalidating)
        // instead of flashing the skeleton at a reader who has seen these
        // themes before. Only a cold title shows Loading.
        val cached = repository.cached(media.id, media.type)
        if (cached != null) {
            load = ThemeSongsState.Loaded(cached.themes, isStale = cached.isStale)
        } else {
            // Every attempt with nothing painted shows the waiting rail, retry
            // included: this effect only reruns on a new title (which resets
            // `load` to Loading anyway) or on `attempt`, so gating this on the
            // first attempt left a tapped retry staring at the failure panel -
            // indistinguishable from a retry that did nothing - until the
            // network answered, up to the full retry budget later.
            load = ThemeSongsState.Loading
        }
        // The artwork no longer travels into the fetch at all — the section
        // draws the page's live art, so a banner arriving late is a repaint.
        // The cache snapshot painted above is handed to the load that
        // revalidates it: one read serves the paint and the freshness
        // decision, instead of the repository looking twice at the same
        // entry and possibly disagreeing with itself across a fill.
        load = when (
            val result = repository.loadAfterCacheRead(
                mediaId = media.id,
                mediaType = media.type,
                forceRefresh = attemptState.intValue > 0,
                knownCached = cached
            )
        ) {
            is ThemeSongsFetch.Success -> ThemeSongsState.Loaded(
                themes = result.themes,
                isStale = result.isStale,
                refreshFailed = result.refreshFailed,
                isPartial = result.isPartial
            )
            // A failed refresh over a cached answer keeps the rail (the
            // repository already folded that in as Success); Failure here
            // means there was never anything to show.
            ThemeSongsFetch.Failure -> ThemeSongsState.Failed
        }
    }
    val episodeCount = media.episodes
    // Keyed on the namespace too: load/artwork/episodeCount can all compare
    // equal across two titles, and a remembered-anyway UiState would then
    // carry the previous title's subjectKey into the next title's section.
    return remember(media.namespaceKey, load, artwork, episodeCount, retry) {
        ThemeSongsUiState(
            state = load,
            subjectKey = media.namespaceKey,
            artworkUrl = artwork,
            episodeCount = episodeCount,
            retry = retry
        )
    }
}

/**
 * How far the page has scrolled, as the hero's own 0..1 collapse.
 *
 * Measured against the hero's own height rather than against the screen: the point
 * of the value is "the artwork has moved as far as it can usefully move", which is
 * a property of the hero and not of the device.
 *
 * ## Keyed on [listState], and that key is the whole fix
 *
 * `SequelDetailSheet` hands this page a *different* `LazyListState` for every
 * title: it keys the state on the media's namespace so following a relation starts the
 * new title at the top rather than inheriting the old one's offset. So when a
 * relation is opened, this helper is called again against the new list state - and
 * an unkeyed `remember` inside it would keep the *first* `derivedStateOf` it was
 * ever given, whose lambda closes over the **old** list state. That state is
 * detached from the list by then and keeps its last value, so the threshold was
 * being compared against wherever the reader was on the title they just left.
 *
 * The reader is always *past* the hero when they open a relation - the relation row
 * is a dozen sections down - so the collapse read 1f, and the new title opened with
 * its hero at the top **and** the docked bar already on screen over it. The hero and
 * the bar each draw their own "Open on AniList" and "Close" controls, so that is two
 * of each stacked in the same corner of a page that is supposed to have exactly one
 * way out. Keying on [listState] rebuilds the threshold with the scroll state it
 * belongs to.
 */
@Composable
internal fun rememberInfoCollapse(listState: LazyListState): State<Float> {
    val distance = with(LocalDensity.current) { HERO_COLLAPSE.toPx() }
    return remember(listState, distance) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset.toFloat() / distance).coerceIn(0f, 1f)
            }
        }
    }
}

/**
 * The bottom edge of the hero, in viewport pixels, for the page backdrop's
 * hand-off.
 *
 * Item zero is the hero, so its laid-out offset plus its height is the line the
 * hero's own scrim ends on. Reading that line out of the list rather than
 * assuming a height is what keeps the hand-off correct when the hero grows for a
 * large font scale.
 *
 * `NEGATIVE_INFINITY` means the hero is gone: item zero is no longer in the
 * list, so there is no surface band to draw and the page's artwork can run all
 * the way to the top of the viewport. `totalItemsCount == 0` is the first frame,
 * before the list has measured anything; `POSITIVE_INFINITY` keeps the backdrop
 * on surface for that frame rather than flashing the artwork into the 16dp gap
 * below a hero that is already drawn.
 */
@Composable
internal fun rememberHeroBottom(listState: LazyListState): State<Float> =
    remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.totalItemsCount == 0) {
                Float.POSITIVE_INFINITY
            } else {
                info.visibleItemsInfo
                    .firstOrNull { it.index == 0 }
                    ?.let { (it.offset + it.size).toFloat() }
                    ?: Float.NEGATIVE_INFINITY
            }
        }
    }

/**
 * Whether a title's list is still at its opening frame when it is composed.
 *
 * A new [LazyListState] for a new title starts at zero, so the section stagger
 * opens. But `SequelDetailSheet` keeps one state per namespace, and Back from a
 * relation restores a state that is still wherever the reader left it. The
 * entrance gate has to read that position instead of assuming every fresh
 * composition is a fresh opening; otherwise the first frame after Back treats a
 * scrolled page's newly composed cards as an entrance and fades them in under
 * the reader.
 */
internal fun infoEntranceStartsOpen(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int
): Boolean = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/**
 * Whether the docked bar has crossed its threshold, as its own `Boolean`.
 *
 * The bar is the one thing on this page derived *in composition* rather than in the
 * draw phase, and it is derived through a `derivedStateOf` producing a `Boolean`:
 * the recomposition happens when the bar crosses [DOCKED_BAR_AT], not on the 300
 * frames before it.
 *
 * Keyed on [collapse] for the same reason [rememberInfoCollapse] is keyed on its
 * list state: a new collapse must produce a threshold over the state it was built
 * from, not keep the one from the title the reader just left.
 */
@Composable
internal fun rememberShowFloatingBar(collapse: State<Float>): State<Boolean> =
    remember(collapse) {
        derivedStateOf { collapse.value > DOCKED_BAR_AT }
    }

/**
 * How much of the page is behind the reader, as a 0..1 share, for the docked bar's
 * title pill to fill with. Read only inside that pill's `graphicsLayer`, so this
 * recomputes during a scroll without recomposing anything - the same bargain the
 * collapse makes.
 *
 * Measured in *items scrolled*, plus how far into the first visible one the reader
 * is, rather than in pixels: the page's items differ in height by an order of
 * magnitude (a 340dp hero against a one-line meta row), so a pixel fraction would
 * sit still across the hero and then race through the cards.
 * `visibleItemsInfo.first().size` is the height of the item being scrolled out,
 * which is the divisor that makes the offset mean "how far into this item".
 */
@Composable
internal fun rememberReadProgress(listState: LazyListState): State<Float> =
    remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) {
                1f
            } else {
                val itemHeight = (info.visibleItemsInfo.firstOrNull()?.size ?: 1).coerceAtLeast(1)
                val scrolled = listState.firstVisibleItemIndex +
                    (listState.firstVisibleItemScrollOffset.toFloat() / itemHeight)
                (scrolled / (total - 1)).coerceIn(0f, 1f)
            }
        }
    }

/**
 * How far the page scrolls before the hero counts as collapsed.
 *
 * Measured against the hero's own height rather than against the screen: the point of
 * the value is "the artwork has moved as far as it can usefully move", which is a
 * property of the hero and not of the device.
 */
private val HERO_COLLAPSE = 200.dp