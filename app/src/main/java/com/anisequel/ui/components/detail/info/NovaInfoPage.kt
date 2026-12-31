package com.anisequel.ui.components.detail.info

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.clampedProgress
import com.anisequel.data.model.displayName
import com.anisequel.data.model.estimatedTotalWatchTimeLabel
import com.anisequel.data.model.estimatedWatchTimeFraction
import com.anisequel.data.model.estimatedWatchTimeLabel
import com.anisequel.data.model.hasProgressCard
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.pageUrl
import com.anisequel.data.model.posterColor
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.steppedProgress
import com.anisequel.data.repository.InfoBackdropBlur
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint
import com.anisequel.domain.color.NeutralCorrection
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.franchiseSideRelations
import com.anisequel.domain.franchise.immediateSeasons
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.detail.AnimeRankingsSection
import com.anisequel.ui.components.detail.DetailActionRow
import com.anisequel.ui.components.detail.FullScreenCoverViewer
import com.anisequel.ui.components.detail.toParentSummary
import com.anisequel.ui.components.detail.screenOffset
import com.anisequel.ui.components.detail.toScreenRect
import com.anisequel.ui.components.detail.toSimpleEntry
import com.anisequel.ui.components.detail.EntryDraft
import com.anisequel.ui.components.detail.EntryEditState
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.NovaQuickEditState
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.theme.CoverColors
import com.anisequel.ui.theme.DynamicThemeBuilder
import com.anisequel.ui.theme.LocalAppDarkTheme
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.immersiveDisplayInsets
import com.anisequel.ui.theme.rememberAnimatedColorScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The title page: the facts read in the order the reference clients use.
 *
 * ## The shape
 *
 * The artwork is the page's ground, the identity is a poster lockup, and the first
 * thing under it is the four numbers a reader compares between titles. The shell
 * is this file; the sections, the hero, the backdrop and the scroll helpers live
 * in their own files, so a fix to one of them cannot become a copy that drifts.
 *
 * ## The section order
 *
 * Reference order, with this app's constraints:
 *
 * 1. hero - art, poster, title, status capsule
 * 2. the planning row, only for a title that is not on a list yet
 * 3. the stats card - the four comparison numbers and, for an airing anime, the
 *    live next-episode countdown inside the same surface
 * 4. the wavy progress card
 * 5. friends watching it
 * 6. synopsis
 * 7. details
 * 8. categories (genres and weighted tags)
 * 9. trailer
 * 10. where to watch, external links, themes
 * 11. names/producers, rankings
 * 12. cast, seasons, franchise relations, staff
 * 13. AniList's recommendations for this title, for anime and manga alike (when a host supplies the slot)
 * 14. extras
 *
 * This is a decision page - "what is this, how is it rated, where am I in it"
 * comes before the prose, which is what the screenshots the redesign was drawn
 * from do.
 *
 * ## What it does not do
 *
 * It does not add an Episodes or Comments destination. The reference clients have
 * both because they play video or own a comment store; AniSequel has neither, and
 * a capsule destination that leads nowhere is the dead control this codebase's
 * rules keep out. The existing Info/My Entry capsule stays exactly as it is.
 */
