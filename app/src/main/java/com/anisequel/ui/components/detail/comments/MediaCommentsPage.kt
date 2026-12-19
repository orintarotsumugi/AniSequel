package com.anisequel.ui.components.detail.comments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveEmptyOrb
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.immersiveDisplayInsets
import com.anisequel.ui.viewmodel.DantotsuCommentsStore
import com.anisequel.ui.viewmodel.DantotsuCommentsUiState
import com.anisequel.ui.viewmodel.DantotsuPostOutcome
import kotlinx.coroutines.launch

/**
 * Full-screen Dantotsu Comment DB discussion page inside the media detail sheet.
 *
 * Automatically tags new top-level comments with the viewer's current episode/chapter
 * progress without interrupting submission with a tag-prompt dialog.
 */
@Composable
internal fun MediaCommentsPage(
    store: DantotsuCommentsStore?,
    mediaTitle: String,
    immersive: Boolean,
    bottomContentPadding: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    if (store == null) {
        CommentsUnavailablePlaceholder(immersive = immersive, modifier = modifier)
        return
    }

    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showRulesOnly by remember { mutableStateOf(false) }
    var showRulesGate by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var composerOpen by rememberSaveable { mutableStateOf(false) }
    // Bumped on every successful post; the sheet dismisses itself through its
    // own exit when it sees the change (see DantotsuCommentComposerSheet).
    // A counter rather than a Boolean flip in this handler: the boolean
    // unmounted the sheet on the success frame, and inferring success from
    // "posting ended and the draft is empty" races the two state writes.
    var postSuccessSignal by rememberSaveable { mutableIntStateOf(0) }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    // The composer targets are saved by id, resolved against the loaded nodes:
    // `composerOpen` and the draft are saveable, so after process death the
    // composer reopened with its text but an unkeyed target reset to null -
    // a restored reply posted as a new top-level comment and a restored edit
    // published a duplicate instead of editing. Delete/report stay unkeyed on
    // purpose: a destructive confirmation closing on restore is the safe side.
    var replyTargetId by rememberSaveable { mutableStateOf<Int?>(null) }
    var editingTargetId by rememberSaveable { mutableStateOf<Int?>(null) }
    val replyTarget = replyTargetId?.let { id -> commentById(state, id) }
    val editingTarget = editingTargetId?.let { id -> commentById(state, id) }
    var deleteTarget by remember { mutableStateOf<DantotsuComment?>(null) }
    var reportTarget by remember { mutableStateOf<DantotsuComment?>(null) }
    // The last status message, kept so the banner's exit animation has content
    // to shrink: deriving it from `state.statusMessage` blanks the banner the
    // frame it clears, and the shrink animates empty space.
    var shownStatusMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) shownStatusMessage = state.statusMessage
    }

    CommentsPaginationEffect(listState = listState, state = state, onLoadMore = store::loadMore)

    fun submitDraft() {
        // A double tap on Save/Post launched two submits before recomposition
        // disabled the button - and the second one raced the first request.
        // The store's own isPosting guard is the backstop; checking it before
        // launching (and again once the coroutine starts) stops the duplicate
        // coroutine at the source.
        if (store.state.value.isPosting) return
        scope.launch {
            if (store.state.value.isPosting) return@launch
            // The saved ids, not the resolved comments: submitting against an
            // id whose comment has since left the loaded nodes must still be
            // an edit attempt (which fails honestly and keeps the draft),
            // not a silent fall-through to posting a new top-level comment.
            val editingId = editingTargetId
            if (editingId != null) {
                if (store.editComment(editingId, draft.text)) {
                    draft = TextFieldValue("")
                    editingTargetId = null
                    postSuccessSignal++
                }
                return@launch
            }
            when (store.submitComment(draft.text, parentCommentId = replyTargetId)) {
                DantotsuPostOutcome.Posted -> {
                    draft = TextFieldValue("")
                    replyTargetId = null
                    postSuccessSignal++
                }
                DantotsuPostOutcome.NeedsRulesAcceptance -> showRulesGate = true
                DantotsuPostOutcome.Failed -> Unit
            }
        }
    }

    CommentsDialogHost(
        state = state,
        showRulesOnly = showRulesOnly,
        showRulesGate = showRulesGate,
        showFilterDialog = showFilterDialog,
        deleteTarget = deleteTarget,
        reportTarget = reportTarget,
        onDismissRulesOnly = { showRulesOnly = false },
        onAcceptRulesGate = {
            showRulesGate = false
            scope.launch {
                store.acceptRules()
                submitDraft()
            }
        },
        onDismissRulesGate = { showRulesGate = false },
        onApplyFilter = store::setFilterTag,
        onDismissFilter = { showFilterDialog = false },
        onConfirmDelete = { store.deleteComment(it.id) },
        onDismissDelete = { deleteTarget = null },
        onConfirmReport = { store.reportComment(it) },
        onDismissReport = { reportTarget = null }
    )

    if (composerOpen) {
        DantotsuCommentComposerSheet(
            draft = draft,
            onDraftChange = {
                draft = it
                store.clearPostError()
            },
            replyTarget = replyTarget,
            editingTarget = editingTarget,
            postSuccessSignal = postSuccessSignal,
            isManga = state.isManga,
            composerTag = state.composerTag,
            autoTag = state.autoTag,
            totalUnits = state.totalUnits,
            mediaStatus = state.mediaStatus,
            isPosting = state.isPosting,
            postError = state.postError,
            onChangeTag = store::setComposerTag,
            onSubmit = ::submitDraft,
            onClearReplyTarget = { replyTargetId = null },
            onDismiss = {
                composerOpen = false
                replyTargetId = null
                editingTargetId = null
                store.clearPostError()
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            }
            .statusBarsPadding()
            .immersiveDisplayInsets(immersive)
            .testTag("media_comments_page")
    ) {
        CommentsTopBar(
            mediaTitle = mediaTitle,
            isLoading = state.isLoading || state.isRefreshing,
            sortOrder = state.sortOrder,
            sortMenuExpanded = sortMenuExpanded,
            onSortMenuChange = { sortMenuExpanded = it },
            onSelectSort = store::setSort,
            onOpenRules = { showRulesOnly = true },
            onRefresh = store::refresh,
            onClose = onClose
        )
        CommentsFilterStrip(
            state = state,
            onToggleProgress = store::toggleProgressFilter,
            onOpenFilterDialog = { showFilterDialog = true },
            onClearFilter = { store.setFilterTag(null) }
        )
        HorizontalDivider(color = AniSequelTheme.emphasis.divider)
        AnimatedVisibility(
            visible = state.statusMessage != null,
            enter = expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeIn(animationSpec = ExpressiveMotion.FastEffects),
            exit = shrinkVertically(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeOut(animationSpec = ExpressiveMotion.FastEffects)
        ) {
            shownStatusMessage?.let { message ->
                StatusBanner(message = message, onDismiss = store::clearStatusMessage)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            commentsListContent(
                state = state,
                store = store,
                onOpenNewComment = {
                    replyTargetId = null
                    editingTargetId = null
                    store.clearPostError()
                    composerOpen = true
                },
                onReply = { parent ->
                    replyTargetId = parent.id
                    editingTargetId = null
                    store.clearPostError()
                    composerOpen = true
                },
                onEdit = { comment ->
                    replyTargetId = null
                    editingTargetId = comment.id
                    draft = TextFieldValue(comment.content, TextRange(comment.content.length))
                    store.clearPostError()
                    composerOpen = true
                },
                onDelete = { deleteTarget = it },
                onReport = { reportTarget = it }
            )
        }
    }
}

/**
 * The loaded comment with [id], top-level or a reply - or null when it has not
 * loaded (or was deleted) since the composer target was saved. The composer
 * treats null as a new top-level comment, which is the safe degradation for a
 * reply whose parent is gone; the reverse (posting a restored draft against a
 * target that silently became top-level *without* the id being saved) is the
 * bug the saveable ids exist to prevent.
 */
private fun commentById(state: DantotsuCommentsUiState, id: Int): DantotsuComment? =
    state.nodes.firstNotNullOfOrNull { node ->
        if (node.comment.id == id) node.comment
        else node.replies.firstOrNull { it.id == id }
    }

@Composable
private fun CommentsUnavailablePlaceholder(
    immersive: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .immersiveDisplayInsets(immersive),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Comments are unavailable in this preview.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CommentsPaginationEffect(
    listState: LazyListState,
    state: DantotsuCommentsUiState,
    onLoadMore: () -> Unit
) {
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            onLoadMore()
        }
    }
}

@Composable
private fun CommentsDialogHost(
    state: DantotsuCommentsUiState,
    showRulesOnly: Boolean,
    showRulesGate: Boolean,
    showFilterDialog: Boolean,
    deleteTarget: DantotsuComment?,
    reportTarget: DantotsuComment?,
    onDismissRulesOnly: () -> Unit,
    onAcceptRulesGate: () -> Unit,
    onDismissRulesGate: () -> Unit,
    onApplyFilter: (Int?) -> Unit,
    onDismissFilter: () -> Unit,
    onConfirmDelete: (DantotsuComment) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmReport: (DantotsuComment) -> Unit,
    onDismissReport: () -> Unit
) {
    if (showRulesOnly) {
        DantotsuRulesDialog(
            isAcceptanceGate = false,
            onAccept = onDismissRulesOnly,
            onDismiss = onDismissRulesOnly
        )
    }
    if (showRulesGate) {
        DantotsuRulesDialog(
            isAcceptanceGate = true,
            onAccept = onAcceptRulesGate,
            onDismiss = onDismissRulesGate
        )
    }
    if (showFilterDialog) {
        DantotsuTagDialog(
            title = if (state.isManga) "Filter by chapter tag" else "Filter by episode tag",
            initialTag = state.effectiveFilterTag,
            totalUnits = state.totalUnits,
            isManga = state.isManga,
            mediaStatus = state.mediaStatus,
            onApply = onApplyFilter,
            onDismiss = onDismissFilter
        )
    }
    deleteTarget?.let { target ->
        DantotsuDeleteConfirmDialog(
            onConfirm = { onConfirmDelete(target) },
            onDismiss = onDismissDelete
        )
    }
    reportTarget?.let { target ->
        DantotsuReportConfirmDialog(
            comment = target,
            onConfirm = { onConfirmReport(target) },
            onDismiss = onDismissReport
        )
    }
}

private fun LazyListScope.commentsListContent(
    state: DantotsuCommentsUiState,
    store: DantotsuCommentsStore,
    onOpenNewComment: () -> Unit,
    onReply: (DantotsuComment) -> Unit,
    onEdit: (DantotsuComment) -> Unit,
    onDelete: (DantotsuComment) -> Unit,
    onReport: (DantotsuComment) -> Unit
) {
    item(key = "composer_entry") {
        WriteCommentEntryCard(state = state, onClick = onOpenNewComment)
    }
    when {
        state.isLoading && state.nodes.isEmpty() -> {
            item(key = "loading_state") { CommentsLoadingState() }
        }
        state.loadError != null && state.nodes.isEmpty() -> {
            item(key = "error_state") {
                CommentsErrorState(message = state.loadError, onRetry = store::start)
            }
        }
        state.nodes.isEmpty() -> {
            item(key = "empty_state") {
                CommentsEmptyState(
                    filtered = state.effectiveFilterTag != null,
                    onClearFilter = { store.setFilterTag(null) }
                )
            }
        }
        else -> {
            commentsThreadItems(
                state = state,
                store = store,
                onReply = onReply,
                onEdit = onEdit,
                onDelete = onDelete,
                onReport = onReport
            )
        }
    }
}

private fun LazyListScope.commentsThreadItems(
    state: DantotsuCommentsUiState,
    store: DantotsuCommentsStore,
    onReply: (DantotsuComment) -> Unit,
    onEdit: (DantotsuComment) -> Unit,
    onDelete: (DantotsuComment) -> Unit,
    onReport: (DantotsuComment) -> Unit
) {
    state.loadError?.let { error ->
        item(key = "refresh_error") {
            CommentsInlineError(message = error, onRetry = store::refresh)
        }
    }
    items(items = state.nodes, key = { it.comment.id }) { node ->
        DantotsuCommentCard(
            node = node,
            isManga = state.isManga,
            currentUserId = state.currentUser?.userId,
            canMutate = state.canMutate,
            onVote = store::vote,
            onToggleReplies = store::toggleReplies,
            onReply = onReply,
            onEdit = onEdit,
            onDelete = onDelete,
            onReport = onReport,
            onFilterTag = store::setFilterTag,
            modifier = Modifier.animateItem(
                fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
            )
        )
    }
    if (state.isLoadingMore) {
        item(key = "loading_more") {
            CommentsLoadingMoreFooter(
                modifier = Modifier.animateItem(
                    fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                )
            )
        }
    } else if (state.hasMore) {
        item(key = "load_more_btn") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = ExpressiveMotion.ListItemFadeIn,
                        placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                        fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                    ),
                contentAlignment = Alignment.Center
            ) {
                TextButton(onClick = store::loadMore) {
                    Text("Load more comments")
                }
            }
        }
    }
}

