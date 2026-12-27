package com.anisequel.ui.screens.nova

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import com.anisequel.ui.components.refresh.AniSequelPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.FilterCriteria
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.StatusFilter
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.withListStatus
import com.anisequel.data.repository.QuickAddPreferences
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.domain.ui.NovaHomeSection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.QuickFilterBar
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.nova.NovaSectionHeading
import com.anisequel.ui.components.nova.NovaGreeting
import com.anisequel.ui.components.seasonal.SeasonalWind
import com.anisequel.ui.navigation.mainBarClearance
import com.anisequel.ui.screens.dashboard.ArrivingSection
import com.anisequel.ui.screens.dashboard.DashboardDemoBanner
import com.anisequel.ui.screens.recommend.MadeForYouSection
import com.anisequel.ui.screens.recommend.MadeForYouUiState
import com.anisequel.ui.screens.recommend.toMediaNode
import com.anisequel.ui.theme.LocalHomeSequelStyle
import com.anisequel.ui.theme.LocalNovaHomeSectionOrder
import com.anisequel.ui.theme.LocalShowHomeGreeting
import com.anisequel.ui.theme.LocalShowContinueRail
import com.anisequel.ui.theme.LocalShowRecommendationRail
import com.anisequel.ui.viewmodel.DashboardUiState