@Composable
internal fun NovaInfoPage(
    args: InfoPageArgs,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = 24.dp,
    onOpenAppearance: (() -> Unit)? = null,
    infoBackdropSource: InfoBackdropSource = InfoBackdropSource.DEFAULT,
    infoBackdropBlur: InfoBackdropBlur = InfoBackdropBlur.DEFAULT,
    infoBackdropTint: InfoBackdropTint = InfoBackdropTint.DEFAULT,
    /** Whether the stats card draws the estimated watch-time line and its bar. */
    showInfoWatchTime: Boolean = true,
    /**
     * AniList's recommendation row, supplied by [InfoPageHost].
     *
     * A slot rather than a repository parameter: this page stays a drawing of the
     * facts it was given. The connection travels on the detail node itself, so it
     * needs no separate request. Null draws no section at all, which is what keeps
     * previews and screenshot tests offline.
     */
    recommendationSection: (@Composable (Modifier, MediaNode) -> Unit)? = null
) {
    with(args) {
        val media = subject.media
        // The inline editor writes optimistically, and this is the one place that
        // turns its draft into the summary model the hero and cards already read.
        // Doing it here - rather than threading a second entry parameter through
        // every section - is what makes the status capsule, the progress bar, the
        // stepper and the watch-time line move off the same tap.
        val inlineDraft = quickEditState?.pending ?: editState?.confirmedEntry
        val pageMedia = remember(media, inlineDraft) {
            inlineDraft?.let { media.copy(mediaListEntry = it.toSimpleEntry(media.id)) } ?: media
        }
        val context = LocalContext.current
        val immersive = LocalImmersiveMode.current

        // The favourite, resolved once for both of the page's controls. They sit a
        // screen apart - the heart is in the hero at the top and in the docked bar
        // after the scroll - and the failure this prevents is the two disagreeing
        // about one title after one tap.
        //
        // `isFavourite` on the args is the sheet's optimistic override or the server's
        // answer; `pageMedia`'s copy is the store's node, which the repository patches
        // when a write is confirmed. Either is a real answer; null is neither, and an
        // unknown state disables the control rather than pretending to be "off".
        val favourite = isFavourite ?: pageMedia.isFavourite
        val favouriteKnown = favourite != null
        val favouriteBusy = isFavouriteBusy || !favouriteKnown
        val favouriteEnabled = favouriteKnown &&
            !isFavouriteBusy &&
            pageMedia.isFavouriteBlocked != true &&
            pageMedia.type != null

        // The whole page takes its palette from the artwork it is already showing.
        // Before this, only the hero's shadow and the backdrop wash used the cover;
        // every card and control underneath still used the app's standing accent, so
        // a blue title and a green title had the same page under different art. A
        // nested Material scheme is the smallest honest way to repaint the shared
        // cards, the docked bar and the M3 defaults together - they are not Nova-only
        // composables, so a local set of colours would have to be threaded into each
        // one.
        val darkTheme = LocalAppDarkTheme.current
        // cardPosterUrl is composable and owns its own remembered lookup, so it is
        // read directly rather than captured by a non-composable remember block.
        val poster = cardPosterUrl(media) ?: media.posterUrl
        // Keyed on `poster` as well as the media: the seed is read from the poster the
        // cache can name *now*, and a cover that resolves (or BetterPosters answers)
        // after the first composition changed that URL under the same media object -
        // unkeyed, the page kept the first poster's tint for its whole life.
        val coverSeed = remember(media, poster) {
            CoverColors.color(poster)
                ?: CoverColors.color(media.posterUrl)
                ?: media.posterColor.toCoverColorOrNull()
        }
        // The artwork's second hue, if the quantizer found one. Passing it makes
        // tertiary - and the fixed roles built from it - the cover's own second
        // colour instead of the synthetic +60 rotation Material uses for a wallpaper
        // there is no better information about.
        val coverAccent = remember(media, poster) {
            CoverColors.accent(poster) ?: CoverColors.accent(media.posterUrl)
        }
        val standingScheme = MaterialTheme.colorScheme
        val derivedScheme = remember(coverSeed, coverAccent, darkTheme) {
            coverSeed?.let { seed ->
                val (light, dark) = DynamicThemeBuilder.createDynamicSchemes(
                    seed = seed,
                    tintSurfaces = true,
                    accent = coverAccent
                )
                if (darkTheme) dark else light
            }
        } ?: standingScheme
        // The seed is read from the bitmap *after* the sheet is on screen, so the page
        // used to open on the standing scheme and cut to the cover's a frame or two
        // later - a flash on every first open of a title. `rememberAnimatedColorScheme`
        // eases each role between the two on the shared colour tokens, so the corrected
        // palette below lands as the page taking on a tint rather than as a repaint, and
        // it still changes in one frame under Instant and in one straight line under
        // Smooth, because those tokens branch on the reader's Motion style.
        val correctedScheme = remember(derivedScheme, coverSeed) {
            // Correcting the standing scheme would desaturate the app's own neutrals
            // on a page that has no cover colour to correct: the old blend toward the
            // standing scheme was a no-op there, and this has to stay one.
            if (coverSeed == null) derivedScheme else correctPageScheme(cover = derivedScheme)
        }
        // The colour crossfade belongs to the title's own palette resolving, not to a
        // hop between two titles. Unkeyed, relation hops and Back ran 48 colour
        // springs from the previous title's scheme to the next one while the content
        // had already swapped - a cross-title tint flash, and 48 recompositions of
        // the whole page per hop. Keyed on the namespace, each title starts at its
        // target scheme (or animates from the standing scheme while its cover seed
        // is still being read) and a Back lands on the same palette it left.
        val pageScheme = key(media.namespaceKey) {
            rememberAnimatedColorScheme(correctedScheme)
        }

        val themeSongs = rememberThemeSongs(media)
        // Scroll-derived values from the shared helpers: the backdrop hand-off and the
        // docked bar's threshold are properties of the *page*, not of its hero, and two
        // copies of either would drift the first time one of them moved.
        val collapse = rememberInfoCollapse(listState)
        val heroBottom = rememberHeroBottom(listState)
        val showFloatingBar by rememberShowFloatingBar(collapse)
        val readProgress = rememberReadProgress(listState)
        val scope = rememberCoroutineScope()
        val sections = remember(pageMedia) { infoSectionsFor(pageMedia) }
        // The franchise card's wider graph: the subject's edges plus one page each
        // for its franchise neighbours, so side material AniList files against
        // another season still reaches this title's card. Empty in previews and in
        // any host with no repository, where the card keeps the subject's own edges.
        val franchiseGraph = rememberFranchiseGraph(pageMedia)

        val openOnAniList: () -> Unit = remember(context, media.pageUrl) {
            { openExternalUrlOrCopy(context, media.pageUrl) }
        }

        // One state object per namespace, rather than three separately remembered
        // values. A relation hop must close the viewer and drop the previous
        // poster's rectangle and corner together; leaving any one behind reopened
        // the new title's cover from the old title's bounds, or failed to dismiss
        // at all. The class also keeps the "visible implies no stale origin"
        // invariant in one place.
        val coverViewer = remember(media.namespaceKey) { InfoCoverViewerState() }
        val pageView = LocalView.current
        if (coverViewer.visible) {
            val coverOrigin = coverViewer.origin
            val heroCornerPx = coverViewer.cornerPx
            FullScreenCoverViewer(
                media = media,
                origin = coverOrigin,
                originCornerPx = heroCornerPx,
                originShape = coverViewer.shape,
                onDismiss = coverViewer::dismiss
            )
        }

        MaterialTheme(colorScheme = pageScheme) {
            Box(modifier = modifier.fillMaxSize()) {
                InfoPageBackdrop(
                    media = media,
                    source = infoBackdropSource,
                    blur = infoBackdropBlur,
                    tint = infoBackdropTint,
                    collapse = { collapse.value },
                    heroBottom = { heroBottom.value }
                )

                // The section stagger belongs to the first viewport. LazyColumn only
                // composes a card when it nears the viewport, so without this gate every
                // section first reached while scrolling started its own fade-and-rise -
                // the page kept animating under the finger and a normal scroll looked
                // like a reload. Closed on the first scroll and never reopened: returning
                // to the top must not restart an entrance the reader already watched.
                // A restored title can come back already scrolled (Back from a
                // relation lands on the card the reader left). Starting the gate at
                // true for every new LazyListState let the first frame after Back
                // treat the page as freshly opened, so sections composed at that
                // offset began a fade-and-rise until the effect closed the gate.
                // The initial answer is the state's own position instead.
                var entranceOpen by rememberSaveable(media.namespaceKey, listState) {
                    mutableStateOf(
                        infoEntranceStartsOpen(
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset
                        )
                    )
                }
                LaunchedEffect(listState, media.namespaceKey) {
                    if (!entranceOpen) return@LaunchedEffect
                    snapshotFlow {
                        listState.firstVisibleItemIndex > 0 ||
                            listState.firstVisibleItemScrollOffset > 0
                    }.first { it }
                    entranceOpen = false
                }

                CompositionLocalProvider(LocalInfoEntranceOpen provides entranceOpen) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("nova_info_page"),
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        // Tighter than the usual card gap: the stats strip and the progress
                        // card are one block of summary, and a full card gap between them
                        // would read them as two unrelated sections.
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item(key = "nova_hero", contentType = "nova_hero") {
                            NovaInfoHero(
                                media = pageMedia,
                                relationLabel = subject.sequel?.relationLabel,
                                collapse = { collapse.value },
                                onOpenCover = { origin, corner, shape ->
                                    coverViewer.open(
                                        origin?.let { toScreenRect(it, pageView.screenOffset()) },
                                        corner,
                                        shape
                                    )
                                },
                                onClose = onClose,
                                onOpenAppearance = onOpenAppearance,
                                onEditEntry = onEditEntry,
                                canWriteToAniList = canWriteToAniList,
                                onOpenStudio = onOpenStudio,
                                onOpenPoster = args.onOpenPoster?.let { open ->
                                    { open(pageMedia) }
                                },
                                isFavourite = favourite == true,
                                isFavouriteBusy = favouriteBusy,
                                isFavouriteEnabled = favouriteEnabled,
                                onToggleFavourite = onToggleFavourite,
                                backdropSource = infoBackdropSource
                            )
                        }

                        with(InfoSectionScope(this)) {
                            novaPageItems(
                                args = args,
                                pageMedia = pageMedia,
                                sections = sections,
                                themeSongs = themeSongs,
                                context = context,
                                scope = scope,
                                showInfoWatchTime = showInfoWatchTime,
                                franchiseGraph = franchiseGraph,
                                recommendationSection = recommendationSection,
                                onOpenCover = {
                                    // Not the poster, so no rectangle to expand from. Opening
                                    // with nulls also clears any previous title's bounds.
                                    coverViewer.open(origin = null, cornerPx = null)
                                }
                            )
                        }
                    }
                }

                InfoFloatingBar(
                    visible = showFloatingBar,
                    title = media.displayName,
                    progress = { readProgress.value },
                    onScrollToTop = { scope.launch { listState.animateScrollToItem(0) } },
                    onOpenAniList = openOnAniList,
                    onOpenAppearance = onOpenAppearance,
                    onToggleFavourite = onToggleFavourite,
                    isFavourite = favourite == true,
                    isFavouriteBusy = favouriteBusy,
                    isFavouriteEnabled = favouriteEnabled,
                    onClose = onClose,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .immersiveDisplayInsets(immersive)
                )
            }
        }
    }
}

