package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.MediaNode
import com.anisequel.domain.usecase.ActivityCalendar
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.UserActivityViewModel

/**
 * Everything that differs between the two feeds the Activity tab can show.
 *
 * The profile's own history and the friends feed are the same screen with the
 * same cards, paging, skeleton and failure states - only whose rows they are,
 * what the heading says, and whether each card carries its own author differ.
 * Passing those differences as one object keeps [ProfileActivityTab] one
 * composable rather than two copies that would drift the first time a card or a
 * retry row changed.
 *
 * The author fields are for the profile feed: every card belongs to the person
 * whose profile is open, so the screen passes their name once instead of the
 * payload repeating it in every row. The friends feed leaves both null and each
 * card reads `ProfileActivity.user` instead.
 */
data class ActivityFeedSource(
    val state: UserActivityViewModel.ActivityState,
    val title: String,
    val icon: ImageVector,
    val emptyMessage: String,
    val onLoadFirstPage: () -> Unit,
    val onLoadNextPage: () -> Unit,
    val onRetry: () -> Unit,
    /**
     * Re-reads the first page over the rows already on screen.
     *
     * The retry offered by a failed refresh. Deliberately not [onRetry]: that
     * path is allowed to show the loading skeleton because there is nothing to
     * keep, whereas this one keeps the feed visible and swaps the rows in when
     * the new page lands.
     */
    val onRefresh: () -> Unit,
    val onLike: (Int) -> Unit,
    val onOpenComments: (activityId: Int, knownReplyCount: Int) -> Unit,
    val onOpenLikers: (Int) -> Unit,
    val calendar: ActivityCalendar? = null,
    /** The same history reshaped for the Wrap-Up entry card under the calendar. */
    val wrapUp: ActivityWrapUp? = null,
    /** Opens the Wrap-Up page; null when the host has no route to it. */
    val onOpenWrapUp: (() -> Unit)? = null,
    val userName: String? = null,
    val userAvatar: String? = null,
    /**
     * Opens the person a card is attributed to, or null when the card's author
     * cannot be somebody else - the profile feed, where the answer is "the page
     * you are already on".
     */
    val onOpenAuthor: ((FollowUser) -> Unit)? = null,
    /**
     * Opens the conversation with a card's author, or null where there is nobody
     * to message.
     *
     * Set on the friends and site-wide feeds, where every row is a different
     * person. The profile's own feed leaves it null: its author is the page's
     * owner, and on the viewer's own profile that is the viewer.
     */
    val onMessageAuthor: ((FollowUser) -> Unit)? = null,
    /**
     * Opens the new-activity composer, or null where there is nothing to post to.
     *
     * Only the viewer's own feed passes one: a text activity is written to the
     * viewer's account, so the control would be a button that files a post about
     * the reader under somebody else's name on their page. See
     * `UserActivityViewModel.canCompose`.
     */
    val onCompose: (() -> Unit)? = null
)

/**
 * The Activity tab: the person's activity heatmap and list history, newest first.
 *
 * ## Two complementary views:
 *
 * 1. [ActivityCalendarCard] provides the 26-week contribution calendar summary
 *    (finished anime and list changes), giving an immediate visual overview of
 *    consistency and streaks.
 * 2. The paginated activity feed presents rich, tinted cards for individual episodes
 *    watched, titles completed, or items planned.
 *
 * ## One feed, two sources
 *
 * [source] is either the profile's own activity or the people the viewer
 * follows; see [ActivityFeedSource]. The tab itself is unchanged by which one it
 * is showing, which is what keeps the two from behaving differently under the
 * same finger.
 */