/**
 * Home.
 *
 * ## The shelf
 *
 * The page is a *shelf*: what you have, what you are in the middle of, and then
 * whatever else the reader put there. Home defaults to Continue Watching,
 * Arriving, Missed Sequels and Made for You, and Interface > Nova Home sections
 * can move those four; the list counts and the shortcuts stay above them, so
 * returning to the app answers "where was I?" before it asks "what next?".
 *
 * Everything is the same state and the same writes as the rest of the app. The
 * page reads [DashboardUiState.Success] and calls the dashboard's own callbacks,
 * so a planning add from a rail lands in the same cache and the same snackbar.
 *
 * ## Performance
 *
 * One `LazyColumn`, keys on every row, and the rails are already-computed lists
 * carried in the state. Nothing here filters, sorts or derives a list during
 * composition except the three display strings a card needs; the expensive walks
 * stay in `DashboardViewModel` on `Dispatchers.Default`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaHomeScreen(
    state: DashboardUiState.Success,
    filterCriteria: FilterCriteria,
    quickAddSettings: QuickAddPreferences.QuickAddSettings,
    arrivingEnabled: Boolean,
    arrivingCompact: Boolean,
    arrivingSeparateGroups: Boolean,
    onRefresh: () -> Unit,
    onOpenOther: () -> Unit,
    onOpenAnimeList: () -> Unit,
    onOpenMangaList: () -> Unit,
    onOpenSequel: (MissedSequel) -> Unit,
    onOpenArriving: (com.anisequel.data.model.ArrivingEntry) -> Unit,
    onOpenMedia: (MediaNode) -> Unit,
    onAddToPlanning: (MissedSequel) -> Unit,
    onAddToWatching: (MissedSequel) -> Unit,
    onHide: (MissedSequel) -> Unit,
    onSearch: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onStatusSelected: (StatusFilter) -> Unit,
    onFormatSelected: (String?) -> Unit,
    onClearFilters: () -> Unit,
    /**
     * Home's recommendation rail.
     *
     * Defaulted to [MadeForYouUiState.Hidden] so the demo and a stranger's
     * dashboard — which have no dataset profile to draw — do not have to pass
     * "nothing" through a parameter that would still be one more place to get it
     * wrong.
     */
    madeForYou: MadeForYouUiState = MadeForYouUiState.Hidden,
    onSeeAllRecommendations: () -> Unit = {},
    onCustomizeRecommendations: () -> Unit = {},
    onOpenRecommendation: (MediaNode) -> Unit = {},
    /**
     * Hides the recommendation rail from Home and persists the choice.
     *
     * Null where there is no preference to write (the demo), so the rail does not
     * draw a close button that cannot close anything.
     */
    onHideRecommendations: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showContinueRail = LocalShowContinueRail.current
    val continueEntries = if (showContinueRail) state.continueWatching else emptyList()
    val showRecommendationRail = LocalShowRecommendationRail.current
    val showHomeGreeting = LocalShowHomeGreeting.current
    val sectionOrder = LocalNovaHomeSectionOrder.current
    val viewer = state.viewer

    // The whole list's size, not the completed tally: the shortcut says "your
    // list", and the statistics are the only count the viewer query already
    // carries for both media types. The dashboard's watched count remains the
    // fallback for a demo fixture, whose stats object is empty.
    val animeCount = viewer.statistics?.anime?.count ?: state.totalWatchedCount
    // A viewer query without statistics is a demo fixture, and it has no manga
    // count at all. `0 items` beside a real manga cover reads as a failure; the
    // preview page is a smaller number, but it is a true one.
    val mangaCount = viewer.statistics?.manga?.count ?: state.mangaPreviews.size

    // A cover from the reader's own shelf, not the first row of a query. Both
    // lists are already in the state - the Continue rail's covers and the three
    // card-preview entries - so this costs no request; and remembering on the
    // list identity means the reader gets a cover drawn once per shelf rather
    // than a fresh pick on every recomposition, while a refresh can change it.
    val animeNodes = remember(state.viewer.id, state.cardPreview, state.continueWatching) {
        (state.continueWatching.map { it.media } + state.cardPreview.map { it.media })
            .filter { it.posterUrl != null }
            .distinctBy { it.posterUrl }
    }
    val localAnimeNode = remember(animeNodes) { animeNodes.randomOrNull() }
    // One node from AniList when the draw has landed, otherwise the reader's own
    // poster. Both are real answers; the second is what a failed or still-loading
    // request looks like, and it is why the card never draws an empty panel.
    val animeNode = state.randomArtwork?.takeIf { it.posterUrl != null } ?: localAnimeNode
    val animeCover = animeNode?.posterUrl
    val animeTint = remember(animeNode) { animeNode?.posterColor.toCoverColorOrNull() }

    // The wide card takes the draw's banner, which the portrait cover cannot
    // supply; a title with no banner falls back to the chosen node's cover cropped
    // wide. Its tint follows whichever artwork is actually drawn.
    val bannerNode = state.randomArtwork?.takeIf { !it.bannerImage.isNullOrBlank() }
    val otherCover = bannerNode?.bannerImage ?: animeCover
    val otherTint = remember(bannerNode, animeTint) {
        bannerNode?.posterColor.toCoverColorOrNull() ?: animeTint
    }

    // The manga preview is its own small page of rows rather than the whole
    // collection the Library defers, so this is still one image per visit from a
    // request the page was already making for the card.
    val mangaNodes = remember(state.viewer.id, state.mangaPreviews) {
        state.mangaPreviews.filter { it.posterUrl != null }.distinctBy { it.posterUrl }
    }
    val mangaNode = remember(mangaNodes) { mangaNodes.randomOrNull() }
    val mangaCover = mangaNode?.posterUrl
    val mangaTint = remember(mangaNode) { mangaNode?.posterColor.toCoverColorOrNull() }

    val maxWidth = 640.dp

    fun LazyListScope.emitContinueWatching() {
        if (continueEntries.isEmpty()) return
        item(key = "continue_watching", contentType = "rail") {
            NovaContinueRail(
                title = "Continue Watching",
                entries = continueEntries,
                onOpen = { entry ->
                    SeasonalWind.stir()
                    onOpenMedia(entry.media.withListStatus(entry.status))
                },
                modifier = Modifier.widthIn(max = maxWidth)
            )
        }
    }

    fun LazyListScope.emitRecommendations() {
        if (!showRecommendationRail || madeForYou is MadeForYouUiState.Hidden) return
        item(key = "made_for_you", contentType = "rail") {
            MadeForYouSection(
                state = madeForYou,
                onSeeAll = onSeeAllRecommendations,
                onCustomize = onCustomizeRecommendations,
                onOpenTitle = { anime -> onOpenRecommendation(anime.toMediaNode()) },
                onHide = onHideRecommendations,
                modifier = Modifier.widthIn(max = maxWidth)
            )
        }
    }

    fun LazyListScope.emitArriving() {
        if (!arrivingEnabled || state.arriving.isEmpty()) return
        // Arriving rows are their own section, with the reader's compact/separate
        // settings honoured by the same composable - see `ArrivingSection`.
        item(key = "arriving_section", contentType = "arriving") {
            ArrivingSection(
                entries = state.arriving,
                maxWidth = maxWidth,
                onEntryClick = onOpenArriving,
                compact = arrivingCompact,
                separateGroups = arrivingSeparateGroups
            )
        }
    }

    fun LazyListScope.emitMissedSequels() {
        item(key = "sequels_header", contentType = "header") {
            NovaSectionHeading(
                title = "Missed Sequels",
                count = state.missedSequels.size,
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    // NovaSectionHeading's own 4dp inset brings the title to 20dp,
                    // the same edge the rail cards and the rest of Home use.
                    .padding(horizontal = 16.dp)
            )
        }

        item(key = "sequels_search", contentType = "controls") {
            NovaSearchRow(
                query = filterCriteria.searchQuery,
                onQueryChange = onSearch,
                onOpenFilter = onOpenFilter,
                modifier = Modifier.widthIn(max = maxWidth)
            )
        }

        item(key = "sequels_filters", contentType = "controls") {
            QuickFilterBar(
                filterCriteria = filterCriteria,
                onStatusSelected = onStatusSelected,
                onFormatSelected = onFormatSelected,
                onClearAll = onClearFilters,
                modifier = Modifier.widthIn(max = maxWidth)
            )
        }

        if (state.missedSequels.isEmpty()) {
            item(key = "sequels_empty", contentType = "state") {
                NovaEmptyNote(
                    text = if (filterCriteria.isNarrowing) {
                        "Nothing matches these filters. Clear them to see everything again."
                    } else {
                        "No missed sequels right now - your franchises are all caught up."
                    },
                    modifier = Modifier.widthIn(max = maxWidth)
                )
            }
        } else {
            items(
                items = state.missedSequels,
                key = { "${it.parentId}_${it.sequelId}" },
                contentType = { "sequel_row" }
            ) { sequel ->
                val entryModifier = Modifier
                    .widthIn(max = maxWidth)
                    .padding(horizontal = 20.dp)
                    .animateItem(
                        placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                        fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                        fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                    )
                // The reader's chosen shape for this list, read *here* rather than
                // in the page's own scope. Both arms draw the same sequel and call
                // the same callbacks - the setting moves the artwork, not the
                // behaviour - and reading it inside an item means a style switch
                // recomposes the rows instead of the page above them, whose hero and
                // Continue rail would otherwise rebuild and replay their opening
                // animations on the spot.
                val sequelStyle = LocalHomeSequelStyle.current
                when (sequelStyle) {
                    HomeSequelStyle.CARDS -> NovaSequelCard(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.BANNER -> NovaSequelBanner(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.TICKET -> NovaSequelTicket(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.POLAROID -> NovaSequelPolaroid(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.DECK -> NovaSequelDeck(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.FILMSTRIP -> NovaSequelFilmstrip(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.SPOTLIGHT -> NovaSequelSpotlight(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.SHELF -> NovaSequelShelfCard(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                    HomeSequelStyle.ROWS -> NovaSequelRow(
                        sequel = sequel,
                        onOpen = { onOpenSequel(sequel) },
                        onAddToPlanning = { onAddToPlanning(sequel) },
                        onAddToWatching = { onAddToWatching(sequel) },
                        onHide = { onHide(sequel) },
                        holdDurationSeconds = quickAddSettings.holdDurationSeconds,
                        swipeEnabled = quickAddSettings.swipeEnabled,
                        modifier = entryModifier
                    )
                }
            }
        }
    }

    AniSequelPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("nova_home_list"),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = mainBarClearance() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.isDemoMode) {
                item(key = "demo_banner", contentType = "banner") {
                    DashboardDemoBanner(
                        modifier = Modifier
                            .widthIn(max = maxWidth)
                            .padding(horizontal = 20.dp)
                    )
                }
            }

            if (showHomeGreeting) {
                item(key = "greeting", contentType = "header") {
                    NovaGreeting(
                        viewerName = viewer.name,
                        modifier = Modifier.widthIn(max = maxWidth)
                    )
                }
            }

            item(key = "shortcuts", contentType = "shortcuts") {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier
                        .widthIn(max = maxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        NovaShortcutCard(
                            title = "ANIME LIST",
                            meta = itemCountLabel(animeCount),
                            icon = AppVectorIcons.Tv,
                            coverUrl = animeCover,
                            coverTint = animeTint,
                            onClick = onOpenAnimeList,
                            modifier = Modifier.weight(1f)
                        )
                        NovaShortcutCard(
                            title = "MANGA LIST",
                            meta = itemCountLabel(mangaCount),
                            icon = AppVectorIcons.SourceBook,
                            coverUrl = mangaCover,
                            coverTint = mangaTint,
                            onClick = onOpenMangaList,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    NovaOtherShortcut(
                        onClick = onOpenOther,
                        coverUrl = otherCover,
                        coverTint = otherTint
                    )
                }
            }

            // The reader's shelf order, not a hard-coded sequence. The default puts
            // Made for You below the missed sequels, so the list they opened Home
            // for is not pushed down by a discovery rail. Settings draws the same
            // four names and writes the same list; see Interface > Nova Home.
            sectionOrder.forEach { section ->
                when (section) {
                    NovaHomeSection.CONTINUE_WATCHING -> emitContinueWatching()
                    NovaHomeSection.RECOMMENDATIONS -> emitRecommendations()
                    NovaHomeSection.ARRIVING -> emitArriving()
                    NovaHomeSection.MISSED_SEQUELS -> emitMissedSequels()
                }
            }
        }
    }
}

/** "1 item", not "1 items": a count is the first thing the card says. */
private fun itemCountLabel(count: Int): String =
    if (count == 1) "1 item" else "$count items"