/**
 * The redesigned page's section list.
 *
 * The gating contract is the page's own: an item that would draw nothing is not
 * added, because `Arrangement.spacedBy` charges every item its gap whether or not
 * its content produced a pixel. The list uses the shared [cardItem] / [rowItem]
 * helpers so the inset and the entrance stagger cannot be written twice, and the
 * keys are prefixed `nova_` so they cannot collide with saved item state from any
 * other list.
 */
/**
 * The franchise section: the seasons card and the relations card.
 *
 * Split out of `novaPageItems` because that function is already the page's
 * whole composition in one body, and CodeFactor's complexity ceiling is the
 * useful forcing function here - a new section should not make the one
 * function every reader edits harder to read. The cards stay once the detail
 * has landed ([visible] from the caller): a title with no relations gets the
 * designed empty state on the relations card rather than the row simply not
 * existing, because "no franchise" is itself the answer a reader came down
 * here for, and while the detail is in flight a summary node may carry no
 * edges yet, so the section waits for the landed node instead of flashing an
 * empty state it then has to retract.
 */
private fun InfoSectionScope.franchiseItems(
    media: MediaNode,
    onOpenMedia: (MediaNode) -> Unit,
    related: List<WatchGraphEdge>,
    entranceKey: Any?,
    visible: Boolean
) {
    // The seasons and the rest of the franchise are separate cards now, so the
    // split is decided here, before an item is added: an empty seasons card
    // would be a heading the page then has to apologise for, and an empty
    // relations row beside it would repeat the same apology. The seasons card
    // holds only direct neighbours, so "no previous and no next" means no card.
    val seasons = immediateSeasons(media, related)
    val hasSeasons = seasons.hasAny
    val relations = franchiseSideRelations(media, related)
    cardItem(
        key = "nova_seasons",
        entranceKey = entranceKey,
        visible = visible && hasSeasons
    ) {
        FranchiseSeasonsCard(
            media = media,
            onOpen = onOpenMedia,
            modifier = it,
            related = related
        )
    }
    cardItem(
        key = "nova_franchise",
        entranceKey = entranceKey,
        // The empty state still belongs on a title with no relations at all:
        // "no franchise" is the answer a reader came down here for. It is not
        // shown beside a seasons card, where it would only mean "no extras".
        visible = visible && (relations.isNotEmpty() || !hasSeasons)
    ) {
        FranchiseRelationshipsCard(
            media = media,
            onOpen = onOpenMedia,
            modifier = it,
            related = related
        )
    }
}

