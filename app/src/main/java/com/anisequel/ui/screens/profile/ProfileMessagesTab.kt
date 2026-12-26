package com.anisequel.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.FollowUser
import com.anisequel.data.model.MessageNode
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.viewmodel.MessageFilter
import com.anisequel.ui.viewmodel.UserMessagesViewModel
import com.anisequel.ui.viewmodel.hasHiddenMessages
import com.anisequel.ui.viewmodel.hiddenMessageCount
import com.anisequel.ui.viewmodel.isNewMessage
import com.anisequel.ui.viewmodel.visibleError
import com.anisequel.ui.viewmodel.visibleHasMore
import com.anisequel.ui.viewmodel.visibleLoadMoreError
import com.anisequel.ui.viewmodel.visibleLoaded
import com.anisequel.ui.viewmodel.visibleLoading
import com.anisequel.ui.viewmodel.visibleLoadingMore
import com.anisequel.ui.viewmodel.visibleMessages
import com.anisequel.ui.viewmodel.visibleSourceError

/**
 * The Messages segment: every private message the viewer can read, one list.
 *
 * ## Two sources, one screen
 *
 * AniList has no single "my messages" query. Sent messages come from
 * `Page.activities` by `messengerId`; received ones only exist as notifications
 * carrying a `MessageActivity`. [UserMessagesViewModel] keeps the halves apart
 * because they page and fail independently, and this tab is the one place they
 * are merged back together - see `visibleMessages`.
 *
 * ## The filter row does not scroll away
 *
 * It sits above the list rather than as its first item. Switching from All to
 * Sent after reading a long merged inbox would otherwise cost a scroll to the
 * top first, and the chips are the only control this segment has.
 *
 * ## Direction is the row's spine
 *
 * In the merged view a received message and a sent one look identical until the
 * body is read: same card, same avatar. So every card states its direction twice
 * - in words under the counterpart's name ("You sent" / "Sent you") and as a
 * chip in the footer - because misreading who said what in an inbox is the one
 * mistake that matters.
 *
 * ## A tap opens the conversation, in the comment sheet
 *
 * Both the card and its comment chip open the message's own comment thread, with
 * the message itself as the first row. That sheet is the one that quotes a line
 * and answers it; the bubbles-and-a-reply-box sheet the card used to open showed
 * the same exchange with neither, and it is gone from this screen. The outbound
 * link is still a chip, for the reader who wants AniList's own page.
 */