@Composable
fun ProfileActivityTab(
    source: ActivityFeedSource,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /**
     * The feed's scroll state, hoisted by the screen.
     *
     * Parameterised rather than created here because `AnimatedContent` disposes
     * the outgoing tab once its transition finishes: a state created inside this
     * composable died with it, so switching to Stats and back dropped the reader
     * at the top of the feed they had scrolled a long way down. Every tab on the
     * screen keeps one of these for the same reason.
     */
    listState: LazyListState = rememberLazyListState(),
    onOpenDetail: (MediaNode) -> Unit = {},
    /**
     * The signed-in viewer's id, so a card authored by the reader does not offer
     * to message themself. Null leaves every message control in place, which is
     * the same safe half as [ActivityFeedSource.onMessageAuthor]: a caller that
     * did not know the id simply gets a control the ViewModel refuses.
     */
    viewerId: Int? = null,
    /**
     * An activity the route asked this feed to open on.
     *
     * A notification used to push a standalone comments sheet, with no activity
     * list behind it. This is the same request brought back to the real profile
     * feed: when the post is among the loaded rows the list scrolls to it, and
     * only when the feed cannot reach it does the caller fall back to the thread.
     */
    focusActivityId: Int? = null,
    /**
     * Opens the post as a standalone activity card when the feed cannot reach it.
     * Null keeps the historical comment-sheet fallback.
     */
    onOpenActivityPost: ((Int) -> Unit)? = null,
    nowEpochSecond: Long = rememberNowEpochSecond()
) {
    // Fetched on first composition, so opening the tab is what costs the request -
    // not opening the profile.
    LaunchedEffect(Unit) {
        if (source.state is UserActivityViewModel.ActivityState.Idle) {
            source.onLoadFirstPage()
        }
    }

    // Six rows from the end is far enough that the fetch has usually landed before
    // the user gets there, and near enough that a short list does not spin.
    val shouldPage by remember(listState) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - PAGE_TRIGGER_ROWS
        }
    }
    // The row count rides along in the key because `shouldPage` is a boolean that can
    // stay true across a page landing. A page can arrive shorter than
    // [PAGE_TRIGGER_ROWS] - the repository drops union members and updates for removed
    // media - and a reader parked at the end of a list that short never saw
    // `shouldPage` flip false and true again, so the feed simply stopped growing with
    // `hasMore` still true and nothing on screen saying why. Re-keying re-asks after
    // every append; the ViewModel's own `isLoadingMore`/`hasMore` guards make the
    // extra evaluations free.
    val activityCount =
        (source.state as? UserActivityViewModel.ActivityState.Success)?.activities?.size ?: 0
    LaunchedEffect(shouldPage, activityCount) {
        if (shouldPage) source.onLoadNextPage()
    }

    // A failed refresh over existing rows is kept apart from the feed's paging
    // error: the retry below re-reads page one, where the footer's retry appends.
    val refreshError = (source.state as? UserActivityViewModel.ActivityState.Success)?.refreshError

    // The row the notification opened. Set when the scroll lands, cleared when the
    // reader touches that card and not before.
    //
    // It was cleared on a 2.6-second timer, which made the ring a pulse: it started
    // fading the moment it arrived, so a scroll that landed slowly - or a reader who
    // looked at the feed first and the ring second - saw either a faint edge or
    // nothing, and the answer to "which post was this alert about?" was gone before
    // the question was asked. A mark that outlives the arrival can only end on the
    // reader's own signal, and the card's press is that signal.
    //
    // Saveable, and keyed on the request, because rotating the phone must not lose a
    // mark the reader has not dismissed yet.
    val glowActivityId = rememberSaveable(focusActivityId) { mutableStateOf<Int?>(null) }

    FocusActivityEffect(
        focusActivityId = focusActivityId,
        state = source.state,
        calendar = source.calendar,
        hasWrapUpCard = source.wrapUp != null && source.onOpenWrapUp != null,
        listState = listState,
        onLoadNextPage = source.onLoadNextPage,
        onOpenComments = source.onOpenComments,
        onOpenActivityPost = onOpenActivityPost,
        onFocused = { glowActivityId.value = it }
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_activity_tab"),
        contentPadding = profileListPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        state = listState
    ) {
        val calendar = source.calendar
        val showCalendar = calendar != null && calendar.columns.isNotEmpty()
        val wrapUp = source.wrapUp
        val onOpenWrapUp = source.onOpenWrapUp
        val showWrapUpCard = wrapUp != null && onOpenWrapUp != null
        // The Wrap-Up card used to live inside the calendar's own branch, so a
        // profile whose history had no calendar grid (or whose grid was withheld)
        // could not open the recap at all even though the history and statistics
        // behind it were loaded. One summary item now carries either half, which
        // also keeps the feed-heading offset in focusStep unchanged.
        if (showCalendar || showWrapUpCard) {
            item(key = "activity_calendar_section") {
                Column(
                    modifier = Modifier
                        .widthIn(max = ProfileMaxContentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    if (showCalendar) {
                        ProfileSectionHeader(
                            title = "Activity History",
                            icon = AppVectorIcons.Calendar,
                            trailing = formatActivityChanges(calendar.totalChanges)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ActivityCalendarCard(calendar = calendar)
                    }
                    if (showWrapUpCard) {
                        if (showCalendar) Spacer(modifier = Modifier.height(12.dp))
                        WrapUpEntryCard(wrapUp = wrapUp, onClick = onOpenWrapUp)
                    }
                }
            }
        }

        item(key = "activity_header") {
            // The count mirrors the calendar's "N changes" line above it, so the
            // two sections of the tab read as the same kind of heading rather
            // than one labelled and one bare.
            val loadedCount = (source.state as? UserActivityViewModel.ActivityState.Success)
                ?.activities
                ?.size
                ?.takeIf { it > 0 }
                ?.toString()
            // The heading and the compose action share one row, the way AniList's
            // own Activity header pairs "Recent Activity" with its plus. The
            // header keeps `weight(1f)` so a long feed title ellipsises rather than
            // pushing the button off the edge.
            Row(
                modifier = Modifier
                    .widthIn(max = ProfileMaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileSectionHeader(
                    title = source.title,
                    icon = source.icon,
                    trailing = loadedCount,
                    modifier = Modifier.weight(1f)
                )
                val compose = source.onCompose
                if (compose != null) {
                    Spacer(modifier = Modifier.width(10.dp))
                    ComposeActivityButton(onClick = compose)
                }
            }
        }

        // Under the heading it belongs to: a failed refresh is news about this
        // feed, not about the calendar above it.
        if (refreshError != null) {
            item(key = "activity_refresh_error") {
                ActivityRefreshFailure(
                    message = refreshError,
                    onRetry = source.onRefresh
                )
            }
        }

        activityFeedItems(
            source = source,
            nowEpochSecond = nowEpochSecond,
            viewerId = viewerId,
            onOpenDetail = onOpenDetail,
            highlightedActivityId = glowActivityId.value,
            // Keyed on the row: a stale press from a card that is no longer the
            // target must not take the ring off the row that is.
            onGlowTouched = { id -> if (glowActivityId.value == id) glowActivityId.value = null }
        )
    }

    // The comment sheet is NOT rendered here, and that is deliberate.
    //
    // This composable is called from inside `UserProfileScreen`'s `AnimatedContent`,
    // which composes the incoming tab alongside the outgoing one and then *disposes*
    // the outgoing one when the transition finishes. A `ModalBottomSheet` is a window
    // of its own, so anything drawing one from inside a tab is torn down with the tab:
    // open the thread, tap another tab, and the sheet goes with it - mid-sentence,
    // draft included. The likers sheet was hoisted out of this file for exactly that
    // reason and carries the note; the comments sheet was left behind, so the two
    // sheets on this screen had opposite lifetimes for no reason either could state.
    //
    // `UserProfileScreen` draws both, as siblings of the tab content.
}

/** What one pass of [FocusActivityEffect] should do next. */
private sealed interface FocusStep {
    data class Scroll(val beforeCards: Int, val index: Int) : FocusStep
    data class OpenThread(val activityId: Int) : FocusStep
    data object LoadNextPage : FocusStep
    data object Wait : FocusStep
}

/**
 * Decides the next focus move from the feed state alone.
 *
 * Keeping this out of the composable gives the request one testable shape: it
 * either has the row, has one page left to ask for, or can only open the thread.
 * A failed feed opens the thread because the reader tapped a notification, not
 * because they wanted the top of a list that failed to load.
 */
private fun focusStep(
    focusActivityId: Int?,
    state: UserActivityViewModel.ActivityState,
    calendar: ActivityCalendar?,
    hasWrapUpCard: Boolean,
    pagesLoaded: Int
): FocusStep {
    val target = focusActivityId?.takeIf { it > 0 } ?: return FocusStep.Wait
    return when (val current = state) {
        is UserActivityViewModel.ActivityState.Success ->
            focusStepInFeed(current, target, calendar, hasWrapUpCard, pagesLoaded)

        is UserActivityViewModel.ActivityState.Error -> FocusStep.OpenThread(target)
        else -> FocusStep.Wait
    }
}

private fun focusStepInFeed(
    success: UserActivityViewModel.ActivityState.Success,
    target: Int,
    calendar: ActivityCalendar?,
    hasWrapUpCard: Boolean,
    pagesLoaded: Int
): FocusStep {
    // The one extra page can be in flight. Its loading state is still a Success
    // carrying the old rows, and acting now would decide the target was absent
    // just before the page that contains it lands.
    if (success.isLoadingMore) return FocusStep.Wait
    if (success.activities.isEmpty()) return FocusStep.OpenThread(target)
    val index = success.activities.indexOfFirst { it.id == target }
    if (index < 0) {
        // One page is usually enough for a notification, but a day of likes can
        // push the target just past the first twenty-five. Ask once for the next
        // page; a later pass either finds the row or takes the thread fallback.
        return if (success.hasMore && pagesLoaded == 0) {
            FocusStep.LoadNextPage
        } else {
            FocusStep.OpenThread(target)
        }
    }
    return FocusStep.Scroll(
        beforeCards = focusBeforeCardRows(calendar, hasWrapUpCard, success.refreshError != null),
        index = index
    )
}

private fun focusBeforeCardRows(
    calendar: ActivityCalendar?,
    hasWrapUpCard: Boolean,
    hasRefreshError: Boolean
): Int {
    // The calendar and the feed heading precede the first card; a failed refresh
    // adds one more row between the heading and the cards.
    val calendarRows = if (hasWrapUpCard || calendar?.columns?.isNotEmpty() == true) 1 else 0
    val refreshRows = if (hasRefreshError) 1 else 0
    return calendarRows + 1 + refreshRows
}

/**
 * Scrolls the profile feed to the activity a notification names.
 *
 * A notification carries one id, while the feed is a page of twenty-five. The
 * first page is usually enough; when the target sits just past it, ask once for
 * the next. If it is still absent - an old post, a failed page, an empty feed -
 * hand the id back to the comment thread rather than dropping the reader at the
 * top of a list that does not contain what they tapped.
 *
 * Kept out of [ProfileActivityTab] so that the screen's own paging and header
 * work is not competing with this request for one extra branch in every review.
 */
@Composable
private fun FocusActivityEffect(
    focusActivityId: Int?,
    state: UserActivityViewModel.ActivityState,
    calendar: ActivityCalendar?,
    hasWrapUpCard: Boolean,
    listState: LazyListState,
    onLoadNextPage: () -> Unit,
    onOpenComments: (Int, Int) -> Unit,
    onOpenActivityPost: ((Int) -> Unit)?,
    /** Called once the feed has actually been brought to the activity. */
    onFocused: (Int) -> Unit
) {
    // One-shot per requested id: a later like or refresh must not yank the list
    // back to the post the notification opened.
    val focusedActivity = rememberSaveable(focusActivityId) { mutableStateOf(false) }
    val focusPagesLoaded = rememberSaveable(focusActivityId) { mutableIntStateOf(0) }
    LaunchedEffect(focusActivityId, state) {
        if (focusActivityId == null || focusActivityId <= 0) return@LaunchedEffect
        if (focusedActivity.value) return@LaunchedEffect
        when (val step = focusStep(focusActivityId, state, calendar, hasWrapUpCard, focusPagesLoaded.intValue)) {
            is FocusStep.Scroll -> {
                listState.animateScrollToItem(step.beforeCards + step.index)
                focusedActivity.value = true
                // After the scroll, not with the request: the ring is meant to
                // arrive on a card that is already under the eye, and a mark set
                // first would fade while the feed was still travelling.
                onFocused(focusActivityId)
            }

            is FocusStep.OpenThread -> {
                // A notification route supplies the standalone post route: an
                // activity alert should open the activity, not its comments.
                val openPost = onOpenActivityPost
                if (openPost != null) {
                    openPost(step.activityId)
                } else {
                    onOpenComments(step.activityId, 0)
                }
                focusedActivity.value = true
            }

            FocusStep.LoadNextPage -> {
                focusPagesLoaded.intValue += 1
                onLoadNextPage()
            }

            FocusStep.Wait -> Unit
        }
    }
}

/**
 * The feed itself, for whichever load state it is in.
 *
 * Out of [ProfileActivityTab] because the tab's own work - the paging trigger,
 * the minute ticker, the calendar header - was tangled with a state `when` that
 * nested four more branches, so the reader of the composable could not tell the
 * page's scaffolding from the feed's contents.
 */
private fun LazyListScope.activityFeedItems(
    source: ActivityFeedSource,
    nowEpochSecond: Long,
    viewerId: Int?,
    onOpenDetail: (MediaNode) -> Unit,
    highlightedActivityId: Int?,
    onGlowTouched: (Int) -> Unit
) {
    when (val activityState = source.state) {
        is UserActivityViewModel.ActivityState.Idle,
        is UserActivityViewModel.ActivityState.Loading -> {
            item(key = "activity_loading") {
                ActivityLoading()
            }
        }

        is UserActivityViewModel.ActivityState.Error -> {
            item(key = "activity_error") {
                ActivityError(
                    message = activityState.message,
                    onRetry = source.onRetry
                )
            }
        }

        is UserActivityViewModel.ActivityState.Success -> {
            if (activityState.activities.isEmpty()) {
                item(key = "activity_empty") {
                    ActivityEmpty(message = source.emptyMessage)
                }
            } else {
                items(
                    items = activityState.activities,
                    key = { it.id },
                    // Two card shapes now share this list; telling LazyColumn
                    // which is which keeps its reuse slots from mixing a poster
                    // row with a post row's composition.
                    contentType = { if (it.isTextPost) "post" else "list" }
                ) { activity ->
                    // The friends feed carries a different author on every row;
                    // the profile feed carries one name for all of them and
                    // passes it once, through the source. Falling back to the
                    // row's own `user` is what lets one card serve both.
                    val author = activity.user
                    val messageAuthor = source.onMessageAuthor
                    val messageTarget = author?.takeIf { it.id != viewerId }
                    ActivityCard(
                        activity = activity,
                        userName = source.userName ?: author?.name,
                        userAvatar = source.userAvatar
                            ?: author?.avatar?.large
                            ?: author?.avatar?.medium,
                        modifier = Modifier
                            .widthIn(max = ProfileMaxContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            // A post that was just written lands at the top of this
                            // list, and a refresh can move rows under the reader's
                            // thumb. `animateItem` is what makes the new row arrive
                            // with the same spring as the rest of the app instead
                            // of appearing between two frames.
                            .animateItem(
                                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                            ),
                        onLike = { source.onLike(activity.id) },
                        onComments = {
                            source.onOpenComments(activity.id, activity.replyCount ?: 0)
                        },
                        onOpenLikers = { source.onOpenLikers(activity.id) },
                        onOpenDetail = onOpenDetail,
                        likePending = activity.id in activityState.pendingLikes,
                        nowEpochSecond = nowEpochSecond,
                        // Only a feed of other people's rows has anywhere for
                        // the author tap to go.
                        onOpenAuthor = if (source.onOpenAuthor != null && author != null) {
                            { source.onOpenAuthor(author) }
                        } else {
                            null
                        },
                        // The same rule, and the same refusal for the reader's
                        // own row: messaging yourself is not a conversation.
                        onMessageAuthor = if (messageAuthor != null && messageTarget != null) {
                            { messageAuthor(messageTarget) }
                        } else {
                            null
                        },
                        highlighted = activity.id == highlightedActivityId,
                        onGlowTouched = { onGlowTouched(activity.id) }
                    )
                }

                if (activityState.loadMoreError != null) {
                    // Drawn instead of the spinner, and *before* the `hasMore`
                    // check: `hasMore` is still true after a failed page, so a
                    // plain spinner here would sit under a feed that has stopped
                    // growing with nothing to indicate why.
                    //
                    // A tap, rather than relying on the reader to scroll away
                    // from the end and back to re-trigger `shouldPage`, which
                    // is the only thing that used to retry a page.
                    item(key = "activity_more_error") {
                        ActivityPagingRetry(
                            message = activityState.loadMoreError,
                            onRetry = source.onLoadNextPage
                        )
                    }
                } else if (activityState.hasMore) {
                    item(key = "activity_more") {
                        ActivityPagingIndicator(loading = activityState.isLoadingMore)
                    }
                } else if (activityState.activities.size >= PAGE_TRIGGER_ROWS) {
                    // Only on a feed long enough to have been paged. Saying
                    // "that's everything" under three rows is noise; under a
                    // scrollback it is the difference between a feed that
                    // ended and one that silently failed to load more.
                    item(key = "activity_end") {
                        ActivityFeedEnd()
                    }
                }
            }
        }
    }
}

private const val PAGE_TRIGGER_ROWS = 6

/**
 * The feed's first page, sketched as the cards that are coming.
 *
 * This used to be one spinner. A spinner says "wait"; a skeleton says "wait, and
 * here is what is on its way", and the activity card is the most predictable
 * shape in the app to sketch. The shimmer clock is hoisted here and passed down
 * to every block so the whole stack sweeps together on one transition.
 */
@Composable
private fun ActivityLoading() {
    val phase = rememberShimmerPhase()
    ActivityFeedSkeleton(
        phase = phase,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_loading")
    )
}

@Composable
private fun ActivityError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp)
            .testTag("activity_error"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .bouncyPress()
                .testTag("activity_retry_button")
        ) {
            Text("Try again")
        }
    }
}