/**
 * The inline status/progress editor under the hero, extracted from
 * `novaPageItems` (whose complexity CodeFactor caps) without changing it:
 * the gate is the caller's `visible`, and inside, the three collaborators
 * are named once because the gate has already narrowed them non-null.
 */
private fun InfoSectionScope.quickEditItem(
    media: MediaNode,
    scope: CoroutineScope,
    revealKey: String,
    visible: Boolean,
    quickStateIn: NovaQuickEditState?,
    quickEditorIn: EntryEditor?,
    editorStateIn: EntryEditState?,
    quickDraft: EntryDraft?,
    onEditEntry: (() -> Unit)?
) {
    // The inline editor sits directly under the hero: status and progress are the
    // two facts a reader changes while reading, and pushing them below the stats
    // strip would put the action under the numbers it changes.
    if (!visible) return
    // `visible` is the single gate; naming the three values keeps the
    // callbacks below readable, and the caller's condition has already
    // narrowed each of them to non-null.
    val quickState = quickStateIn ?: return
    val quickEditor = quickEditorIn ?: return
    val editorState = editorStateIn ?: return
    // The caller's gate already required a tracked entry; reading it here is
    // what lets this helper stand outside that contract.
    val entry = media.mediaListEntry ?: return
    cardItem(key = "nova_quick_edit", entranceKey = revealKey) {
        NovaQuickEditCard(
            media = media,
            status = entry.status,
            progress = entry.progress ?: 0,
            isEntryLoading = quickDraft == null,
            isSaving = quickState.isSaving,
            enabled = quickState.canEdit(editorState, hasEntry = quickDraft != null),
            statusMenuOpen = quickState.statusMenuOpen,
            error = quickState.error,
            loadError = editorState.loadError,
            unsavedEditorChanges = editorState.hasUnsavedChanges,
            onStatusMenuOpenChange = { quickState.statusMenuOpen = it },
            onStatusChange = { status ->
                quickState.apply(
                    scope = scope,
                    editor = quickEditor,
                    editState = editorState,
                    mediaId = media.id
                ) { draft ->
                    draft.copy(
                        status = status,
                        progress = media.clampedProgress(draft.progress)
                    )
                }
            },
            onStepProgress = { delta ->
                quickState.apply(
                    scope = scope,
                    editor = quickEditor,
                    editState = editorState,
                    mediaId = media.id
                ) { draft ->
                    val next = media.steppedProgress(draft.progress, delta)
                    if (next == null || next == draft.progress) {
                        draft
                    } else {
                        draft.copy(progress = next)
                    }
                }
            },
            onEditEntry = onEditEntry,
            modifier = it
        )
    }
}