@Composable
private fun CommentsLoadingMoreFooter(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (rememberIsResumed() && ExpressiveMotion.speed != MotionStyle.INSTANT) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(24.dp),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Text(
                text = "Loading more...",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WriteCommentEntryCard(
    state: DantotsuCommentsUiState,
    onClick: () -> Unit
) {
    when {
        !state.canMutate -> WriteCommentSignedOutNotice()
        state.currentUser?.isBanned == true -> WriteCommentBannedNotice()
        else -> WriteCommentPillButton(state = state, onClick = onClick)
    }
}

@Composable
private fun WriteCommentSignedOutNotice() {
    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.Login,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Sign in with AniList to post comments, reply, or vote.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WriteCommentBannedNotice() {
    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Your Dantotsu Comment DB account is currently banned from posting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun WriteCommentPillButton(
    state: DantotsuCommentsUiState,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(pressedScale = 0.98f, interactionSource = interaction)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("dantotsu_write_comment_bar"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppVectorIcons.ActivityReplies,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Write a comment...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (state.autoTag != null) {
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = DantotsuAutoTag.formatChip(state.autoTag, state.isManga),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun CommentsLoadingState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (rememberIsResumed() && ExpressiveMotion.speed != MotionStyle.INSTANT) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(32.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = "Loading comments...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CommentsEmptyState(
    filtered: Boolean,
    onClearFilter: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveEmptyOrb(icon = AppVectorIcons.ActivityReplies)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (filtered) "No comments for this tag" else "No comments yet",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (filtered) {
                "Try clearing the episode/chapter filter to view all comments."
            } else {
                "Be the first to start a discussion on Dantotsu Comment DB."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (filtered) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onClearFilter) {
                Text("Show all comments")
            }
        }
    }
}

@Composable
private fun CommentsErrorState(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveEmptyOrb(
            icon = AppVectorIcons.BrokenHeart,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            iconTint = MaterialTheme.colorScheme.onErrorContainer
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Couldn't load comments",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text("Try again")
        }
    }
}

@Composable
private fun CommentsInlineError(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = ExpressiveShapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text("Retry", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}