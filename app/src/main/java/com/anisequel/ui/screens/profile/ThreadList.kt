package com.anisequel.ui.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.ActivityReply
import com.anisequel.domain.usecase.CommentWindow
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.viewmodel.CommentThreadStore

/**
 * How long a comment fetch gets before its skeleton is allowed to paint.
 *
 * A thread opened from a warm feed often answers within a frame or two, and drawing
 * the skeleton on the first frame made that fast answer flash: three grey rows
 * appeared, the shimmer moved a few pixels, and the real comments replaced them.
 * Waiting a beat first means a fast thread never shows the skeleton at all, while
 * a slow one still gets the shape of the rows it is waiting for. The wait is well
 * under the time a reader reads as "working", so it does not turn a normal open
 * into a blank pause.
 */
internal const val COMMENT_SKELETON_REVEAL_DELAY_MILLIS = 180L

/**
 * Whether the comment skeleton has waited long enough to be worth drawing.
 *
 * Split out of the composable so the one decision a device cannot show a unit
 * test - "a fast answer never reaches the skeleton" - is a plain comparison. The
 * wait starts when a fetch begins and the remembered value resets on the next one.
 */
internal fun commentSkeletonDue(isLoading: Boolean, waitedMillis: Long): Boolean =
    isLoading && waitedMillis >= COMMENT_SKELETON_REVEAL_DELAY_MILLIS

/**
 * The list itself: which waiting state is drawn, the rows that sit above the
 * comments, the comments, and the pill that floats over the bottom of it all.
 *
 * Split out of the thread because the two have different reasons to change. The
 * thread works out *what* is on screen - the window, the depths, the grouping,
 * where the reader is parked; this draws the answer, so a new waiting state or a
 * new row type lands here and a new paging rule lands above. It also keeps the
 * branch count in either function small enough to read in one screen, which is
 * the difference between a list of states you can check and a wall you cannot.
 */