private fun InfoSectionScope.novaPageItems(
    args: InfoPageArgs,
    pageMedia: MediaNode,
    sections: InfoSections,
    themeSongs: ThemeSongsUiState,
    context: Context,
    scope: CoroutineScope,
    showInfoWatchTime: Boolean,
    franchiseGraph: List<WatchGraphEdge>,
    recommendationSection: (@Composable (Modifier, MediaNode) -> Unit)?,
    onOpenCover: () -> Unit
) {
    with(args) {
        val media = pageMedia
        val revealKey = media.namespaceKey
        val tracked = media.mediaListEntry?.status != null
        val inlineQuickEdit = quickEditState
        val inlineEditor = entryEditor
        val inlineEditState = editState
        val quickEditorVisible = canWriteToAniList && tracked &&
            inlineQuickEdit != null && inlineEditor != null && inlineEditState != null
        val quickDraft = inlineQuickEdit?.pending ?: inlineEditState?.confirmedEntry
        val estimatedWatchTime = if (showInfoWatchTime) media.estimatedWatchTimeLabel() else null
        val estimatedTotalWatchTime =
            if (showInfoWatchTime) media.estimatedTotalWatchTimeLabel() else null
        val watchTimeFraction =
            if (showInfoWatchTime) media.estimatedWatchTimeFraction() else null

        subject.sequel?.let { sequel ->
            cardItem(key = "nova_parent", entranceKey = revealKey) {
                InfoParentCard(
                    sequel = sequel,
                    onOpenParent = { onOpenMedia(sequel.toParentSummary()) },
                    modifier = it
                )
            }
        }

        quickEditItem(
            media = media,
            scope = scope,
            revealKey = revealKey,
            visible = quickEditorVisible,
            quickStateIn = inlineQuickEdit,
            quickEditorIn = inlineEditor,
            editorStateIn = inlineEditState,
            quickDraft = quickDraft,
            onEditEntry = onEditEntry
        )

        // Only for a title that is not on a list: a tracked one already has the status
        // capsule in the hero, and the planning row would be a second control for the
        // same question. The row also carries the quick-add error, so an untracked
        // title keeps the one place that can report a failed write.
        if (!tracked) {
            cardItem(key = "nova_actions", entranceKey = revealKey) {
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
                        context = context
                    )
                }
            }
        }

        // The stats card keeps its slot while the detail is in flight. It used to be
        // gated only on the data, so a summary node without a score dropped the card
        // and every section below it sat one card higher - then the detail landed and
        // the whole page jumped down by the height of the strip. A reserved slot with
        // its numbers shimmering is both the honest waiting state and the stable one.
        // It also stays for an airing-only anime: the live next-episode countdown
        // lives inside this card, so gating it on the numbers alone would hide the
        // one fact a currently airing show is opened to read.
        cardItem(
            key = "nova_stats",
            entranceKey = revealKey,
            visible = novaHasStats(media) || novaHasAiring(media) ||
                isDetailLoading || estimatedWatchTime != null
        ) {
            NovaStatsCard(
                media = media,
                modifier = it,
                isLoading = isDetailLoading,
                estimatedWatchTime = estimatedWatchTime,
                estimatedTotalWatchTime = estimatedTotalWatchTime,
                watchTimeFraction = watchTimeFraction
            )
        }

        cardItem(
            key = "nova_progress",
            entranceKey = revealKey,
            visible = media.hasProgressCard
        ) { NovaProgressCard(media = media, modifier = it) }

        // Friends before the prose: "has anyone I follow seen this" is the same
        // question the progress card answers about the reader, and it is worth more
        // than a synopsis they can get anywhere.
        cardItem(
            key = "nova_friends",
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

        cardItem(key = "nova_synopsis", entranceKey = revealKey) {
            InfoSynopsisCard(media = media, isDetailLoading = isDetailLoading, modifier = it)
        }

        cardItem(key = "nova_specs", entranceKey = revealKey) {
            InfoSpecsCard(
                media = media,
                // The stats strip immediately above already prints popularity and
                // the best available length. Hide each row only when the strip
                // actually has that fact; a strip with just a score must not take
                // the only chapter or episode number off the page.
                showPopularity = novaStatsFor(media).none { it.label == "Popularity" },
                showLength = novaStatsFor(media).none {
                    it.label == "Chapters" || it.label == "Volumes" ||
                        it.label == "Duration" || it.label == "Episodes"
                },
                isDetailLoading = isDetailLoading,
                onOpenStudio = onOpenStudio,
                // The stats card above states the next episode on this page for
                // every anime with one. Letting the grid draw it too would put the
                // same ticking countdown twice on one scroll.
                showAiring = false,
                modifier = it
            )
        }

        cardItem(
            key = "nova_categories",
            entranceKey = revealKey,
            visible = sections.hasCategories
        ) { InfoCategoriesSection(media = media, modifier = it) }

        // The trailer is its own card rather than a row in Extras: it is artwork, and
        // the one picture on the page AniList hands the app a thumbnail for. It is drawn
        // whenever a trailer exists - the card opens YouTube, or searches Google when the
        // id is not YouTube's, so there is no dead end left for "no trailer to play".
        cardItem(
            key = "nova_trailer",
            entranceKey = revealKey,
            visible = media.trailer != null
        ) { NovaTrailerCard(media = media, modifier = it) }

        cardItem(
            key = "nova_streaming",
            entranceKey = revealKey,
            visible = sections.streamingLinks.isNotEmpty()
        ) {
            InfoWhereToWatchCard(
                links = sections.streamingLinks,
                modifier = it,
                isManga = media.isManga
            )
        }

        cardItem(
            key = "nova_external_links",
            entranceKey = revealKey,
            visible = sections.hasExternalLinks
        ) { InfoExternalLinksSection(media = media, modifier = it) }

        rowItem(
            key = "nova_theme_songs",
            entranceKey = revealKey,
            // Loading and Failed both keep the slot: one has a skeleton to draw,
            // the other a retry, and collapsing either before the answer arrives
            // is the jump this state exists to avoid. A settled empty answer is
            // still absent, because there is no card to draw.
            visible = themeSongs.state.hasThemeRail()
        ) { InfoThemeSongsSection(state = themeSongs, modifier = it) }

        cardItem(
            key = "nova_meta_rows",
            entranceKey = revealKey,
            visible = sections.hasMetaRows
        ) { InfoMetaRowsSection(media = media, modifier = it) }

        cardItem(
            key = "nova_rankings",
            entranceKey = revealKey,
            visible = sections.hasRankings
        ) { AnimeRankingsSection(media = media, modifier = it) }

        rowItem(
            key = "nova_cast",
            entranceKey = revealKey,
            visible = sections.hasCast
        ) {
            // The cast row's actor line opens the actor with the same staff
            // opener the crew row uses: a voice actor is a staff member on
            // AniList, and the card they sit in opens the character around them.
            InfoCharactersSection(
                media = media,
                onOpenCharacter = onOpenCharacter,
                onOpenVoiceActor = onOpenStaff,
                modifier = it
            )
        }

        franchiseItems(
            media = media,
            onOpenMedia = onOpenMedia,
            related = franchiseGraph,
            entranceKey = revealKey,
            visible = sections.hasRelations || !isDetailLoading
        )

        rowItem(
            key = "nova_staff",
            entranceKey = revealKey,
            visible = sections.hasStaff
        ) { InfoStaffSection(media = media, onOpenStaff = onOpenStaff, modifier = it) }

        // Same visibility rule the section itself applies: an empty connection
        // with nothing more to page draws nothing, and an unconditionally added
        // item still costs the LazyColumn one spacedBy gap. Gating the item keeps
        // the page's vertical rhythm honest for titles with no recommendations.
        val hasRecommendations = media.recommendations?.let { connection ->
            connection.nodes.orEmpty().isNotEmpty() || connection.pageInfo?.hasNextPage == true
        } == true
        if (hasRecommendations) {
            recommendationSection?.let { section ->
                cardItem(key = "nova_recommendations", entranceKey = revealKey) {
                    section(it, media)
                }
            }
        }

        cardItem(key = "nova_extras", entranceKey = revealKey) {
            InfoExtrasCard(
                media = media,
                onOpenCover = onOpenCover,
                onOpenPoster = args.onOpenPoster?.let { open -> { open(media) } },
                modifier = it
            )
        }
    }
}