@Composable
private fun ActivityEmpty(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp)
            .testTag("activity_empty"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveEmptyOrb(
            // The same list glyph the Library's empty state uses. These two
            // screens sit beside each other in the profile's tab bar, and a
            // comment bubble here beside the Library's timer (or its magnifier,
            // once a search came back empty) made the same fact - "this list has
            // nothing in it" - look like three different states. Search is for a
            // search that came back empty; an unfiltered list is just a list.
            icon = AppVectorIcons.List,
            containerColor = AniSequelTheme.statusColors.infoContainer,
            iconTint = AniSequelTheme.statusColors.info
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * A refresh that failed over rows that are still on screen.
 *
 * Deliberately not the full-width error state: nothing was lost. It says what
 * happened in the reader's terms and offers the one action that would fix it,
 * and it sits above the feed so it is not read as commentary on the last row.
 */
@Composable
private fun ActivityRefreshFailure(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 14.dp, top = 6.dp, end = 4.dp, bottom = 6.dp)
            .testTag("activity_refresh_error"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .bouncyPress()
                .testTag("activity_refresh_retry")
        ) {
            Text("Retry")
        }
    }
}

/** The end of a feed long enough to have been paged. */
@Composable
private fun ActivityFeedEnd() {
    Text(
        text = "You're all caught up",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("activity_feed_end")
    )
}

