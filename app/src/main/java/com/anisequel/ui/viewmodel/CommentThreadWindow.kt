package com.anisequel.ui.viewmodel

import com.anisequel.data.model.ActivityReply
import com.anisequel.data.model.ActivityReplyWindow
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.usecase.CommentWindow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Which part of a comment thread is on screen, and how the rest is reached.
 *
 * Split out of [CommentThreadStore] because the two halves have different reasons
 * to change. Everything that *writes* - posting, liking, editing, deleting, the
 * manage dialog - changes when AniList's mutations change. Everything here changes
 * when the *read* changes: how a page is aimed, what a refresh merges, when Older
 * is offered. They share one thing, the thread's state, so it is handed in rather
 * than duplicated; both halves write it through the same flow and neither gets to
 * keep a private copy that could disagree with the other.
 *
 * ## The window, in one paragraph
 *
 * Chat view asks AniList for one page of replies at a time instead of the whole
 * thread - the same trick every browser chat view of this conversation uses, and
 * for the same reason: `Activity(id:){replies}` has no arguments, so a thread with
 * nine hundred comments arrives as nine hundred comments. The newest rows live on
 * the last page, which is computed from the thread's own reply count; Older walks
 * backwards from there; and a background check re-reads the last page only.
 *
 * [CommentWindow] holds the arithmetic, which is why none of this needs a device to
 * test.
 */