/**
 * The franchise card's bounded expansion, loaded once per title.
 *
 * The card is a drawing of the facts it was given, so the request lives here
 * rather than inside it, and it is keyed by namespace because AniList numbers
 * anime and manga independently. A loader that fails, or a host that has none,
 * leaves an empty list: the card then shows the subject's own relations, which
 * is what it always did, rather than an error under a heading about a franchise.
 */
@Composable
private fun rememberFranchiseGraph(media: MediaNode): List<WatchGraphEdge> {
    val loader = LocalFranchiseGraphLoader.current
    // Keyed on the relations too: a detail refresh that replaces a summary's
    // edges used to keep the old graph on screen until the new walk answered,
    // and a host with no loader returned early leaving those stale edges there
    // for the life of the page. Resetting the remembered state on both keys,
    // and clearing it at the start of every walk, makes the graph describe the
    // node currently passed in.
    //
    // The outer key adds the title spellings the spine search uses: a summary can
    // carry relations before the detail fill brings its romaji/english names and
    // synonyms, and that later answer should re-run the walk without re-walking on
    // every inline progress edit (mediaListEntry is deliberately not part of it).
    return key(media.namespaceKey, media.title, media.synonyms) {
        var edges by remember(media.namespaceKey, media.relations) {
            mutableStateOf<List<WatchGraphEdge>>(emptyList())
        }
        LaunchedEffect(media.namespaceKey, media.relations, loader) {
            edges = emptyList()
            val active = loader ?: return@LaunchedEffect
            edges = active.load(media).getOrNull().orEmpty()
        }
        edges
    }
}