@Composable
fun ProfileMessagesTab(
    state: UserMessagesViewModel.UiState,
    onSelectFilter: (MessageFilter) -> Unit,
    /**
     * Takes one row out of the reader's list.
     *
     * Local to this app: the message stays on AniList and stays visible to the
     * person on the other end of it, which is the whole reason a dismissal is a
     * preference rather than a delete.
     */
    onHideMessage: (MessageNode) -> Unit,
    /**
     * Likes or un-likes one message.
     *
     * A direct message is an activity, so this lands in the same mutation the feed's
     * cards use. It lives on the ViewModel rather than here because the optimistic
     * count has to survive the tab being switched away from and back.
     */
    onToggleLike: (MessageNode) -> Unit,
    /** Puts every dismissed row back. */
    onShowHidden: () -> Unit,
    /** The option: whether a new arrival carries the badge. */
    onFlagNewChange: (Boolean) -> Unit,
    /**
     * The segment's entry trigger.
     *
     * Called from a `LaunchedEffect(Unit)`; the ViewModel's own guards make it
     * cost one request per source per session rather than one per visit.
     */
    onLoadFirstPage: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenUser: (FollowUser) -> Unit,
    /**
     * Opens the comment thread on one message - the card's tap, and its chip.
     *
     * A direct message is a `MessageActivity`, and AniList gives it replies the way
     * it gives any other activity one - so this is the same sheet the Activity tab's
     * comment button opens. The row travels with it because the sheet draws the
     * message as the thread's first line and aims the window with the row's own
     * reply count; a lookup by id would be a second pass over a list this call
     * already holds.
     */
    onOpenComments: (MessageNode) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /**
     * Hoisted by the screen, like every other tab's list state: the profile's tab
     * switch disposes this composable, and an inbox read halfway down should not
     * start over at the top.
     */
    listState: LazyListState = rememberLazyListState(),
    nowEpochSecond: Long = rememberNowEpochSecond()
) {
    LaunchedEffect(Unit) { onLoadFirstPage() }

    // The merge and its sort are remembered, not re-run: this body calls the merge
    // five times over (the rows plus the three error derivations, each of which
    // re-merged for itself), so every state emission and every minute of the clock
    // tick paid four O(n log n) re-sorts of the same two lists to learn nothing
    // new. Keyed on the exact inputs the merge reads, in the spirit of
    // MessageDetailSheet's remember around its own conversation merge.
    val messages = remember(state.filter, state.received.messages, state.sent.messages, state.visibility) {
        visibleMessages(state)
    }
    val loading = visibleLoading(state)
    val loaded = visibleLoaded(state)
    val loadingMore = visibleLoadingMore(state)
    val hasMore = visibleHasMore(state)
    // With the rows already merged, the three error derivations only read their
    // own flags - the re-merge each used to pay was the whole cost.
    val error = visibleError(state, messages)
    val sourceError = visibleSourceError(state, messages)
    val loadMoreError = visibleLoadMoreError(state, messages)
    // Both from the same scoped count: the pill exists only when the visible filter has
    // a dismissed row behind it, and its number is that filter's, not the two sides
    // added together - see [hiddenMessageCount].
    val hiddenCount = hiddenMessageCount(state)
    val hasHidden = hasHiddenMessages(state)

    // The same six-rows-from-the-end trigger the activity feed uses: far enough
    // that the page usually lands before the reader, near enough that a short
    // list does not spin. `OnLoadMore` is guarded in the ViewModel, so the effect
    // firing on every scroll frame costs nothing.
    // Keyed on the state it reads. The tab is normally given one hoisted by the
    // profile screen, and an unkeyed `remember` would keep watching the first one
    // if the host ever swapped it - a trigger bound to a list that is no longer on
    // screen never fires, and the inbox stops paging with no visible cause.
    val shouldPage by remember(listState) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - MESSAGE_PAGE_TRIGGER_ROWS
        }
    }
    // Keyed on the row count as well as the boolean: `shouldPage` can stay true
    // across a short page - the same stall the activity feed documents - and a
    // reader parked inside the trigger distance otherwise stops paging with `hasMore`
    // still saying there is more. The ViewModel guards make the extra firings free.
    LaunchedEffect(shouldPage, messages.size) {
        if (shouldPage) onLoadMore()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_messages_tab"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MessageFilterRow(
            selected = state.filter,
            onSelect = onSelectFilter,
            hasHidden = hasHidden,
            hiddenCount = hiddenCount,
            onShowHidden = onShowHidden,
            flagNew = state.visibility.flagNew,
            onFlagNewChange = onFlagNewChange,
            modifier = Modifier
                .widthIn(max = ProfileMaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = profileListPadding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            state = listState
        ) {
            if (messages.isEmpty()) {
                when {
                    error != null -> item(key = "messages_error", contentType = "state") {
                        MessagesError(message = error, onRetry = onRetry)
                    }
                    // Loading covers the first frame too: `loaded` is false until
                    // the sources answer, so the empty orb cannot flash before
                    // the request has even started.
                    loading || !loaded -> item(key = "messages_loading", contentType = "state") {
                        MessagesLoading()
                    }
                    else -> item(key = "messages_empty", contentType = "state") {
                        MessagesEmpty(filter = state.filter)
                    }
                }
            } else {
                if (sourceError != null) {
                    // Above the rows, not at the foot: under `All` a failed half
                    // is missing from throughout the merged list, so the notice
                    // belongs where the reader starts rather than under what
                    // happened to arrive.
                    item(key = "messages_source_error", contentType = "state") {
                        MessagesNotice(message = sourceError, onRetry = onRetry)
                    }
                }

                items(
                    items = messages,
                    key = { it.id },
                    contentType = { "message_card" }
                ) { message ->
                    MessageCard(
                        message = message,
                        viewerId = state.viewerId,
                        nowEpochSecond = nowEpochSecond,
                        isNew = isNewMessage(state, message),
                        onOpenUser = onOpenUser,
                        onHide = { onHideMessage(message) },
                        onToggleLike = { onToggleLike(message) },
                        likePending = message.id in state.pendingLikes,
                        canLike = state.canLike,
                        onOpenComments = onOpenComments,
                        modifier = Modifier
                            // Placement, so a hidden message leaves a closing gap
                            // and a new arrival settles in instead of both
                            // popping the rows between them one frame.
                            .animateItem(
                                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                            )
                            .widthIn(max = ProfileMaxContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }

                when {
                    loadingMore -> item(key = "messages_more", contentType = "paging") {
                        MessagesPagingIndicator()
                    }
                    loadMoreError != null -> item(key = "messages_more_error", contentType = "paging") {
                        MessagesPagingRetry(message = loadMoreError, onRetry = onLoadMore)
                    }
                    // While `hasMore` is true and nothing is in flight, scrolling
                    // is what asks for the next page - no footer is drawn, so the
                    // trigger's geometry is not disturbed by a placeholder.
                    else -> Unit
                }

                if (!hasMore && !loadingMore && messages.size >= MESSAGE_END_THRESHOLD) {
                    item(key = "messages_end", contentType = "paging") {
                        MessagesFeedEnd()
                    }
                }
            }
        }
    }
}

/** Rows from the end that ask for the next page. Matches the activity feed. */
private const val MESSAGE_PAGE_TRIGGER_ROWS = 6

/**
 * The number of rows after which "that's everything" is worth saying.
 *
 * A one-page inbox ends with rows still on screen and no indication that anything
 * else was ever coming; an inbox of three messages does not need the sentence.
 */
private const val MESSAGE_END_THRESHOLD = 25

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageFilterRow(
    selected: MessageFilter,
    onSelect: (MessageFilter) -> Unit,
    hasHidden: Boolean,
    hiddenCount: Int,
    onShowHidden: () -> Unit,
    flagNew: Boolean,
    onFlagNewChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Three equal-weight chips clipped their labels at a large font scale.
        // A flow keeps each chip at its natural width and wraps the row instead.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                label = "All",
                selected = selected == MessageFilter.ALL,
                onClick = { onSelect(MessageFilter.ALL) },
                testTag = "message_filter_all"
            )
            FilterChip(
                label = "Received",
                selected = selected == MessageFilter.RECEIVED,
                onClick = { onSelect(MessageFilter.RECEIVED) },
                testTag = "message_filter_received"
            )
            FilterChip(
                label = "Sent",
                selected = selected == MessageFilter.SENT,
                onClick = { onSelect(MessageFilter.SENT) },
                testTag = "message_filter_sent"
            )
        }

        // The two view options, as one right-aligned group under the filters that
        // pick which rows you see. They were a bare `TextButton` at the leading edge
        // and a label-plus-`Switch` pushed to the trailing edge by a weighted
        // `Spacer`, which read as two unrelated leftovers on either side of an empty
        // line - and the switch looked like part of the row above it. Same height,
        // same capsule, same surface tone as each other, and a `FlowRow` because two
        // pills plus a count is a row that overflows at large font scale: the
        // alternative was clipping the one control that tells you rows are missing.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Only when there is something behind it. A "Show hidden" control on an
            // inbox with nothing dismissed is a button that does nothing, and the
            // tab has no way to say why. The count is the reason it is worth saying
            // at all: "Hidden (3)" is the only place the reader learns that three
            // rows are out of sight, and a control that only says "show" does not.
            if (hasHidden) {
                ViewOptionPill(
                    onClick = onShowHidden,
                    onClickLabel = "Show hidden messages",
                    testTag = "message_show_hidden"
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Hidden ($hiddenCount)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // The option the badge answers to. Kept on the tab rather than in
            // Settings because it is about *this* list, and a reader who wants it
            // off is looking at the list when they decide that.
            ViewOptionPill(
                onClick = { onFlagNewChange(!flagNew) },
                onClickLabel = if (flagNew) "Stop flagging new messages" else "Flag new messages",
                testTag = "message_flag_new_pill",
                // The pill is the larger target for an on/off option, so it carries
                // the switch semantics; the `Switch` inside still reports its own
                // state, and consumes its own tap.
                role = Role.Switch
            ) {
                Text(
                    text = "Flag new",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(8.dp))
                // Still interactive: the pill is the larger target and this is the
                // control the tag and the switch semantics belong to. The child
                // consumes its own tap, so the two do not toggle twice.
                Switch(
                    checked = flagNew,
                    onCheckedChange = onFlagNewChange,
                    modifier = Modifier
                        .semantics { contentDescription = "Flag new" }
                        .testTag("message_flag_new_switch")
                )
            }
        }
    }
}

/**
 * One of the Messages view options: a capsule that matches the filter chips above it.
 *
 * The two controls are the same job - a choice about how this list is drawn - and
 * used to be drawn as two different widgets at two different sizes, which is why the
 * row read as clutter rather than as a set.
 */
@Composable
private fun ViewOptionPill(
    onClick: () -> Unit,
    onClickLabel: String,
    testTag: String,
    role: Role = Role.Button,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        shape = ExpressiveShapes.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .clickable(role = role, onClickLabel = onClickLabel, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    ExpressiveStateChip(
        label = label,
        selected = selected,
        onClick = onClick,
        // 48dp: these three are the only way to narrow the inbox, and a chip at
        // its natural height would be the smallest target on the page.
        minTouchTargetHeight = 48.dp,
        modifier = modifier.testTag(testTag)
    )
}
