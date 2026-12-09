package com.anisequel.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.anisequel.data.model.ActivityReply
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.model.UserActivityPage
import com.anisequel.data.network.AniListErrorKind
import com.anisequel.data.network.AniListException
import com.anisequel.data.repository.AniListRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * State holder for the Activity tab: somebody's list history, newest first.
 *
 * ## Why it does not load until it is asked
 *
 * The feed is a second and third request that a person who opened their profile
 * to look at their favourites does not need, and it is the only thing on this
 * screen that can be *long* - twenty-five entries per page, page after page. It
 * is fetched when the Activity tab is selected rather than in `init`, which is
 * the same rule the repository's caches exist to support: a profile the user
 * glanced at must not have spent AniList's request budget on a scrollback.
 *
 * ## Pagination
 *
 * [loadNextPage] exists and the screen calls it as the list nears its end. It is
 * one page per call rather than a loop, because the alternative is a screen that
 * silently pulls twenty pages while nobody is watching.
 *
 * Whether there is another page is AniList's `pageInfo.hasNextPage`, carried up
 * from the repository. It used to be derived here from "the last page had fewer
 * rows than we asked for", which is wrong whenever the repository filters a row
 * out - one list update for removed media could end a feed that still had
 * entries behind it.
 */
class UserActivityViewModel(
    private val aniListRepository: AniListRepository,
    /**
     * Whose activity this is.
     *
     * Required, and nullable-safe: a feed is only addressable by id - AniList has
     * no "activity by username" - so a profile opened without one can show the
     * favourites but cannot show a feed, and says so rather than loading the
     * wrong person's.
     */
    private var userId: Int?,
    /**
     * The signed-in account's id, when there is one.
     *
     * Used for one thing: deciding whether a comment in a thread is the reader's
     * own, and therefore whether the manage menu may be offered. It is *not*
     * [userId]: a comment is written by the viewer, but the thread hangs off a
     * profile that is usually somebody else's. Null means the question cannot be
     * answered - signed out, or a route that did not know it - and every
     * comment then simply has no menu, which is the safe half of the choice: the
     * server enforces ownership anyway, so the wrong half would be a Delete that
     * can only fail.
     */
    private val viewerId: Int? = null,
    private val isDemo: Boolean = false,
    /**
     * True for the friends feed: everyone the viewer follows, not one person.
     *
     * A flag rather than a second ViewModel because every other part of this
     * class - paging, refresh-over-rows, optimistic likes, the comment thread,
     * the likers sheet - is identical and has been debugged once. The only
     * differences are whose feed the repository is asked for and that there is
     * no id to require; both are decided in [fetch].
     *
     * The author of each row comes from the row itself in this mode
     * (`ProfileActivity.user`), because every card is a different person.
     */
    private val followingOnly: Boolean = false,
    /**
     * True for the site-wide stream: everybody's list edits and text posts, newest
     * first, with no relation to who the reader follows.
     *
     * A third flag rather than a value on `followingOnly`, because the two are not
     * the same question - one asks whose follow list to read, the other asks whether
     * to filter at all - and a single enum would have to be threaded through the
     * factory, the demo fixtures and the cache keys to say what two booleans say at
     * the one place they are read.
     */
    private val globalFeed: Boolean = false
) : ViewModel() {

    sealed interface ActivityState {
        /** Not fetched yet - the tab has not been opened, or there is no id. */
        data object Idle : ActivityState
        data class Loading(val message: String = "Loading recent activity...") : ActivityState
        data class Success(
            val activities: List<ProfileActivity>,
            val isLoadingMore: Boolean = false,
            /**
             * Whether AniList said there is another page.
             *
             * Read from `Page.pageInfo.hasNextPage` in the repository and never
             * inferred from a page's size: the feed drops union members and
             * updates for removed media, so a full server page can arrive short.
             */
            val hasMore: Boolean = false,
            /**
             * A refresh is in flight over rows that are already on screen.
             *
             * [refresh] keeps the feed visible while it fetches, so a list write
             * that makes the viewer's own feed stale no longer blanks twenty-five
             * cards into the loading skeleton and back. This flag is what tells
             * the tab to say something is happening without taking the rows away.
             */
            val isRefreshing: Boolean = false,
            /**
             * Why the last refresh over existing rows failed, or null.
             *
             * Kept apart from [loadMoreError] because the two retries fetch
             * different pages: retrying the footer appends the next page, while
             * retrying this re-reads page one over rows that are still valid. The
             * tab renders this as a compact row above the feed - a refresh that
             * fails is not a reason to throw away rows the reader has already got,
             * and not a reason to say nothing either.
             */
            val refreshError: String? = null,
            /**
             * Activity ids whose like request is still unanswered.
             *
             * In the state rather than in a mutable set beside it so the card can
             * disable its own button on the frame the tap lands: two taps before
             * the first response would toggle twice, and AniList would be right to
             * end up back where it started while the UI showed one change.
             */
            val pendingLikes: Set<Int> = emptySet(),
            /**
             * Why the *next page* failed, or null when it has not.
             *
             * This exists because a failed page used to leave no trace at all. The
             * append branch kept the rows it had, cleared the footer spinner, and
             * discarded the error - and pagination is driven by
             * `LaunchedEffect(shouldPage)`, where `shouldPage` is a `derivedStateOf`
             * over scroll geometry. A reader parked at the bottom of the feed leaves
             * it `true`, so the effect never re-fired: one offline blip or one 429
             * ended the feed for the rest of the session, with `hasMore` still true
             * and nothing on screen saying why. Recovering needed scrolling seven
             * rows away and back.
             *
             * The tab turns this into a retry row, so the way back is a tap rather
             * than a scroll nobody would think to make.
             */
            val loadMoreError: String? = null
        ) : ActivityState
        data class Error(val message: String, val isAuthError: Boolean = false) : ActivityState
    }

    /**
     * The likers sheet's state.
     *
     * The same shape the comment thread's state has, and nullable for the same
     * reason: the sheet's visibility is derived from the state, so there is no
     * frame where it is up with nothing under it. [activityId] is part of the
     * state so a slow response for a sheet the user already closed and replaced
     * with another activity's is discarded rather than painted over the new one.
     *
     * There is no posting side here - a like is toggled from the card - so unlike
     * the comment thread there is no in-flight or error-writing field.
     */
    data class LikersState(
        val activityId: Int,
        /**
         * Set when the sheet shows who liked a **comment** rather than who liked the
         * activity. The guard is the pair: a response for a comment of a thread the
         * reader already closed must not paint over the thread they opened next.
         */
        val replyId: Int? = null,
        val isLoading: Boolean = false,
        val likers: List<FollowUser> = emptyList(),
        val loadError: String? = null
    )

    private val _state = MutableStateFlow<ActivityState>(ActivityState.Idle)
    val state: StateFlow<ActivityState> = _state.asStateFlow()

    /**
     * The one comment thread that can be open at a time.
     *
     * Everything about it - the state, the load, and the four writes - lives in
     * [CommentThreadStore] rather than in this class: see its KDoc for why the
     * split is made. This ViewModel keeps the delegating calls because it stays
     * the one state holder the profile screen talks to, and because the feed is
     * the thread's one collaborator: a post or a delete moves the feed card's
     * reply count, which the store reports back through its callback.
     */
    private val commentThread = CommentThreadStore(
        repository = aniListRepository,
        scope = viewModelScope,
        isDemo = isDemo,
        viewerId = viewerId,
        onReplyCountDelta = { activityId, delta -> adjustReplyCount(activityId, delta) }
    )

    val comments: StateFlow<CommentThreadStore.CommentsState?> get() = commentThread.state

    private val _likers = MutableStateFlow<LikersState?>(null)
    val likers: StateFlow<LikersState?> = _likers.asStateFlow()

    /**
     * The new-activity composer.
     *
     * Its state and its one write live in [ActivityComposerStore] rather than here:
     * see that file's KDoc for the split. This ViewModel keeps the delegating calls
     * because it is the one state holder the profile screen talks to, and the feed
     * is the composer's one collaborator - a posted activity lands at the top of it.
     */
    private val composerStore = ActivityComposerStore(
        repository = aniListRepository,
        scope = viewModelScope,
        enabled = !isDemo && !followingOnly && !globalFeed && viewerId != null,
        onPosted = { post -> insertPostedActivity(post) }
    )

    val composer: StateFlow<ActivityComposerStore.ComposerState?> get() = composerStore.state

    /**
     * Whether this feed may post a new activity.
     *
     * False for the friends and site-wide feeds, which are *selections* rather than
     * somebody's page, and false without a session. The screen also hides the
     * control off the viewer's own profile; this is the half a caller cannot forget.
     */
    val canCompose: Boolean get() = composerStore.enabled

    /**
     * The detail sheet's store is not held here.
     *
     * An activity row's own media node is a thin summary - title, cover, format,
     * episodes - and the sheet's query is what fills in the synopsis, ratings and
     * tags. That query used to run through a store of this ViewModel's own, which
     * meant the same title opened from the profile and from the Library was two
     * fetches and two caches. The navigation owns the one store and hands it to the
     * screen; see `MediaDetailHost`.
     */

    private var loadJob: Job? = null
    private var nextPage = 1
    private var started = false

    /**
     * The mutation version whose effect this ViewModel has already applied.
     *
     * Null until the flow's first emission. That emission is the repository's
     * current value - the count of writes made before this feed existed - not a
     * change, so it is recorded and otherwise ignored. Reacting to it would
     * refetch a feed the tab had just loaded.
     */
    private var seenListMutationVersion: Long? = null

    init {
        viewModelScope.launch {
            aniListRepository.listMutationVersion.collect { version ->
                val previous = seenListMutationVersion
                seenListMutationVersion = version
                if (previous == null || version == previous) return@collect
                onListsChanged()
            }
        }
    }

    /**
     * Reloads the viewer's own feed after a list write, and nothing else.
     *
     * ## Why the feed needs telling at all
     *
     * [loadFirstPage] deliberately does not refetch when the tab is re-entered,
     * and the feed pages live in this ViewModel's state rather than in the
     * repository's cache. So a title planned from the dashboard - or from a
     * title page opened on this very profile - changed the account and left the
     * Activity tab showing the list as it was before, indefinitely. The write is
     * the one reliable moment to fetch it again.
     *
     * ## Why only the viewer's own feed
     *
     * A write is addressed to the reader's account. Somebody else's feed cannot
     * have changed, and refetching it would spend one of AniList's ~30 requests
     * a minute to draw the same rows - while the reader is standing on a
     * stranger's profile. [viewerId] is null on a route that does not know the
     * session (the demo, or a signed-out scan), and then the question cannot be
     * answered, so nothing is refetched.
     *
     * [started] is the "was there anything to reload" question: a mutation while
     * the tab has never been opened must not fetch a feed nobody asked for.
     */
    private fun onListsChanged() {
        if (!started || isDemo) return
        if (userId == null || userId != viewerId) return
        fetch(forceRefresh = true)
    }

    /**
     * Updates the user id once resolved from a profile overview scan.
     *
     * ## Why this does not fetch
     *
     * It used to treat `Idle` as "go and get it", and `Idle` is this flow's
     * *initial* state - so the id arriving from the profile overview started a
     * fetch immediately, as soon as the header was on screen and before the reader
     * had touched the Activity tab. On the one route where the id is scanned rather
     * than known up front - a profile opened by name - that spent a request per
     * profile the reader merely glanced at.
     *
     * The KDoc on [loadFirstPage] says the feed is fetched when the tab is selected
     * precisely so that "a profile the user glanced at must not have spent AniList's
     * request budget on a scrollback". The tab calls `loadFirstPage` itself, so
     * dropping the fetch here costs the reader nothing and the API one request
     * they did not ask for.
     *
     * `Error` and `Loading` are still reloaded: those are states where a fetch was
     * genuinely wanted - a retry, or one that started before the id was known.
     */
    fun updateUserId(newUserId: Int) {
        if (this.userId == newUserId) return
        this.userId = newUserId
        val current = _state.value
        if (current is ActivityState.Error || current is ActivityState.Loading) {
            started = false
            loadFirstPage(forceRefresh = true)
        }
    }

    /**
     * Whether this feed is addressed by one person's id.
     *
     * [followingOnly] and [globalFeed] are *selections* - everyone the viewer
     * follows, or the whole site - so neither is a profile and neither has an id
     * to require. This used to be spelled out as
     * `userId == null && !isDemo && !followingOnly` in both call sites below, and
     * the site-wide feed was added as a third mode without being added to that
     * list. Opening Global therefore matched the "no id" guard: [loadFirstPage]
     * set the state to [ActivityState.Loading] and returned, and because nothing
     * had been asked for the spinner never resolved. One predicate, read by both
     * places, is the difference between a mode that is a mode and a mode that is
     * three copies of the same condition waiting to disagree.
     */
    private fun requiresUserId(): Boolean = !isDemo && !followingOnly && !globalFeed

    /**
     * Fetch the first page, once.
     *
     * Guarded rather than idempotent because the Activity tab is re-entered every
     * time the user taps it, and a re-entry that refetched would spend a request
     * to show the identical list - which is also what the repository's cache would
     * prevent, one layer too late to matter for the UI.
     */
    fun loadFirstPage(forceRefresh: Boolean = false) {
        if (started && !forceRefresh) return
        if (userId == null && requiresUserId()) {
            // A profile that has not resolved an id yet has nothing to ask for, but
            // reporting that as a load would leave the tab spinning with no request
            // behind it and nothing that can clear it.
            loadJob?.cancel()
            _state.value = ActivityState.Error(
                "This profile hasn't finished loading yet. Try again in a moment."
            )
            return
        }
        started = true
        fetch(forceRefresh)
    }

    fun loadNextPage() {
        val current = _state.value as? ActivityState.Success ?: return
        // Not while a refresh is running: [refresh] resets `nextPage` to one, so an
        // append racing it would fetch page one again and file it under page two.
        if (!current.hasMore || current.isLoadingMore || current.isRefreshing) return
        fetch(forceRefresh = false, appending = true)
    }

    /**
     * Re-reads the first page over whatever is already on screen.
     *
     * The tab's refresh path, and the one the list-write signal needs. It used to
     * go through [fetch]'s ordinary branch, which replaced the state with
     * [ActivityState.Loading] - so adding a title from the dashboard while
     * standing on the Activity tab dissolved twenty-five loaded cards into the
     * skeleton, then rebuilt them. Keeping the rows and marking them as refreshing
     * is both faster to look at and truthful: the old page is still valid until
     * the new one lands.
     */
    fun refresh() {
        if (!started) {
            loadFirstPage()
            return
        }
        fetch(forceRefresh = true)
    }

    /**
     * Refreshes the feed only if its tab has been opened at least once.
     *
     * The profile's refresh button is a page-level control, and the Activity tab is
     * deliberately not fetched until it is selected - see [loadFirstPage]. Wiring
     * that button straight to [refresh] would break that rule: tapping Refresh on
     * the Home tab would spend a feed request for a page nobody is looking at. This
     * is the variant that button calls, and it does nothing on a feed that has
     * never been started.
     */
    fun refreshIfStarted() {
        if (!started) return
        refresh()
    }

    fun retry() {
        started = false
        fetch(forceRefresh = true)
    }

    /** Opens the new-activity composer, if this feed may post one. */
    fun openComposer() = composerStore.open()

    /** Rewrites the composer's draft, clipped to `SaveTextActivity`'s ceiling. */
    fun updateComposerDraft(text: String) = composerStore.updateDraft(text)

    /** Closes the composer, unless its post is still in flight. */
    fun dismissComposer() = composerStore.dismiss()

    /** Posts the composer's draft as a text activity. */
    fun submitTextActivity() = composerStore.post()

    /**
     * Whether the creation hub - the + button's choice between a new activity and
     * a message - is open.
     *
     * Held here rather than in the tab because the hub sheet is a sibling of the
     * tab content, like the composer sheet it hands off to: a tab-local boolean
     * would tear the sheet down with the tab's `AnimatedContent` transition.
     * Opened only where [canCompose] holds, the same gate as the composer itself.
     */
    private val _creationHubOpen = MutableStateFlow(false)
    val creationHubOpen: StateFlow<Boolean> = _creationHubOpen.asStateFlow()

    fun openCreationHub() {
        if (canCompose) _creationHubOpen.value = true
    }

    fun dismissCreationHub() {
        _creationHubOpen.value = false
    }

    /**
     * Puts a just-posted activity at the top of the feed.
     *
     * A feed that has never loaded still shows the post - it is the one row the
     * reader just wrote and confirmed - and then asks for the first page over it so
     * the rest of the history arrives underneath. The id guard is what keeps the
     * insert from being undone by [refresh] on a profile whose owner id has not
     * resolved yet: there is no page to fetch for, but the post is still real.
     */
    private fun insertPostedActivity(post: ProfileActivity) {
        started = true
        val current = _state.value
        if (current is ActivityState.Success) {
            _state.value = current.copy(
                activities = (listOf(post) + current.activities).distinctBy { it.id }
            )
            return
        }
        _state.value = ActivityState.Success(activities = listOf(post), hasMore = false)
        if (userId != null || !requiresUserId()) refresh()
    }

    private fun fetch(forceRefresh: Boolean, appending: Boolean = false) {
        val currentId = userId
        if (currentId == null && requiresUserId()) {
            loadJob?.cancel()
            _state.value = ActivityState.Error(
                "AniList does not serve activity by name, and this profile was opened without an id."
            )
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // Whether this fetch is a refresh *over rows*, rather than a first
            // load. Decided before the state is touched, because that is the only
            // moment the answer is still "what was on screen when it started".
            val startedOverRows = !appending && _state.value is ActivityState.Success
            if (appending) {
                (_state.value as? ActivityState.Success)?.let {
                    _state.value = it.copy(isLoadingMore = true)
                }
            } else if (startedOverRows) {
                (_state.value as ActivityState.Success).let { current ->
                    _state.value = current.copy(
                        isRefreshing = true,
                        refreshError = null,
                        isLoadingMore = false,
                        loadMoreError = null
                    )
                }
            } else {
                _state.value = ActivityState.Loading()
            }

            // A refresh or retry is always page one; an append continues from the
            // cursor. The cursor is *not* reset by the callers any more: a refresh
            // that failed over existing rows used to rewind it to one while the
            // rows from pages two and three stayed on screen, so the next scroll
            // appended page one again. Only a successful page moves it (below),
            // which makes a redundant fetch impossible rather than merely deduped.
            val page = if (appending) nextPage else 1
            val result = when {
                isDemo && followingOnly -> Result.success(
                    UserActivityPage(
                        activities = aniListRepository.getDemoFollowingActivity(),
                        hasMore = false
                    )
                )
                isDemo -> Result.success(
                    UserActivityPage(
                        activities = aniListRepository.getDemoUserActivity(),
                        // The fixture is the whole feed. Claiming another page
                        // existed would put a spinner under it that never fills.
                        hasMore = false
                    )
                )
                globalFeed -> repositoryResult {
                    aniListRepository.getGlobalActivity(page, forceRefresh)
                }
                followingOnly -> repositoryResult {
                    aniListRepository.getFollowingActivity(page, forceRefresh)
                }
                else -> repositoryResult {
                    aniListRepository.getUserActivity(currentId!!, page, forceRefresh)
                }
            }

            result.fold(
                onSuccess = { feedPage ->
                    nextPage = page + 1
                    val previous = _state.value as? ActivityState.Success
                    val existing = previous?.activities.orEmpty()
                    // De-duplicated on the id because pages overlap whenever a new
                    // update lands between two requests - the list is ordered by
                    // update time, so a row fetched on both pages appears twice and
                    // a `LazyColumn` keyed on it would throw.
                    val combined = if (appending) existing + feedPage.activities else feedPage.activities
                    _state.value = ActivityState.Success(
                        activities = combined.distinctBy { it.id },
                        isLoadingMore = false,
                        // AniList's own pagination answer. Never a page-size count:
                        // a filtered page is shorter than the server's page without
                        // being the last one.
                        hasMore = feedPage.hasMore,
                        // Carried over so a page landing mid-like does not re-enable
                        // a button whose request is still in flight.
                        pendingLikes = previous?.pendingLikes.orEmpty(),
                        // Cleared on success, so a retry that works does not leave
                        // the failure row sitting under a feed that is growing.
                        loadMoreError = null
                    )
                },
                onFailure = { error ->
                    if (appending) {
                        // A failed *extra* page must not wipe the pages already
                        // read. It used to replace the whole state with an error
                        // screen, so one transient failure while scrolling threw
                        // away twenty-five loaded rows and showed a retry button
                        // where the feed had been. Keep the feed and clear the
                        // footer spinner - but *record* the failure, because
                        // discarding it left pagination with no way back: see
                        // [ActivityState.Success.loadMoreError].
                        (_state.value as? ActivityState.Success)?.let { current ->
                            _state.value = current.copy(
                                isLoadingMore = false,
                                loadMoreError = error.message
                                    ?: "Couldn't load more activity."
                            )
                        }
                    } else if (startedOverRows) {
                        // The refresh failed but the rows it was refreshing are
                        // still the best copy of the feed the app has. Keep them,
                        // and leave a retry the reader can see rather than
                        // pretending the feed is empty or current.
                        (_state.value as? ActivityState.Success)?.let { current ->
                            _state.value = current.copy(
                                isRefreshing = false,
                                refreshError = error.message ?: "Couldn't refresh activity."
                            )
                        }
                    } else {
                        _state.value = ActivityState.Error(
                            message = error.message ?: "Couldn't load recent activity.",
                            isAuthError = (error as? AniListException)?.kind == AniListErrorKind.INVALID_SESSION
                        )
                    }
                }
            )
        }
    }

    /**
     * Likes an activity if it is not liked, un-likes it if it is.
     *
     * Optimistic: the heart and the count move on the tap, and the server's
     * answer - which is the truth about the new state, not just an ack - settles
     * them. A failure puts the original row back, because the optimistic count was
     * a guess and the server just contradicted it.
     *
     * Refuses when `isLiked` is null (AniList did not answer it, which is what
     * happens with no session) and while a request for the same activity is still
     * in flight, so a double tap cannot toggle twice.
     */
    fun toggleLike(activityId: Int) {
        if (isDemo) return
        val current = _state.value as? ActivityState.Success ?: return
        if (activityId in current.pendingLikes) return
        val activity = current.activities.firstOrNull { it.id == activityId } ?: return
        val wasLiked = activity.isLiked ?: return

        val optimistic = activity.copy(
            isLiked = !wasLiked,
            likeCount = ((activity.likeCount ?: 0) + if (wasLiked) -1 else 1).coerceAtLeast(0)
        )
        replaceActivity(optimistic, addPending = activityId)

        viewModelScope.launch {
            repositoryResult { aniListRepository.toggleActivityLike(activityId) }.fold(
                onSuccess = { result ->
                    replaceActivity(
                        optimistic.copy(isLiked = result.isLiked, likeCount = result.likeCount),
                        removePending = activityId
                    )
                },
                onFailure = {
                    // Only the heart is put back, and it is undone on the row that
                    // is on screen *now*. Restoring the whole snapshot taken before
                    // the tap also restored the comment text, the counts and the
                    // media of a row a refresh had replaced while the request was
                    // out - the same failure the comment store's heart had, fixed
                    // there and left here.
                    restoreLike(activityId, wasLiked)
                }
            )
        }
    }

    /**
     * Opens the comment thread for [activityId].
     *
     * [knownReplyCount] is the feed card's own count, which aims the first page of a
     * windowed thread at its newest end; [chatView] is the reader's Settings switch,
     * handed in at the door so this class stays out of where preferences come from.
     */
    fun openComments(
        activityId: Int,
        knownReplyCount: Int = 0,
        chatView: Boolean = true,
        head: ActivityReply? = null
    ) = commentThread.open(activityId, knownReplyCount, chatView, head)

    /** Likes or un-likes one comment. */
    fun toggleReplyLike(replyId: Int) = commentThread.toggleReplyLike(replyId)

    /** Reveals the next page of older comments in an open thread. */
    fun loadOlderComments() = commentThread.loadOlder()

    /** Takes in the comments a background check found. */
    fun revealNewComments() = commentThread.revealNewComments()

    /** Checks the newest page once; the flag says whether the reader is at the end. */
    fun checkForNewComments(atBottom: Boolean) = commentThread.checkForNewComments(atBottom)

    /** Re-reads the open thread because the reader tapped Refresh in the sheet. */
    fun refreshComments(atBottom: Boolean) = commentThread.refreshNow(atBottom)

    /** How long the comment sheet waits between its background checks. */
    val commentPollIntervalMillis: Long get() = commentThread.pollIntervalMillis

    fun closeComments() = commentThread.close()

    /**
     * Opens the likers sheet for [activityId] and loads who liked it.
     *
     * A failure is swallowed into the sheet's error line rather than the feed's
     * error screen: reading who liked something is a read, and a read that does
     * not arrive must not throw away the twenty-five cards already on screen.
     * The demo feed answers with an empty list, the same way [openComments] does,
     * because it has no session and nobody actually liked the fixture.
     */
    fun openLikers(activityId: Int) {
        _likers.value = LikersState(activityId = activityId, isLoading = true)
        viewModelScope.launch {
            val result = if (isDemo) {
                Result.success(emptyList())
            } else {
                repositoryResult { aniListRepository.getActivityLikes(activityId) }
            }
            // Discard a response for a sheet the user has already closed or
            // replaced: the state is only written if it is still this activity.
            val current = _likers.value?.takeIf { it.activityId == activityId } ?: return@launch
            result.fold(
                onSuccess = { likers ->
                    _likers.value = current.copy(isLoading = false, likers = likers, loadError = null)
                },
                onFailure = { error ->
                    _likers.value = current.copy(
                        isLoading = false,
                        loadError = error.message ?: "Couldn't load likes."
                    )
                }
            )
        }
    }

    fun dismissLikers() {
        _likers.value = null
    }

    /**
     * Opens the likers sheet for one comment.
     *
     * The same sheet and the same rows: `ActivityReply.likes` is the identical
     * unpaginated `[User]` an activity's is, so only the id differs.
     */
    fun openReplyLikers(activityId: Int, replyId: Int) {
        _likers.value = LikersState(activityId = activityId, replyId = replyId, isLoading = true)
        viewModelScope.launch {
            val result = if (isDemo) {
                Result.success(emptyList())
            } else {
                repositoryResult { aniListRepository.getActivityReplyLikers(replyId) }
            }
            val current = _likers.value?.takeIf { it.replyId == replyId } ?: return@launch
            _likers.value = result.fold(
                onSuccess = { likers -> current.copy(isLoading = false, likers = likers, loadError = null) },
                onFailure = { error ->
                    current.copy(isLoading = false, loadError = error.message ?: "Couldn't load likes.")
                }
            )
        }
    }

    /** Re-runs whichever likers read the open sheet asked for. */
    fun retryLikers() {
        val current = _likers.value ?: return
        val replyId = current.replyId
        if (replyId != null) openReplyLikers(current.activityId, replyId) else openLikers(current.activityId)
    }

    /** Posts [text] as a comment on the open thread. */
    fun postComment(text: String) = commentThread.post(text)

    /** Opens the manage dialog for [replyId] - if it is yours to manage. */
    fun openReplyActions(replyId: Int) = commentThread.openReplyActions(replyId)

    /** Moves the manage dialog to [mode]. */
    fun setReplyActionMode(mode: CommentThreadStore.ReplyAction.Mode) =
        commentThread.setReplyActionMode(mode)

    /** Rewrites the edit draft as the reader types. */
    fun updateReplyActionDraft(text: String) = commentThread.updateReplyActionDraft(text)

    /** Saves the draft over the comment the dialog was opened for. */
    fun submitReplyEdit() = commentThread.submitReplyEdit()

    /** Deletes the comment the dialog was opened for. */
    fun submitReplyDelete() = commentThread.submitReplyDelete()

    /** Closes the manage dialog. */
    fun dismissReplyAction() = commentThread.dismissReplyAction()

    /** Rewrites the one activity in the loaded page, and its in-flight marker. */
    private fun replaceActivity(
        activity: ProfileActivity,
        addPending: Int? = null,
        removePending: Int? = null
    ) {
        val current = _state.value as? ActivityState.Success ?: return
        _state.value = current.copy(
            activities = current.activities.map { if (it.id == activity.id) activity else it },
            pendingLikes = current.pendingLikes
                .let { if (addPending != null) it + addPending else it }
                .let { if (removePending != null) it - removePending else it }
        )
    }

    /**
     * Puts a like back after the server refused it, touching only the like state.
     *
     * The optimistic move is undone rather than a snapshot written back: a refresh
     * that landed while the request was out may have changed anything else on the
     * row, and the count it refetched is the truthful one to undo *our* delta from.
     */
    private fun restoreLike(activityId: Int, liked: Boolean) {
        val current = _state.value as? ActivityState.Success ?: return
        _state.value = current.copy(
            activities = current.activities.map { row ->
                if (row.id != activityId) {
                    row
                } else {
                    row.copy(
                        isLiked = liked,
                        // The row currently shows the optimistic count; the inverse
                        // of the move that was applied gives the original back.
                        likeCount = ((row.likeCount ?: 0) + if (liked) 1 else -1)
                            .coerceAtLeast(0)
                    )
                }
            },
            pendingLikes = current.pendingLikes - activityId
        )
    }

    /**
     * Keeps the feed's reply count honest after a comment is posted or deleted.
     *
     * A delta rather than the old post-only `+1`: the count is the only piece of
     * the feed a comment touches, and a delete has to move it the other way or
     * the card keeps claiming a comment that is no longer there. Floored at zero
     * because the count AniList sent may already have been stale by the time the
     * thread was opened - a card saying `-1` would be a worse lie than one that
     * was already a little wrong.
     */
    private fun adjustReplyCount(activityId: Int, delta: Int) {
        val current = _state.value as? ActivityState.Success ?: return
        _state.value = current.copy(
            activities = current.activities.map {
                if (it.id == activityId) {
                    it.copy(replyCount = ((it.replyCount ?: 0) + delta).coerceAtLeast(0))
                } else {
                    it
                }
            }
        )
    }

    class Factory(
        private val aniListRepository: AniListRepository,
        private val userId: Int? = null,
        private val viewerId: Int? = null,
        private val isDemo: Boolean = false,
        private val followingOnly: Boolean = false,
        private val globalFeed: Boolean = false
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = UserActivityViewModel(
            aniListRepository = aniListRepository,
            userId = userId,
            viewerId = viewerId,
            isDemo = isDemo,
            followingOnly = followingOnly,
            globalFeed = globalFeed
        ) as T
    }
}