@Composable
@Suppress("LongParameterList")
internal fun ColumnScope.ThreadList(
    state: CommentThreadStore.CommentsState,
    viewerId: Int?,
    canPost: Boolean,
    listState: LazyListState,
    visible: List<ActivityReply>,
    replyDepths: Map<Int, Int>,
    continuations: Set<Int>,
    /** The comment the open composer is answering; see [CommentsThread]. */
    replyTargetId: Int? = null,
    onRetry: () -> Unit,
    onLoadOlder: () -> Unit,
    onReply: (ActivityReply) -> Unit,
    onQuote: (ActivityReply) -> Unit,
    onLikeReply: (Int) -> Unit,
    onManageReply: (Int) -> Unit,
    onShowCommentLikers: (Int) -> Unit,
    onRevealNewComments: () -> Unit,
    nowEpochSecond: Long?
) {
    val hiddenCount = CommentWindow.hiddenCount(state.replyCount, visible.size)
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
        // A new list per thread, for the reason the Library records on its own
        // grid: a lazy list keeps per-key animation state, and opening another
        // thread replaces every key in it. The outgoing comments then fade out
        // *over* the incoming skeleton - two threads on screen at once, which is
        // what opening threads quickly used to look like - and the new thread
        // inherits the old one's scroll position. The chat's "open at the newest
        // row" effect expects an empty list, not fifty rows of somebody else's
        // conversation.
        key(state.activityId) {
            // Held back for a beat: a cached thread never reaches this state, and an
            // uncached one that answers quickly should not rent the screen for a
            // skeleton it is about to replace. Keying the remembered wait on the
            // fetch resets it to zero in the same composition that starts the next
            // one, rather than leaving last fetch's 180 behind for a frame.
            var waitedMillis by remember(state.activityId, state.isLoading) {
                mutableLongStateOf(0L)
            }
            LaunchedEffect(state.activityId, state.isLoading) {
                if (state.isLoading) {
                    delay(COMMENT_SKELETON_REVEAL_DELAY_MILLIS)
                    waitedMillis = COMMENT_SKELETON_REVEAL_DELAY_MILLIS
                }
            }
            val showSkeleton = commentSkeletonDue(
                isLoading = state.isLoading,
                waitedMillis = waitedMillis
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                // The list is keyed by reply id, and a repeated key is a hard
                // `IllegalArgumentException` in Compose. The store guarantees one entry
                // per id; see `CommentsState.replies`.
                state = listState,
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                val head = state.head
                if (head != null) {
                    item(key = "thread_head", contentType = "head") {
                        ThreadHeadRow(
                            head = head,
                            canPost = canPost,
                            isReplyTarget = replyTargetId != null && head.id == replyTargetId,
                            onReply = onReply,
                            onQuote = onQuote,
                            nowEpochSecond = nowEpochSecond,
                            modifier = Modifier.animateItem(
                                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                            )
                        )
                    }
                }

                when {
                    state.isLoading -> if (showSkeleton) commentSkeletonItem()

                    state.replies.isEmpty() -> threadEmptyContent(
                        state = state,
                        hasHead = head != null,
                        canPost = canPost,
                        onRetry = onRetry
                    )

                    else -> threadReplyItems(
                        state = state,
                        viewerId = viewerId,
                        canPost = canPost,
                        visible = visible,
                        replyDepths = replyDepths,
                        continuations = continuations,
                        replyTargetId = replyTargetId,
                        hiddenCount = hiddenCount,
                        onRetry = onRetry,
                        onLoadOlder = onLoadOlder,
                        onReply = onReply,
                        onQuote = onQuote,
                        onLikeReply = onLikeReply,
                        onManageReply = onManageReply,
                        onShowCommentLikers = onShowCommentLikers,
                        nowEpochSecond = nowEpochSecond
                    )
                }
            }
        }

        // Floating over the bottom of the list. A row *in* the list would be below
        // the newest comment the reader has not seen yet, which is the wrong way
        // round for something that announces what arrived.
        //
        // Animated rather than appearing: the pill lands while the reader is in the
        // middle of a sentence, and a control that is simply *there* on the next
        // frame reads as something they missed. It springs up from the bottom and
        // leaves the same way; the count itself is the only thing that can change
        // while it is up, and that is a settled number rather than a ticker.
        //
        // Fully qualified: inside a `Box` within a `ColumnScope` function, the bare
        // name resolves to `ColumnScope.AnimatedVisibility`, which cannot be called
        // with the outer scope as an implicit receiver.
        androidx.compose.animation.AnimatedVisibility(
            visible = state.unseenNewComments > 0,
            enter = fadeIn(ExpressiveMotion.FastEffects) +
                scaleIn(initialScale = 0.8f, animationSpec = ExpressiveMotion.BouncySpatial),
            exit = fadeOut(ExpressiveMotion.FastEffects) +
                scaleOut(targetScale = 0.9f, animationSpec = ExpressiveMotion.FastSpatial),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
        ) {
            NewCommentsPill(
                count = state.unseenNewComments,
                onClick = {
                    onRevealNewComments()
                    // The pill promises the newest comments, so it takes the reader
                    // there: one frame for the revealed rows to be laid out, then a
                    // scroll to the last item (the head row is item 0, not a reply).
                    scope.launch {
                        withFrameNanos { }
                        val last = listState.layoutInfo.totalItemsCount - 1
                        if (last >= 0) listState.animateScrollToItem(last)
                    }
                }
            )
        }
    }
}

/**
 * The comment skeleton as one lazy item.
 *
 * Kept beside [ThreadList] rather than inline in its when: the hold-back is a
 * condition on the *branch*, and nesting the item under it only to indent it back
 * again makes the loading state harder to read than the rows it stands in for.
 */