internal class CommentThreadWindow(
    private val repository: AniListRepository,
    private val scope: CoroutineScope,
    private val isDemo: Boolean,
    private val state: MutableStateFlow<CommentThreadStore.CommentsState?>
) {

    /**
     * Where the thread most recently closed sat, and its rows.
     *
     * One entry, deliberately: this is the "I dismissed the sheet by accident"
     * case, not an offline cache. Keeping every thread would grow for as long as
     * the app is open and would need an eviction rule that nothing else here
     * wants; keeping the last one costs one list and makes the reopen instant -
     * and the reopen has to know which page it was on, or a reader who walked
     * back three pages is jumped to the newest message and told to scroll again.
     */
    private var cachedActivityId: Int? = null
    private var cachedReplies: List<ActivityReply> = emptyList()
    private var cachedWindow = ThreadWindow()

    /** The window position of a thread: what the server counted, and what was fetched. */
    private data class ThreadWindow(
        val replyCount: Int = 0,
        val oldestPage: Int = 1,
        val shownRows: Int = CommentWindow.INITIAL_ROWS
    )

    /**
     * The fetch for the currently open thread.
     *
     * Cancelled rather than merely ignored on the next open. The activity-id
     * guard below discards a response for a *different* thread, but opening the
     * same thread twice - close and reopen in quick succession, which is what a
     * dismiss-by-accident looks like - left two requests racing, and the older
     * one could land last and overwrite the newer thread's replies (including a
     * comment posted in between).
     */
    private var openJob: Job? = null

    /**
     * The background check for new comments that is in flight, if one is.
     *
     * See [checkForNewComments]: the poll fires on a timer, and a check that is
     * still running when the next one is due would count its own new rows twice.
     */
    private var checkJob: Job? = null

    /**
     * Bumped by local writes (post, edit, delete, like) so a read that started
     * before one cannot land afterwards and overwrite it with the server's older
     * copy. The activity-id guard only protects a different thread; this one
     * protects the same thread across a write.
     */
    private var mutationGeneration = 0

    /** Records a local write so reads started before it are discarded. */
    fun noteLocalMutation() {
        mutationGeneration++
    }

    /**
     * Opens the comment thread for [activityId] and loads it.
     *
     * If this is the thread that was just closed, its comments are drawn
     * immediately and the fetch becomes a refresh:
     * [CommentThreadStore.CommentsState.isLoading] stays false,
     * [CommentThreadStore.CommentsState.isRefreshing] is true, and a failure
     * leaves the rows where they are with `loadError` set.
     *
     * ## The two modes, and why both exist
     *
     * [chatView] picks between the window and the whole thread. In chat view the
     * sheet asks for one page - the last one, aimed with [knownReplyCount], the
     * feed card's own reply count - and offers Older from there. Without it the
     * sheet asks `Activity(id:){replies}`, which is AniList's entire comment list
     * in one response. The window is the default because it is strictly less work
     * on the thread the app was slow on; the whole-thread read stays because a
     * reader who turns chat view off in Settings means it, and because it is the
     * only shape that answers "show me this conversation at once".
     *
     * Aim is a guess and is treated as one: if the count that comes back sits on a
     * different page than the one asked for, the request is repeated at the real
     * page. A feed fetched five minutes ago is normally a few comments short of the
     * thread as it now stands, and opening a chat at the second-newest message with
     * the newest one hidden behind a tap would be a bug the reader would blame on
     * the app rather than on their own stale feed.
     *
     * [head] is the row the replies are answering, and only a message thread has one
     * - see [CommentThreadStore.CommentsState.head]. It rides the open rather than
     * being fetched, because the caller tapped the row that carries it.
     *
     * ## A reopen refreshes the newest end, it does not re-read the oldest page
     *
     * The cached rows are drawn immediately, and the fetch that follows is a
     * refresh of the page holding the newest comment the cache has - *not* a
     * first read of [ThreadWindow.oldestPage]. Those are different pages for a
     * reader who walked back with Older: aiming at the oldest page fetched one
     * page of the past and merged it as a first read, which replaced the whole
     * window with it. The thread reopened on its oldest loaded page, the newer
     * rows that were on screen a second ago vanished, and the conversation
     * appeared to jump backwards - and a reopen of a message thread did the same,
     * because messages go through this same window.
     *
     * The cached page is a page only a count can place, so the guess is the
     * cached count rather than [knownReplyCount]: the feed card's count may be
     * from before the last thing the reader read.
     */
    fun open(
        activityId: Int,
        knownReplyCount: Int,
        chatView: Boolean,
        head: ActivityReply? = null
    ) {
        openJob?.cancel()
        // A retry while the sheet is still open for this thread re-runs the
        // request over the rows and head already on screen. Resetting to an empty
        // state here blanked the very conversation the Retry was meant to repair.
        val existing = state.value?.takeIf { it.activityId == activityId }
        val isCached = cachedActivityId == activityId
        val seedReplies = when {
            existing != null -> existing.replies
            isCached -> cachedReplies
            else -> emptyList()
        }
        val seedWindow = when {
            existing != null -> ThreadWindow(
                replyCount = existing.replyCount,
                oldestPage = existing.oldestPage,
                shownRows = existing.shownRows
            )
            isCached -> cachedWindow
            else -> ThreadWindow(
                replyCount = knownReplyCount,
                oldestPage = CommentWindow.lastPage(knownReplyCount)
            )
        }
        // The newest page the cache holds, which is where a reopen refreshes from.
        // For a thread that was never closed this is the same page a first read
        // aims at, because `knownReplyCount` and the seeded count are one number.
        val seedAimPage = CommentWindow.lastPage(seedWindow.replyCount)
        state.value = if (existing != null) {
            existing.copy(
                isLoading = seedReplies.isEmpty(),
                isRefreshing = seedReplies.isNotEmpty(),
                replies = seedReplies,
                head = head ?: existing.head,
                isChatView = chatView,
                replyCount = seedWindow.replyCount,
                oldestPage = seedWindow.oldestPage,
                shownRows = if (chatView) seedWindow.shownRows else 0,
                isLoadingOlder = false,
                loadError = null,
                refreshError = null,
                windowError = null
            )
        } else {
            CommentThreadStore.CommentsState(
                activityId = activityId,
                isLoading = seedReplies.isEmpty(),
                isRefreshing = seedReplies.isNotEmpty(),
                replies = seedReplies,
                head = head,
                isChatView = chatView,
                replyCount = seedWindow.replyCount,
                oldestPage = seedWindow.oldestPage,
                shownRows = if (chatView) seedWindow.shownRows else 0
            )
        }
        val asRefresh = seedReplies.isNotEmpty()
        openJob = scope.launch {
            if (isDemo) {
                // The demo has no session and nobody commented on a fixture, so the
                // answer is an empty thread either way - and the shape it arrives in
                // must not decide which branch draws.
                state.update { current ->
                    current?.takeIf { it.activityId == activityId }?.copy(
                        isLoading = false,
                        isRefreshing = false,
                        shownRows = if (chatView) CommentWindow.INITIAL_ROWS else 0
                    )
                }
                return@launch
            }
            if (chatView) {
                loadWindow(
                    activityId = activityId,
                    page = seedAimPage,
                    guessCount = seedWindow.replyCount,
                    // A cache (or an open retry) with rows is a thread the reader
                    // was reading, so its fetch has to keep those rows and merge
                    // into them. An empty one has nothing to keep and opens as a
                    // first read.
                    asRefresh = asRefresh
                )
            } else {
                loadWholeThread(activityId)
            }
        }
    }

    /** The whole thread in one response - the read [CommentWindow] exists to avoid. */
    private suspend fun loadWholeThread(activityId: Int) {
        val generation = mutationGeneration
        val result = repositoryResult { repository.getActivityReplies(activityId) }
        val current = state.value?.takeIf { it.activityId == activityId } ?: return
        if (generation != mutationGeneration) {
            state.value = current.copy(isLoading = false, isRefreshing = false)
            return
        }
        state.value = result.fold(
            onSuccess = { replies ->
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    replies = replies.distinctBy { it.id },
                    replyCount = replies.size,
                    shownRows = 0,
                    loadError = null,
                    refreshError = null
                )
            },
            onFailure = { error ->
                val message = error.message ?: "Couldn't load comments."
                if (current.isRefreshing && current.replies.isNotEmpty()) {
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        refreshError = message
                    )
                } else {
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        loadError = message
                    )
                }
            }
        )
    }

    /**
     * Fetches one page of the thread and lands it.
     *
     * A first read re-aims once when the count that came back disagrees with the
     * page that was asked for: the aimed page was a guess, so its rows are not
     * the newest ones and are discarded.
     *
     * A refresh does *not* re-aim, because the page in hand is still the right
     * page - the thread only grew forward from it. When it grew exactly one page
     * past the page that was refreshed, that page is fetched and merged too, so
     * no page between the cache and the newest comments is skipped. A jump of
     * more than one page means the reader was away long enough for comments to
     * pile up on pages this sheet never fetched; there is no page in hand to
     * bridge that gap, and merging only the tail would leave a hole in the
     * conversation that nothing fills. That case opens the newest page as a fresh
     * window instead.
     *
     * [reaimed] is what keeps either walk from becoming a loop around a thread
     * that is being posted to while it is open, which is normal on a live thread.
     */
    private sealed interface WindowAction {
        data class Reload(val page: Int, val asRefresh: Boolean) : WindowAction
        data class MergeAndFollow(val nextPage: Int) : WindowAction
        data object Merge : WindowAction
    }

    /**
     * What a fetched page asks the window to do next.
     *
     * Split out of [loadWindow] so the re-aim/shrink/bridge rules are plain
     * branches over the window numbers rather than nested calls inside a
     * coroutine callback, and so each rule can be read as one sentence.
     */
    private fun windowAction(
        window: ActivityReplyWindow,
        page: Int,
        guessCount: Int,
        asRefresh: Boolean,
        reaimed: Boolean
    ): WindowAction {
        val newestPage = CommentWindow.lastPage(window.replyCount)
        if (!asRefresh && !reaimed &&
            CommentWindow.needsRetarget(guessCount, window.replyCount)
        ) {
            // The count says the newest replies are on another page. Fetch
            // that one instead, and only that one: a second re-aim would be
            // a loop around a thread that is being posted to while it is
            // open, which is normal on a live thread.
            return WindowAction.Reload(page = newestPage, asRefresh = false)
        }
        if (asRefresh && !reaimed && page > newestPage) {
            // The thread shrank since the page was cached (comments were
            // deleted), so the page asked for no longer exists. Fetch the
            // page that actually holds the newest replies instead of
            // merging an empty page over the rows on screen.
            return WindowAction.Reload(page = newestPage, asRefresh = true)
        }
        if (asRefresh && !reaimed && page < newestPage) {
            if (newestPage - page > 1) {
                // Comments kept arriving while the sheet was closed, on
                // pages that were never fetched. A refresh of the tail
                // would sit above the cached rows with the pages between
                // them missing, so this reopens at the newest page exactly
                // as a first open would. Older still walks back from there.
                return WindowAction.Reload(page = newestPage, asRefresh = false)
            }
            // Exactly one page ahead: land this page's rows first (it is
            // the page the cache ends on, so it fills the rows just below
            // the new ones), then ask for the page that follows it.
            return WindowAction.MergeAndFollow(nextPage = page + 1)
        }
        return WindowAction.Merge
    }

    private suspend fun loadWindow(
        activityId: Int,
        page: Int,
        guessCount: Int,
        asRefresh: Boolean = false,
        reaimed: Boolean = false
    ) {
        val generation = mutationGeneration
        val result = repositoryResult {
            repository.getActivityReplyWindow(activityId, page, CommentWindow.PAGE_SIZE)
        }
        val current = state.value?.takeIf { it.activityId == activityId } ?: return
        if (generation != mutationGeneration) {
            state.value = current.copy(isLoading = false, isRefreshing = false)
            return
        }
        result.fold(
            onSuccess = { window ->
                when (val action = windowAction(window, page, guessCount, asRefresh, reaimed)) {
                    is WindowAction.Reload -> loadWindow(
                        activityId = activityId,
                        page = action.page,
                        guessCount = window.replyCount,
                        asRefresh = action.asRefresh,
                        reaimed = true
                    )
                    is WindowAction.MergeAndFollow -> {
                        state.value = current.mergeWindow(window, isRefresh = true)
                        loadWindow(
                            activityId = activityId,
                            page = action.nextPage,
                            guessCount = window.replyCount,
                            asRefresh = true,
                            reaimed = true
                        )
                    }
                    WindowAction.Merge -> {
                        state.value = current.mergeWindow(window, isRefresh = asRefresh)
                    }
                }
            },
            onFailure = { error ->
                val message = error.message ?: "Couldn't load comments."
                state.value = if (asRefresh) {
                    current.copy(
                        isRefreshing = false,
                        refreshError = message,
                        lastCheckedAtMillis = System.currentTimeMillis()
                    )
                } else {
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        loadError = message
                    )
                }
            }
        )
    }

    /**
     * Merges a fetched page into the list.
     *
     * Ordering is the server's: replies arrive oldest-first, and the sheet draws
     * them that way with the newest at the bottom, like every other chat. A window
     * that overlaps what is already on screen replaces rather than appends, keyed
     * on the reply id - which is also what keeps the state's unique-id promise,
     * the one a `LazyColumn` key will throw on.
     */
    private fun CommentThreadStore.CommentsState.mergeWindow(
        window: ActivityReplyWindow,
        isRefresh: Boolean
    ): CommentThreadStore.CommentsState {
        val incoming = window.replies
        val prepending = window.page < oldestPage
        val merged = mergedReplies(
            onScreen = replies,
            incoming = incoming,
            page = window.page,
            oldestPage = oldestPage,
            isRefresh = isRefresh,
            replyCount = window.replyCount
        ).distinctBy { it.id }
        val unseen = unseenCount(replies, merged, isRefresh)
        return copy(
            isLoading = false,
            isRefreshing = false,
            replies = merged,
            replyCount = window.replyCount,
            oldestPage = if (merged.isEmpty()) 1 else nextOldestPage(window.page, oldestPage, isRefresh),
            shownRows = if (merged.isEmpty()) {
                0
            } else {
                grownWindowRows(
                    shownRows = shownRows,
                    fetchedRows = replies.size,
                    incomingRows = incoming.size,
                    unseen = unseen,
                    isRefresh = isRefresh,
                    prepending = prepending
                )
            },
            // A refresh merge can arrive while earlier new comments are still
            // unread below the fold; count what this merge added on top of them
            // instead of replacing the running total with only this delta.
            unseenNewComments = if (merged.isEmpty()) {
                0
            } else if (isRefresh) {
                unseenNewComments + unseen
            } else {
                unseenNewComments
            },
            lastCheckedAtMillis = System.currentTimeMillis(),
            // Each kind of request answers for its own failure only. An Older page
            // that arrived does not excuse a background check that did not, and the
            // banner left on screen has to name the request its Retry can actually
            // make again.
            windowError = if (isRefresh) windowError else null,
            refreshError = if (isRefresh) null else refreshError,
            loadError = if (isRefresh) loadError else null
        )
    }

    /**
     * Which of the three merges this page needs, because three different things
     * arrive under one name.
     *
     * A refresh of the newest page replaces everything from the oldest reply it
     * carried onward: that is what drops a deleted comment, picks up an edit and
     * notices a like changed - the userscript this imitates discovered the thread
     * by re-reading its tail rather than trusting its own copy.
     *
     * An Older page is *prepended*. It can never replace: the rows below it are the
     * ones the reader is looking at, and a page of comments from an hour earlier
     * arriving on its own would leave the thread with a hole where the present was.
     *
     * Anything else is the re-aim, and the page aimed at with a stale count is
     * discarded because it was never the newest one.
     */
    private fun mergedReplies(
        onScreen: List<ActivityReply>,
        incoming: List<ActivityReply>,
        page: Int,
        oldestPage: Int,
        isRefresh: Boolean,
        replyCount: Int
    ): List<ActivityReply> = when {
        // An empty newest page with a zero count means the thread itself is empty
        // now, so the old rows have to go rather than stay as ghosts of deleted
        // comments. An empty page with a non-zero count is a thread that shrank
        // past this page, which loadWindow re-aims before reaching here.
        incoming.isEmpty() && isRefresh -> if (replyCount == 0) emptyList() else onScreen
        isRefresh -> {
            val oldest = incoming.minOfOrNull { it.id }
            if (oldest == null) onScreen else onScreen.filter { it.id < oldest } + incoming
        }
        page < oldestPage -> incoming + onScreen
        else -> incoming
    }

    /**
     * How many merged rows were not on screen before this refresh - the number the
     * "N new" pill prints. Only a refresh can find new rows: an Older page is
     * already on the reader's other side, and counting it would announce comments
     * the reader just asked for as though they had arrived unseen.
     */
    private fun unseenCount(
        previous: List<ActivityReply>,
        merged: List<ActivityReply>,
        isRefresh: Boolean
    ): Int = if (!isRefresh) {
        0
    } else {
        merged.count { reply -> previous.none { it.id == reply.id } }
    }

    /**
     * The window after the merge.
     *
     * A refresh grows the window by what arrived, but only for a reader who had
     * scrolled up into rows that were fetched and not drawn: taking in new comments
     * silently is the same as moving their place. A reader parked at the newest end
     * wants the new rows, not a taller window.
     *
     * An Older page grows by the rows it prepended - the window is counted from the
     * newest end, so a page that arrives above it has to be inside the number or the
     * reader presses Older and sees nothing.
     */
    private fun grownWindowRows(
        shownRows: Int,
        fetchedRows: Int,
        incomingRows: Int,
        unseen: Int,
        isRefresh: Boolean,
        prepending: Boolean
    ): Int = when {
        isRefresh && unseen > 0 &&
            CommentWindow.visibleRowCount(fetchedRows, shownRows) < fetchedRows ->
            CommentWindow.grownRowCount(shownRows, unseen)
        !isRefresh && prepending -> shownRows + incomingRows
        else -> shownRows
    }

    /**
     * The oldest page now in hand. An Older page moves the marker back; a refresh
     * keeps it where it was (it re-read the newest end, not an older one); the
     * re-aim replaces it with the page that was actually fetched.
     */
    private fun nextOldestPage(page: Int, oldestPage: Int, isRefresh: Boolean): Int = when {
        page < oldestPage -> page
        isRefresh -> oldestPage
        else -> page
    }

    /**
     * Shows the page of comments older than the oldest one on screen.
     *
     * Rows already fetched but not drawn are revealed first, without a request:
     * the reader pressing Older twice should not pay twice for the same page.
     */
    fun loadOlder() {
        val current = state.value ?: return
        if (current.isLoadingOlder || !current.isChatView) return
        if (CommentWindow.visibleRowCount(current.replies.size, current.shownRows) <
            current.replies.size
        ) {
            state.value = current.copy(
                shownRows = (current.shownRows + CommentWindow.PAGE_SIZE)
                    .coerceAtMost(current.replies.size)
            )
            return
        }
        val page = CommentWindow.olderPage(current.oldestPage) ?: return
        // [CommentWindow.hasOlder] is asked about the page that is *on screen*, and
        // works out for itself whether an older one exists. Handing it `page` - which
        // `olderPage` had already moved back one - made it do that twice, so the walk
        // stopped one page short: at oldestPage 2 it answered "nothing older" and the
        // first 25 comments of any thread longer than 50 were unreachable, while the
        // row above the list still said "Older 25" and did nothing when tapped.
        if (!CommentWindow.hasOlder(
                page = current.oldestPage,
                replyCount = current.replyCount,
                loadedCount = current.replies.size
            )
        ) return
        state.value = current.copy(isLoadingOlder = true, windowError = null)
        val generation = mutationGeneration
        scope.launch {
            val result = repositoryResult {
                repository.getActivityReplyWindow(current.activityId, page, CommentWindow.PAGE_SIZE)
            }
            val latest = state.value?.takeIf { it.activityId == current.activityId } ?: return@launch
            if (generation != mutationGeneration) {
                state.value = latest.copy(isLoadingOlder = false)
                return@launch
            }
            result.fold(
                onSuccess = { window ->
                    // The merge already grew the window by what it prepended, so
                    // this only clears the busy flag: adding the count again here is
                    // how a second Older press showed rows the fetch had never made.
                    val merged = latest.mergeWindow(window, isRefresh = false)
                    state.value = merged.copy(isLoadingOlder = false)
                },
                onFailure = { error ->
                    state.value = latest.copy(
                        isLoadingOlder = false,
                        windowError = error.message ?: "Couldn't load older comments."
                    )
                }
            )
        }
    }

    /**
     * Checks the newest page again for comments that arrived since it was drawn.
     *
     * Called on a timer by the sheet while it is visible, and once when the app
     * comes back to the foreground. [atBottom] decides what happens to what is
     * found: a reader parked at the newest message is shown the new rows as they
     * land, and one who is reading further up gets
     * [CommentThreadStore.CommentsState.unseenNewComments] instead of having their
     * place taken.
     */
    fun checkForNewComments(atBottom: Boolean) {
        val current = state.value ?: return
        if (isDemo || !current.isChatView || current.isLoading || current.isRefreshing || current.isPosting) return
        // A request already out means this one would be answered against rows the
        // first is about to merge in, and the second count of "what is new" is then
        // zero - the pill a reader was owed disappears. The guard is a job rather
        // than `isRefreshing` because that flag is the sheet's "the rows are still
        // readable" signal, and a background check that ended on an early return
        // would leave it set and the header spinning.
        if (checkJob?.isActive == true) return
        checkJob = scope.launch {
            loadWindow(
                activityId = current.activityId,
                page = CommentWindow.lastPage(current.replyCount),
                guessCount = current.replyCount,
                asRefresh = true
            )
            if (atBottom) {
                state.update { latest ->
                    latest?.takeIf { it.activityId == current.activityId }
                        ?.copy(unseenNewComments = 0)
                }
            }
        }
    }

    /**
     * Re-reads the newest page because the reader asked, rather than because a
     * timer said to.
     *
     * The sheet's Refresh control. It is the same request the poll makes, and it
     * obeys the same two rules: one at a time, because two checks landing over each
     * other count the same new comment twice and the pill lies; and the newest page
     * only, because AniList holds an account at roughly 30 requests a minute and a
     * reader who taps Refresh three times in a second is spending a budget every
     * other screen in this app shares. So a tap while a check is in flight does
     * nothing at all rather than queueing a second request - the spinner that is
     * already turning is the answer to the tap.
     */
    fun refreshNow(atBottom: Boolean) {
        val current = state.value ?: return
        if (isDemo || current.isLoading || current.isRefreshing || current.isPosting) return
        if (checkJob?.isActive == true) return
        if (!current.isChatView) {
            // Whole-thread mode re-reads the whole thread; a control that did
            // nothing for a reader who turned chat view off in Settings would be a
            // button that can only fail, which is the rule every other composer
            // control here is held to.
            state.value = current.copy(isRefreshing = true, refreshError = null)
            checkJob = scope.launch { loadWholeThread(current.activityId) }
            return
        }
        // A user-initiated refresh needs the same visible feedback as the
        // whole-thread path above. The background poll must stay silent, which is
        // why checkForNewComments never sets this flag.
        state.value = current.copy(isRefreshing = true, refreshError = null)
        checkJob = scope.launch {
            loadWindow(
                activityId = current.activityId,
                page = CommentWindow.lastPage(current.replyCount),
                guessCount = current.replyCount,
                asRefresh = true
            )
            if (atBottom) {
                state.update { latest ->
                    latest?.takeIf { it.activityId == current.activityId }
                        ?.copy(unseenNewComments = 0)
                }
            }
        }
    }

    /** Brings the comments that arrived into view and clears the pending count. */
    fun revealNewComments() {
        val current = state.value ?: return
        if (current.unseenNewComments == 0) return
        state.value = current.copy(unseenNewComments = 0)
    }

    /** Records what the open thread was showing, called as the sheet closes. */
    fun capture(closed: CommentThreadStore.CommentsState) {
        cachedActivityId = closed.activityId
        cachedReplies = closed.replies
        cachedWindow = ThreadWindow(closed.replyCount, closed.oldestPage, closed.shownRows)
    }

    /**
     * Drops a reply from the last-closed snapshot.
     *
     * The delete's answer can land after the sheet is gone - the normal thing to do
     * after tapping Delete is to swipe the thread away - and `capture` ran before
     * it. Without this the snapshot still held the removed comment, so reopening
     * the thread drew it again until the refresh landed, and a refresh that failed
     * left it there for good. The count moves with it for the same reason: the
     * window's arithmetic has to describe the rows it is holding.
     */
    fun forgetReply(activityId: Int, replyId: Int) {
        if (cachedActivityId != activityId) return
        cachedReplies = cachedReplies.filterNot { it.id == replyId }
        cachedWindow = cachedWindow.copy(
            replyCount = (cachedWindow.replyCount - 1).coerceAtLeast(0)
        )
    }

    /**
     * Records a reply posted after the sheet closed.
     *
     * The mutation's answer can land once the reader has already dismissed the
     * thread - posting and swiping away is normal - and `capture` ran before it.
     * Without this the snapshot reopens without the comment the notice just
     * confirmed, which reads as "the post did not stick" until a refresh replaces
     * the cache.
     */
    fun rememberReply(activityId: Int, reply: ActivityReply) {
        if (cachedActivityId != activityId) return
        cachedReplies = cachedReplies.filterNot { it.id == reply.id } + reply
        cachedWindow = cachedWindow.copy(
            replyCount = cachedWindow.replyCount + 1,
            shownRows = if (cachedWindow.shownRows > 0) {
                cachedWindow.shownRows + 1
            } else {
                cachedWindow.shownRows
            }
        )
    }

    companion object {
        /**
         * How often an open, visible sheet asks whether the thread has new
         * comments.
         *
         * Fifteen seconds is the interval the browser chat views settled on, and it
         * is roughly the right compromise here: long enough that a reader who leaves
         * a thread open for ten minutes spends forty seconds of AniList's
         * ~30-requests-a-minute budget on it rather than three hundred, short
         * enough that a reply to the reader's own comment shows up while the
         * conversation is still on screen.
         */
        const val POLL_INTERVAL_MILLIS = 15_000L
    }
}
