package com.anisequel.ui.components.detail

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.AniSequelApplication
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.posterUrl
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.poster.PosterExporterDialog
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.viewmodel.DantotsuCommentsStore
import com.anisequel.ui.viewmodel.QuickAddStatus
import com.anisequel.ui.viewmodel.quickAddKey

/**
 * One title's page, full screen.
 *
 * ## Why this is a dialog rather than a bottom sheet
 *
 * It used to be a `ModalBottomSheet`, and the drag handle was a promise the page
 * could not keep: a reader halfway down a long synopsis could pull the whole thing
 * away by accident, and the page never owned the top of the screen - it opened
 * under the status bar with the activity's bar behind it. A title is a destination,
 * not a peek: it has its own hero, its own artwork and its own way out, and the
 * reference client opens it as a page. The dialog draws the same content edge to
 * edge, with the hero under the status bar, and the only ways out are the explicit
 * close control and Back.
 *
 * It stays a dialog rather than a navigation route because six hosts own the
 * subject they open and none of them has a route to hand it to; a route would mean
 * moving that state, and the detail store, into navigation for a cosmetic win.
 * The dialog is still its own window, which is what lets a person profile or the
 * appearance editor stack above it without tearing it down.
 *
 * ## Two destinations, switched from a floating capsule
 *
 * The page, and the viewer's own entry when the page has write access to it. The
 * page used to be three tabs - story, specs, entry - which split one title's
 * information across two of them and left the reader to hold the halves in their
 * head; it is now one scroll and the capsule switches between
 * *reading* and *editing*, which is the only distinction left that means anything.
 */