private fun LazyListScope.commentSkeletonItem() {
    item(key = "loading", contentType = "loading") {
        // The rows that are coming, at the sizes they will have. A spinner here was
        // the one waiting state in the app whose shape was already known and thrown
        // away.
        //
        // The shimmer is owned by this item rather than by the sheet: an infinite
        // transition composed above the list kept ticking while comments were on
        // screen and while the editor covered them, for a skeleton that was not
        // drawn. Composed here, it exists only for as long as the waiting state
        // does.
        // The rows that replace it already fade in on the list's effect tokens; this
        // slot was the one that simply vanished, so the wait ended in a cut. On the
        // same pair the swap reads as one state becoming the next rather than as a
        // screen being swapped out.
        CommentRowsSkeleton(
            phase = rememberShimmerPhase(),
            modifier = Modifier.animateItem(
                // The placement spec too: without it this slot kept Compose's
                // default spring, so the skeleton moved on a different physics from
                // every row that replaced it and ignored the Motion style setting
                // while doing so.
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
}

/**
 * The message a thread answers, drawn with the same row as every reply.
 *
 * It comes before the waiting branches so the message stays readable while its
 * replies are still arriving, and so a failed reply fetch does not erase the thing
 * the reader tapped. No heart and no manage dot: a message's like is an activity
 * like, which this store cannot toggle, and its edit/delete are the inbox's own
 * actions, not a comment's.
 */
@Composable
private fun ThreadHeadRow(
    head: ActivityReply,
    canPost: Boolean,
    isReplyTarget: Boolean,
    onReply: (ActivityReply) -> Unit,
    onQuote: (ActivityReply) -> Unit,
    nowEpochSecond: Long?,
    /** The item's placement spring; see [CommentOlderRow]'s parameter of the same name. */
    modifier: Modifier = Modifier
) {
    CommentRow(
        reply = head,
        indent = 0,
        isContinuation = false,
        likePending = false,
        canManage = false,
        canReply = canPost && !head.user?.name.isNullOrBlank(),
        canQuote = canPost && !head.text.isNullOrBlank(),
        isReplyTarget = isReplyTarget,
        showLikes = false,
        onLike = {},
        onShowLikers = {},
        onReply = onReply,
        onQuote = { onQuote(head) },
        onManage = {},
        nowEpochSecond = nowEpochSecond,
        modifier = modifier
    )
}

/**
 * The two answers a thread with no replies can give.
 *
 * Only a thread with nothing above it can be wholly replaced by its failure or its
 * empty state. A message thread already has its first line drawn above, so "no
 * comments yet" under it would be a second answer to a question the head already
 * answers, and a load failure there is the banner below rather than the whole
 * screen. That branch used to be `Unit`, which left a failed reply fetch under a
 * message with nothing to retry and no sentence saying the answers were missing.
 */
private fun LazyListScope.threadEmptyContent(
    state: CommentThreadStore.CommentsState,
    hasHead: Boolean,
    canPost: Boolean,
    onRetry: () -> Unit
) {
    if (!hasHead) {
        if (state.loadError != null) {
            item(key = "load_error") {
                ThreadLoadError(message = state.loadError, onRetry = onRetry)
            }
        } else {
            item(key = "empty") {
                ThreadEmptyState(canPost = canPost)
            }
        }
        return
    }
    val note = state.bannerError
    if (note != null) {
        item(key = "empty_thread_error") {
            RefreshErrorBanner(message = note, onRetry = onRetry)
        }
    }
}

/**
 * The banner, the Older row and the replies themselves.
 *
 * Three different failures share one shape: an Older page that did not arrive, a
 * background check that did not, and a thread that never loaded all leave the rows
 * on screen readable, and all need a retry that does not throw away what the
 * reader is looking at. The retry itself differs, so the banner names the request
 * that failed rather than assuming the older one: one field for both kinds made a
 * failed refresh offer a Retry that walked the thread backwards instead of
 * fetching what had not arrived.
 */
private fun LazyListScope.threadReplyItems(
    state: CommentThreadStore.CommentsState,
    viewerId: Int?,
    canPost: Boolean,
    visible: List<ActivityReply>,
    replyDepths: Map<Int, Int>,
    continuations: Set<Int>,
    replyTargetId: Int?,
    hiddenCount: Int,
    onRetry: () -> Unit,
    onLoadOlder: () -> Unit,
    onReply: (ActivityReply) -> Unit,
    onQuote: (ActivityReply) -> Unit,
    onLikeReply: (Int) -> Unit,
    onManageReply: (Int) -> Unit,
    onShowCommentLikers: (Int) -> Unit,
    nowEpochSecond: Long?
) {
    val note = state.bannerError
    if (note != null) {
        val olderFailed = state.windowError != null
        // One stable key for the banner slot. It used to be three (`window_error`,
        // `refresh_error`, `load_error`), so a poll failing over a failed Older page
        // re-keyed the same row: Compose destroyed it and inserted a new one, which
        // ran the banner's fade *and* the placement spring of every reply below it -
        // the whole thread sliding up a notch because one sentence changed. The
        // message and the retry are chosen inside the item, where a change is a
        // recomposition of one text row.
        item(key = "thread_error") {
            RefreshErrorBanner(
                message = note,
                onRetry = if (olderFailed) onLoadOlder else onRetry
            )
        }
    }
    if (state.isChatView && hiddenCount > 0) {
        item(key = "older", contentType = "older") {
            CommentOlderRow(
                hiddenCount = hiddenCount,
                isLoading = state.isLoadingOlder,
                onClick = onLoadOlder,
                modifier = Modifier.animateItem(
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    }
    items(
        items = visible,
        key = { it.id },
        contentType = { "reply" }
    ) { reply ->
        // One answer to "did the viewer write this", used for two things: the row's
        // rail, and whether it gets the manage dot. They are the same fact, and a
        // comment that wears the rail without offering the dot - or the other way
        // round - is the two drifting apart.
        val isOwn = viewerId != null && reply.user?.id == viewerId
        ThreadReplyRow(
            reply = reply,
            indent = replyDepths[reply.id] ?: 0,
            isContinuation = reply.id in continuations,
            likePending = reply.id in state.pendingReplyLikes,
            canManage = isOwn,
            isOwnComment = isOwn,
            // The id, not the author's name: comparing names lit every comment the
            // same person had written, which is the opposite of "which one".
            isReplyTarget = replyTargetId != null && reply.id == replyTargetId,
            canPost = canPost,
            onLike = { onLikeReply(reply.id) },
            onShowLikers = { onShowCommentLikers(reply.id) },
            onReply = onReply,
            onQuote = { onQuote(reply) },
            onManage = { onManageReply(reply.id) },
            nowEpochSecond = nowEpochSecond
        )
    }
}

/**
 * How many rows the list draws above its first reply.
 *
 * The scroll that keeps a reader's place after an Older page lands has to count these
 * exactly the way the list does - head row, failure banner, Older row - or it lands
 * one, two or three rows off the comment it was aiming for. Top-level and shared for
 * that reason: the list emits these rows in this order, and this is the same rule read
 * from the outside.
 */
internal fun threadRowsAboveReplies(
    state: CommentThreadStore.CommentsState,
    drawnCount: Int
): Int {
    val hasBanner = state.bannerError != null
    val hasOlder = state.isChatView &&
        CommentWindow.hiddenCount(state.replyCount, drawnCount) > 0
    var rows = 0
    if (state.head != null) rows++
    if (hasBanner) rows++
    if (hasOlder) rows++
    return rows
}

/**
 * One reply, with the placement spring a live list needs.
 *
 * A comment that lands while the sheet is open arrives at the end, an Older page
 * prepends a block above, and a delete takes one out. Without the placement spring
 * every survivor jumped to its new index on that frame, which reads as the
 * conversation being redrawn rather than as the conversation moving. Same tokens
 * the library grid uses - a slide on the spatial spring, a fade on the effects
 * pair - so a list rearranges the one way in this app.
 */
@Composable
private fun LazyItemScope.ThreadReplyRow(
    reply: ActivityReply,
    indent: Int,
    isContinuation: Boolean,
    likePending: Boolean,
    canManage: Boolean,
    isOwnComment: Boolean,
    isReplyTarget: Boolean,
    canPost: Boolean,
    onLike: () -> Unit,
    onShowLikers: () -> Unit,
    onReply: (ActivityReply) -> Unit,
    onQuote: () -> Unit,
    onManage: () -> Unit,
    nowEpochSecond: Long?
) {
    CommentRow(
        reply = reply,
        indent = indent,
        isContinuation = isContinuation,
        likePending = likePending,
        canManage = canManage,
        isOwnComment = isOwnComment,
        isReplyTarget = isReplyTarget,
        // A reply is addressed by a leading `@name`, so without an author name
        // there is nothing to insert, even for a signed-in reader.
        canReply = canPost && !reply.user?.name.isNullOrBlank(),
        canQuote = canPost && !reply.text.isNullOrBlank(),
        onLike = onLike,
        onShowLikers = onShowLikers,
        onReply = onReply,
        onQuote = onQuote,
        onManage = onManage,
        nowEpochSecond = nowEpochSecond,
        modifier = Modifier.animateItem(
            placementSpec = ExpressiveMotion.DefaultSpatialOffset,
            fadeInSpec = ExpressiveMotion.ListItemFadeIn,
            fadeOutSpec = ExpressiveMotion.ListItemFadeOut
        )
    )
}