/**
 * The Activity heading's compose action.
 *
 * A filled circle, like AniList's own plus: on this tab it is the one control
 * that creates rather than reads, so it is the one that wears the primary
 * container. The press spring is the same one every other button here uses, so a
 * tap on it feels like a tap on the feed's hearts rather than like a different
 * kind of control.
 */
@Composable
private fun ComposeActivityButton(onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .bouncyPress(pressedScale = 0.9f)
            .testTag("activity_compose_button")
    ) {
        Icon(
            imageVector = AppVectorIcons.NewActivity,
            contentDescription = "Write a new activity",
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ActivityPagingIndicator(loading: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .testTag("activity_paging"),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * The way back to a page that failed.
 *
 * A button rather than a message, because the failure is not the reader's to fix -
 * it is a rate limit or a dropped connection that has already passed, and the
 * request that would succeed is one tap away.
 *
 * Says what failed *and* that retrying is the next action, since the alternative
 * on offer used to be scrolling seven rows away and back, which nobody would
 * think to try.
 */
@Composable
private fun ActivityPagingRetry(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("activity_paging_retry"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Try again",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .bouncyPress()
                .clickable(onClick = onRetry)
                .defaultMinSize(minHeight = 48.dp)
                .padding(horizontal = 12.dp)
        )
    }
}