@Composable
fun SequelDetailSheet(
    subject: AnimeDetailSubject?,
    onDismiss: () -> Unit,
    onAddToPlanning: (MissedSequel) -> Unit,
    /**
     * Fetches the heavy fields for the opened title.
     *
     * Takes the media's AniList type as well as its id because the id alone does
     * not identify a title - `anime/1` and `manga/1` are different entries sharing a
     * number - and the sheet is reachable from a manga list as well as an anime one.
     */
    onLoadDetail: (Int, String?) -> Unit,
    /**
     * Fetches the followed users' entries for the opened title.
     *
     * Separate from [onLoadDetail] because it is a separate request with its own
     * failure mode: a signed-out session or a spent request budget must not stop
     * the detail page from drawing. See
     * [com.anisequel.ui.viewmodel.MediaDetailStore.loadFriends].
     *
     * No default on purpose. It used to be a silent no-op, and the notification
     * route omitted it - every other part of that page loaded while the friends
     * row stayed empty forever. A host that cannot load friends must now pass an
     * explicit no-op and say why, instead of inheriting one.
     */
    onLoadFriends: (Int, String?) -> Unit,
    isDetailLoading: Boolean,
    /**
     * The followed users who have this title on their list: active entries first,
     * then best rating - every status, including planning and dropped.
     *
     * Already mapped and sorted by the repository - see
     * [com.anisequel.data.model.MediaFriend]. Empty with the detail still loading
     * draws the card's checking row rather than a hole; empty once it has loaded
     * draws no card at all. Empty is also the ordinary answer: a viewer who follows
     * nobody, or a title nobody they follow has opened.
     */
    friends: List<MediaFriend> = emptyList(),
    /** Whether the independent followed-users request is still in flight. */
    isFriendsLoading: Boolean = false,
    canWriteToAniList: Boolean,
    modifier: Modifier = Modifier,
    onAddToWatching: (MissedSequel) -> Unit = {},
    holdDurationSeconds: Int = 3,
    swipeEnabled: Boolean = true,
    /**
     * Opens a related title in place of the current one.
     *
     * The host owns the subject, so "go to the next title in this franchise" is a
     * state change on its side rather than a second sheet. This window keeps the
     * pages it replaces, though: Back unwinds to the title the reader came from
     * before it closes. See [DetailSubjectStack] and
     * [com.anisequel.ui.components.detail.info.InfoRelationsSection].
     */
    onOpenMedia: (MediaNode) -> Unit = {},
    /**
     * Opens a studio's page from the credits on this title.
     *
     * Hosted by the caller rather than by this sheet, because a studio is a
     * *destination* and the sheet is a window over whatever opened it: the host
     * closes the sheet and navigates, so that returning lands on the title the
     * reader came from rather than on a sheet floating over a screen it does not
     * belong to. A `ModalBottomSheet` lives in its own window and would otherwise
     * stay drawn on top of the studio page.
     */
    onOpenStudio: (Int, String?) -> Unit = { _, _ -> },
    /**
     * Opens a character's profile sheet from the cast row.
     *
     * A callback for the same reason [onOpenStudio] is: this sheet holds no
     * `NavController` and no store of its own. Whoever drew the sheet owns the
     * [com.anisequel.ui.viewmodel.PersonProfileStore], so the cast card's tap becomes
     * a fetch there rather than a second sheet stacked on this one.
     */
    onOpenCharacter: ((Int) -> Unit)? = null,
    /** The same, for the crew row. */
    onOpenStaff: ((Int) -> Unit)? = null,
    /**
     * The title whose Info page was showing when the currently drawn page was
     * opened by tapping an appearance on a person sheet, or null otherwise.
     *
     * A page opened that way is marked on the stack, and Back from it restores
     * the person sheet instead of closing the window. The origin key is what
     * tells adoption that the incoming host subject is that appearance tap and
     * not an ordinary relation refresh.
     */
    personOriginKey: String? = null,
    /**
     * Re-opens the person sheet suspended by an appearance tap.
     *
     * Called after Back has popped the appearance page and pointed the host at
     * the title underneath, so the person sheet returns over the page the reader
     * opened it from rather than over the appearance they just left.
     */
    onReturnToPerson: (() -> Unit)? = null,
    /**
     * Opens the recommendation page with the title currently on this page as its seed.
     *
     * A callback for the same reason [onOpenStudio] is one: a recommendation is a
     * *destination*, and this sheet is a window over whatever opened it. Whoever
     * owns the sheet closes it and navigates, so no sheet is left floating over the
     * page it pushed.
     */
    onFindSimilar: ((MediaNode) -> Unit)? = null,
    /**
     * The quick-add state for every title this sheet can show, keyed by media id.
     *
     * A map rather than one value because the sheet walks relations in place: the
     * reader can follow a prequel from the title they opened, and each title keeps
     * its own in-flight flags and confirmation. Supplied by the screen's
     * [com.anisequel.ui.viewmodel.PlanningAddHost]; empty on a host that has no
     * repository to write with (the demo), where the row then offers the sign-in
     * line instead.
     */
    quickAddStatuses: Map<MediaCoverKey, QuickAddStatus> = emptyMap(),
    /**
     * Adds the opened title to the viewer's Planning list.
     *
     * Only reached for a title that is not a dashboard recommendation - a sequel
     * keeps the dashboard's own write, which also recomputes the card behind the
     * sheet. See [DetailActionRow].
     */
    onAddMediaToPlanning: (MediaNode) -> Unit = {},
    onAddMediaToWatching: (MediaNode) -> Unit = {},
    /**
     * Read/write access to the viewer's own entry, or null when the sheet is
     * read-only.
     *
     * Null removes the editing destination entirely rather than drawing it disabled:
     * an editor that cannot save looks identical to one that can until the moment it
     * silently does nothing.
     *
     * Every host with a session passes one, and they are all the same one
     * ([com.anisequel.ui.components.detail.RepositoryEntryEditor] for the Library,
     * the studio page and the profile; `DashboardViewModel` for the dashboard,
     * which reloads its own counts after a write). That sameness is the point: the
     * tab holds the *viewer's* entry for this media on every screen, so opening a
     * title from your library, from a studio's filmography or from a stranger's
     * favourites grid is the same sheet with the same capabilities, and only a
     * demo or signed-out session gets it read-only. It used to be dashboard-only,
     * which made the same title editable from one list and not from another.
     */
    entryEditor: EntryEditor? = null
) {
    if (subject == null) return

    // The pages this window has shown. A relation still replaces the page rather
    // than opening a second dialog, but the replaced page is kept so Back can
    // return to it instead of closing the whole window. Before this list, walking
    // from a title to a relation and pressing Back landed on whatever screen had
    // opened the first title - Home, for a card on the dashboard.
    //
    // Kept on the destination's ViewModel rather than in plain `remember`: a
    // studio or profile pushed from a title disposes the host composition, and
    // the history - including whether the top page came from a person sheet -
    // has to be there again when the reader backs out to it.
    val stackViewModel = viewModel<DetailSubjectStackViewModel>()
    val subjectStack = stackViewModel.stackFor(subject)
    val shownSubject = subjectStack.current
    val media = shownSubject.media
    // The host owns its own selected subject, so opening a relation starts two
    // things: this stack gains the summary the tap carried, and the host starts
    // resolving the same title. The summary paints immediately; the host's answer
    // replaces it when it lands.
    val openNestedTitle: (MediaNode) -> Unit = { node ->
        if (node.namespaceKey != subjectStack.current.media.namespaceKey) {
            subjectStack.push(AnimeDetailSubject.Media(node))
        }
        onOpenMedia(node)
    }
    // A host's subject is the page it selected, not necessarily the page on top
    // after Back. Same namespace refreshes the page on top in place. A different
    // namespace is the host deliberately selecting a new title - the person
    // sheet's appearance tap arrives exactly this way (the host closes the
    // person sheet, then points its selection at the tapped title) - and it must
    // push: with the old replace-only adoption the stack kept the previous page,
    // so the person sheet closed and the tapped anime or manga never opened.
    // A slow detail response for a backed-out title cannot ride this path: the
    // pop branch below re-points the host at the page underneath, so its subject
    // never swings back to the popped one. See `DetailSubjectStack.adoptExternal`.
    LaunchedEffect(subject) {
        if (subjectStack.isPersonAppearanceSelection(subject, personOriginKey)) {
            subjectStack.adoptExternal(subject, fromPerson = true)
        } else {
            subjectStack.adoptExternal(subject)
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context) }
    val themeSettings by themePreferences.settings.collectAsStateWithLifecycle(
        initialValue = ThemeSettings(
            themeMode = ThemeMode.DEFAULT,
            useDynamicColor = true
        )
    )
    val immersive = LocalImmersiveMode.current

    // The page's scroll position and the in-progress entry are kept per title, by
    // namespace, rather than discarded when the subject changes. That is what makes
    // Back return to the card the reader left, not to the top of the page, and it
    // keeps a half-typed draft alive across a relation hop. The old code discarded
    // both on every subject swap because a relation was one-way.
    //
    // The namespace, not the raw type. A summary arrives with `type = null` and a
    // frame later the detail response says "ANIME"; keying on the raw type made
    // Compose discard this state on that fill and the page jumped to the top while
    // the reader was already scrolling. `namespaceKey` treats null as anime, so
    // that fill is one page, while an anime/manga id collision still gets a
    // different state.
    val infoListStates = remember { mutableMapOf<String, LazyListState>() }
    val infoListState = remember(shownSubject.media.namespaceKey) {
        infoListStates.getOrPut(shownSubject.media.namespaceKey) { LazyListState() }
    }
    val commentsListStates = remember { mutableMapOf<String, LazyListState>() }
    val commentsListState = remember(shownSubject.media.namespaceKey) {
        commentsListStates.getOrPut(shownSubject.media.namespaceKey) { LazyListState() }
    }

    val commentsRepository = remember(context) {
        (context.applicationContext as? AniSequelApplication)?.dantotsuCommentsRepository
    }
    val commentsStores = remember(commentsRepository, entryEditor == null) {
        mutableMapOf<String, DantotsuCommentsStore>()
    }
    val commentsStore = remember(
        commentsRepository,
        entryEditor == null,
        shownSubject.media.namespaceKey
    ) {
        commentsRepository?.let { repo ->
            commentsStores.getOrPut(shownSubject.media.namespaceKey) {
                DantotsuCommentsStore(
                    repository = repo,
                    scope = scope,
                    initialMedia = media,
                    isDemo = entryEditor == null
                )
            }
        }
    }
    LaunchedEffect(commentsStore, media) {
        commentsStore?.updateMediaContext(media)
    }

    val editStates = remember { mutableMapOf<String, EntryEditState>() }
    val editState = remember(shownSubject.media.namespaceKey) {
        editStates.getOrPut(shownSubject.media.namespaceKey) { EntryEditState() }
    }
    // The inline editor's optimistic value and single save loop, keyed like the
    // full-form state above. Separate per title because a relation hop while a
    // quick save is out must not make the new title's card show the old title's
    // progress or hand its request to the new editor.
    val quickEditStates = remember { mutableMapOf<String, NovaQuickEditState>() }
    val quickEditState = remember(shownSubject.media.namespaceKey) {
        quickEditStates.getOrPut(shownSubject.media.namespaceKey) { NovaQuickEditState() }
    }
    // The favourite, per title and for the life of this window. One instance shared
    // by the hero and the docked bar: they are the same action on the same title, and
    // a state per control is how one ends up filled while the other stays outlined.
    // Keyed by namespace so a relation hop cannot carry a favourite across to a title
    // the reader has not touched - `anime/1` and `manga/1` are different names.
    val favouriteStates = remember { mutableMapOf<String, DetailFavouriteState>() }
    val favouriteState = remember(shownSubject.media.namespaceKey) {
        favouriteStates.getOrPut(shownSubject.media.namespaceKey) { DetailFavouriteState() }
    }
    // Only a session that can write gets the control. `canWriteToAniList` is the
    // page's existing answer to that question, and the editor is the thing that can
    // actually send the mutation - so both are required, and a demo or a read-only
    // sheet gets no heart at all rather than a button that cannot write.
    val favouriteWriter: EntryEditor? = entryEditor.takeIf { canWriteToAniList }
    val toggleFavourite: (() -> Unit)? = favouriteWriter?.let { writer ->
        {
            favouriteState.toggle(
                media = media,
                editor = writer,
                scope = scope,
                onError = { message ->
                    // The same feedback the rest of the app uses for a failed action
                    // with nowhere on the page to put it: the heart has already
                    // rolled back, so the message only has to say why.
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
    // Same namespace as the state above: a null-to-ANIME fill used to re-run
    // this load and overwrite whatever the reader had typed into My Entry.
    LaunchedEffect(shownSubject.media.namespaceKey, entryEditor) {
        if (entryEditor != null) editState.load(entryEditor, shownSubject.mediaId)
    }

    // The ticker stops with the window, and the first load is not gated: see
    // [DetailRefreshEffect].
    DetailRefreshEffect(
        mediaId = shownSubject.mediaId,
        mediaType = shownSubject.media.type,
        mediaKey = shownSubject.media.namespaceKey,
        onLoadDetail = onLoadDetail,
        onLoadFriends = onLoadFriends
    )

    // The palette effect waits for DataStore and reads the cover actually on
    // screen; both reasons are documented in [DetailPaletteEffect].
    DetailPaletteEffect(
        subject = shownSubject,
        media = media,
        themeSettings = themeSettings,
        themePreferences = themePreferences
    )

    // The revert timer starts when the sheet is *closed*, not while it is open.
    // It used to be a `LaunchedEffect` here, which the dismiss disposed - so the
    // "5 Minutes" and "10 Minutes" choices never fired at all, and a temporary
    // colour outlived every title it was borrowed for. The delay now belongs to a
    // process-scoped job in `ThemePreferences`, and it ends the in-memory layer
    // rather than a stored flag, so a colour on a timer cannot survive a restart
    // the way the stored one did.

    // One progress value drives both directions, so Back and the close control
    // settle the page out instead of removing the dialog in the middle of a frame.
    // The entrance and the close are the sheet's, not the title's: following a
    // relation replaces what the page shows without replacing the page, and
    // keying either animation by the subject made the new title replay the open
    // over a transparent window (or cancel an exit already in flight).
    //
    // Created below, after the flight: the page waits for the copy's picture (see
    // `entranceGate`), so the two can start on the same frame.

    val finishDismiss: () -> Unit = {
        if (themeSettings.animeThemeRetainColor) {
            themePreferences.clearAnimeColorLayer()
        } else {
            themePreferences.releaseAnimeColorLayer(themeSettings.animeThemeRevertDuration)
        }
        // The window is leaving for good, so its history must not survive into
        // the next title this host opens.
        stackViewModel.clear()
        onDismiss()
    }
    // The copy that flies between the card and the page.
    //
    // The rectangle is taken once, on the sheet's first composition: the press
    // that opened it recorded it in the list's window a frame earlier, and by now
    // it is the only thing that remembers where the reader's finger was. Taken,
    // not peeked at, so a following title cannot reuse it.
    //
    // `cardPosterUrl` here rather than the effect's `shownPoster`: this is the URL
    // the hero draws, and the copy has to land as the same picture. It may still
    // be the AniList cover for a frame or two while btttr answers, which is why
    // `DetailCoverFlight.take` also accepts a rectangle recorded under the
    // AniList cover - see its fallback.
    val posterUrl = cardPosterUrl(media) ?: media.posterUrl
    // The copy is on stage only while it travels: at rest the page's own poster is
    // authoritative, because it carries the border and shadow the copy does not
    // and it scrolls with the page.
    val coverFlight = rememberDetailCoverFlight(
        urls = listOf(posterUrl, media.posterUrl),
        flightKey = shownSubject.media.namespaceKey
    )
    // The page and the copy leave on the same frame.
    //
    // The copy is decoded before the flight starts, and the page's entrance is
    // held until then: without the gate the page faded in over a rectangle that
    // was still downloading, and the poster popped into it halfway through the
    // open. A page with no flight open - no press behind it, or a cover that will
    // not decode - reads `true` immediately and keeps its own entrance.
    // Hoisted so the entrance can be keyed on the close it must never fight:
    // an entrance released in the same frame as the close cancelled the
    // exit's scope (and `onDismissed` with it) whenever launch order flipped.
    val sheetClosing = remember { mutableStateOf(false) }
    val entrance = rememberSheetEntrance(
        released = coverFlight.entranceGate,
        closing = sheetClosing.value
    )
    val handleDismiss = rememberSheetClose(
        entrance = entrance,
        onDismissed = finishDismiss,
        travel = coverFlight.travel,
        onTravelStart = coverFlight::beginClose,
        closingState = sheetClosing
    )

    // The palette's destination, hoisted above the dialog so the dialog's own
    // dismiss request can see it. It used to live inside the dialog content,
    // where `onDismissRequest` could not read it, so Back in the appearance
    // editor dismissed the *whole title page* and dropped the reader back on
    // the list they opened it from. Back now closes the editor first, exactly
    // like its own Back control; only the next Back leaves the title.
    var showAppearance by rememberSaveable(shownSubject.media.namespaceKey) {
        mutableStateOf(false)
    }
    // Keep the selected readable tab for every title in this sheet. A relation
    // opened from Watch Order draws its own Info page, and Back restores the
    // original title's Watch Order page and scroll instead of resetting it. The
    // namespace comes from the stack's page, not the host prop, which can still
    // point at the title whose detail request is in flight for a frame.
    val detailTabMemory = remember { DetailPageTabMemory() }
    val detailTab = detailTabMemory.selectedFor(shownSubject.media.namespaceKey)
    val showComments = detailTab == DetailPageTab.COMMENTS
    val showWatchOrder = detailTab == DetailPageTab.WATCH_ORDER
    // The poster studio is a second window over this one. It stays keyed to the
    // title the page is drawing, so a relation hop cannot leave it showing the
    // previous title's facts.
    var showPoster by rememberSaveable(shownSubject.media.namespaceKey) {
        mutableStateOf(false)
    }
    LaunchedEffect(showComments, commentsStore) {
        if (showComments) {
            commentsStore?.ensureStarted()
        }
    }
    // Back unwinds the topmost detail layer first: appearance editor, My Entry,
    // Comments, then the pages this window replaced, then the window itself. The
    // overlay's state lives in the hoisted motion object so this window's dismissal
    // callback can make the same decision as the visible controls.
    val entrySheet = rememberDetailEntrySheetMotion(
        mediaId = shownSubject.mediaId,
        mediaKey = shownSubject.media.namespaceKey,
        entryEditor = entryEditor,
        editState = editState,
        scope = scope
    )

    Dialog(
        onDismissRequest = {
            when {
                showPoster -> showPoster = false
                showAppearance -> showAppearance = false
                entrySheet.show -> entrySheet.close()
                showWatchOrder || showComments ->
                    detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.INFO)
                // An appearance page's Back undoes the appearance tap: it pops
                // the page, re-points the host at the title underneath (the one
                // the person sheet was opened over) and brings that person back.
                // Checked before the generic stack branch because the stack may
                // also have pages above the appearance; those pop normally until
                // the appearance page is on top.
                subjectStack.currentFromPerson && onReturnToPerson != null -> {
                    subjectStack.pop()
                    onOpenMedia(subjectStack.current.media)
                    onReturnToPerson()
                }
                subjectStack.canGoBack -> {
                    subjectStack.pop()
                    // The host still points at the page being left, and its
                    // friends/loading buckets are keyed by that subject. Tell it
                    // to select the page underneath as well: without this the
                    // restored page would draw the next title's friends until
                    // some later interaction moved the host.
                    onOpenMedia(subjectStack.current.media)
                }
                else -> handleDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            // A tap beside the page is not a way out of it: the page is the whole
            // screen, so there is no "beside", and a stray tap on the dim edge used
            // to close the sheet the reader had just scrolled.
            dismissOnClickOutside = false,
            // The artwork is meant to reach the status bar. Everything that must
            // stay clear of the bars applies its own inset; the shell does not.
            decorFitsSystemWindows = false
        )
    ) {
        // A dialog is its own window, so the activity's immersive setting has to be
        // applied here too - see `DialogImmersiveEffect`.
        DialogImmersiveEffect()
        // The entrance belongs to the Surface, not to the content inside it. The
        // Surface is what paints the page's background, so fading and scaling only
        // its children left an opaque flat rectangle of app colour on screen for
        // the first and last frames of every open and close - the page appeared to
        // flash a blank sheet before it arrived, and again after it left. Fading
        // the whole window is what makes it read as the page settling in over the
        // list.
        //
        // The scrim sits in the same Box so it is drawn behind the page and can
        // follow the same spring; see `SheetScrim`.
        CompositionLocalProvider(
            LocalDetailCoverReveal provides coverFlight.reveal,
            LocalDetailCoverTarget provides coverFlight.pageTarget
        ) {
        SequelDetailPage(
            subject = shownSubject,
            onDismiss = handleDismiss,
            modifier = modifier,
            entrance = entrance,
            coverFlight = coverFlight,
            immersive = immersive,
            isDetailLoading = isDetailLoading,
            friends = friends,
            isFriendsLoading = isFriendsLoading,
            canWriteToAniList = canWriteToAniList,
            holdDurationSeconds = holdDurationSeconds,
            swipeEnabled = swipeEnabled,
            onAddToPlanning = onAddToPlanning,
            onAddToWatching = onAddToWatching,
            quickAddStatus = quickAddStatuses[quickAddKey(shownSubject.media)] ?: QuickAddStatus(),
            onAddMediaToPlanning = onAddMediaToPlanning,
            onAddMediaToWatching = onAddMediaToWatching,
            onOpenMedia = openNestedTitle,
            onOpenStudio = onOpenStudio,
            onOpenCharacter = onOpenCharacter,
            onOpenStaff = onOpenStaff,
            onFindSimilar = onFindSimilar,
            onOpenPoster = { showPoster = true },
            themePreferences = themePreferences,
            themeSettings = themeSettings,
            entryEditor = entryEditor,
            onEditEntry = entryEditor?.let { { entrySheet.onShowChange(true) } },
            editState = editState,
            quickEditState = quickEditState,
            isFavourite = favouriteState.current(media),
            isFavouriteBusy = favouriteState.isBusy,
            onToggleFavourite = toggleFavourite,
            showAppearance = showAppearance,
            onShowAppearanceChange = { showAppearance = it },
            showComments = showComments,
            onShowCommentsChange = { visible ->
                updateCommentsTab(detailTabMemory, shownSubject, visible, showComments)
            },
            showWatchOrder = showWatchOrder,
            onShowWatchOrderChange = { visible ->
                updateWatchOrderTab(detailTabMemory, shownSubject, visible, showWatchOrder)
            },
            commentsStore = commentsStore,
            commentsListState = commentsListState,
            showEntrySheet = entrySheet.show,
            onShowEntrySheetChange = entrySheet.onShowChange,
            sheetOffset = entrySheet.offset,
            sheetDragging = entrySheet.dragging,
            onSheetDraggingChange = entrySheet.onDraggingChange,
            dragFraction = entrySheet.dragFraction,
            onDragFractionChange = entrySheet.onDragFractionChange,
            closeEntrySheet = entrySheet.close,
            scope = scope,
            infoListState = infoListState,
            posterUrl = posterUrl
        )
        PosterExporterDialogIfShown(
            show = showPoster,
            media = shownSubject.media,
            onDismiss = { showPoster = false }
        )
        }
        }
    }

/**
 * Tells whether a host-selected subject is the person sheet's appearance tap.
 *
 * The origin key stays set while the appearance page is on the stack, so the
 * namespace comparison is what separates the tap itself from a later refresh
 * of a relation pushed above it. Kept out of the sheet so its Back handler and
 * long composition body do not absorb another branch.
 */
private fun DetailSubjectStack.isPersonAppearanceSelection(
    subject: AnimeDetailSubject,
    personOriginKey: String?
): Boolean = personOriginKey != null && subject.media.namespaceKey != personOriginKey

private fun updateCommentsTab(
    detailTabMemory: DetailPageTabMemory,
    shownSubject: AnimeDetailSubject,
    visible: Boolean,
    wasComments: Boolean
) {
    if (visible) {
        detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.COMMENTS)
    } else if (wasComments) {
        detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.INFO)
    }
}

private fun updateWatchOrderTab(
    detailTabMemory: DetailPageTabMemory,
    shownSubject: AnimeDetailSubject,
    visible: Boolean,
    wasWatchOrder: Boolean
) {
    if (visible) {
        detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.WATCH_ORDER)
    } else if (wasWatchOrder) {
        detailTabMemory.select(shownSubject.media.namespaceKey, DetailPageTab.INFO)
    }
}

@Composable
private fun PosterExporterDialogIfShown(
    show: Boolean,
    media: MediaNode,
    onDismiss: () -> Unit
) {
    if (show) {
        PosterExporterDialog(
            media = media,
            onDismiss = onDismiss
        )
    }
}