/** The full-screen cover viewer's open state and its origin, reset together per title. */
internal class InfoCoverViewerState {
    var visible by mutableStateOf(false)
        private set
    var origin by mutableStateOf<Rect?>(null)
        private set
    var cornerPx by mutableStateOf<Float?>(null)
        private set
    var shape by mutableStateOf<Shape?>(null)
        private set

    fun open(origin: Rect?, cornerPx: Float?, shape: Shape? = null) {
        this.origin = origin
        this.cornerPx = cornerPx
        this.shape = shape
        visible = true
    }

    fun dismiss() {
        visible = false
        origin = null
        cornerPx = null
        shape = null
    }
}

/**
 * Colour-corrects the cover scheme before the page wears it.
 *
 * Only the **neutrals** move. `primary`, `secondary` and `tertiary` and their
 * containers stay exactly what the seed produced, because they are the title's
 * identity - the entry capsule and the two summary cards are the page saying
 * "this is the colour of the thing you opened". The surfaces and outlines are
 * infrastructure: the cards, the docked bar, the sheet behind a stat drawer. A
 * surface that has taken the cover's full chroma makes every caption on it work
 * for its contrast against a background that is partly the blurred artwork, and
 * the difference between a legible page and a glowing one is a few percent of
 * saturation rather than a different palette.
 *
 * The correction itself lives in [NeutralCorrection] and is a chroma scale in
 * HCT, not an sRGB blend toward the standing scheme. The old
 * `lerp(coverSurface, standingSurface, 0.14f)` also carried the page's hue toward
 * the brand's blue - a warm poster's cards went faintly blue - and because the
 * two surfaces are not at exactly the same tone it moved contrast with them.
 * Tone and hue stay exactly the cover's now, so the page keeps the show's colour
 * and only calms the saturation that competes with the artwork behind it.
 *
 * Applied before [rememberAnimatedColorScheme], so this correction is part of
 * what the colour spring animates toward rather than a second cut on top of it.
 */
private fun correctPageScheme(cover: ColorScheme): ColorScheme =
    cover.copy(
        background = cover.background.correctedNeutral(),
        surface = cover.surface.correctedNeutral(),
        surfaceDim = cover.surfaceDim.correctedNeutral(),
        surfaceBright = cover.surfaceBright.correctedNeutral(),
        surfaceVariant = cover.surfaceVariant.correctedNeutral(),
        surfaceContainerLowest = cover.surfaceContainerLowest.correctedNeutral(),
        surfaceContainerLow = cover.surfaceContainerLow.correctedNeutral(),
        surfaceContainer = cover.surfaceContainer.correctedNeutral(),
        surfaceContainerHigh = cover.surfaceContainerHigh.correctedNeutral(),
        surfaceContainerHighest = cover.surfaceContainerHighest.correctedNeutral(),
        outlineVariant = cover.outlineVariant.correctedNeutral()
    )

/** One neutral, with the part of its chroma that fights the artwork removed. */
private fun Color.correctedNeutral(): Color =
    Color(NeutralCorrection.corrected(toArgb()))
