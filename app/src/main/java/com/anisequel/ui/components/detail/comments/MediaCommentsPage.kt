package com.anisequel.ui.components.detail.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.comments.CommentSortOrder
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
        return
    }

    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showRulesOnly by remember { mutableStateOf(false) }
    var showRulesGate by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    var composerOpen by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var replyTarget by remember { mutableStateOf<DantotsuComment?>(null) }
    var editingTarget by remember { mutableStateOf<DantotsuComment?>(null) }
    var deleteTarget by remember { mutableStateOf<DantotsuComment?>(null) }
    var reportTarget by remember { mutableStateOf<DantotsuComment?>(null) }

    // Near-end automatic pagination.
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            store.loadMore()
        }
    }

    fun openNewComment() {
        replyTarget = null
        editingTarget = null
        store.clearPostError()
        composerOpen = true
    }

    fun openReply(parent: DantotsuComment) {
        replyTarget = parent
        editingTarget = null
        store.clearPostError()
        composerOpen = true
    }

    fun openEdit(comment: DantotsuComment) {
        replyTarget = null
        editingTarget = comment
        draft = TextFieldValue(
            text = comment.content,
            selection = TextRange(comment.content.length)
        )
        store.clearPostError()
        composerOpen = true
    }

    fun performSubmit() {
        scope.launch {
            val editing = editingTarget
            if (editing != null) {
                if (store.editComment(editing.id, draft.text)) {
                    draft = TextFieldValue("")
                    editingTarget = null
                    composerOpen = false
                }
                return@launch
            }
            when (store.submitComment(draft.text, parentCommentId = replyTarget?.id)) {
                DantotsuPostOutcome.Posted -> {
                    draft = TextFieldValue("")
                    replyTarget = null
                    composerOpen = false
                }
                DantotsuPostOutcome.NeedsRulesAcceptance -> {
                    showRulesGate = true
                }
                DantotsuPostOutcome.Failed -> Unit
            }
        }
    }

    if (showRulesOnly) {
        DantotsuRulesDialog(
            isAcceptanceGate = false,
            onAccept = { showRulesOnly = false },
            onDismiss = { showRulesOnly = false }
        )
    }

    if (showRulesGate) {
        DantotsuRulesDialog(
            isAcceptanceGate = true,
            onAccept = {
                showRulesGate = false
                scope.launch {
                    store.acceptRules()
                    performSubmit()
                }
            },
            onDismiss = { showRulesGate = false }
        )
    }

    if (showFilterDialog) {
        DantotsuTagDialog(
            title = if (state.isManga) "Filter by chapter tag" else "Filter by episode tag",
            initialTag = state.effectiveFilterTag,
            totalUnits = state.totalUnits,
            isManga = state.isManga,
            mediaStatus = state.mediaStatus,
            onApply = { tag -> store.setFilterTag(tag) },
            onDismiss = { showFilterDialog = false }
        )
    }

    deleteTarget?.let { target ->
        DantotsuDeleteConfirmDialog(
            onConfirm = { store.deleteComment(target.id) },
            onDismiss = { deleteTarget = null }
        )
    }

    reportTarget?.let { target ->
        DantotsuReportConfirmDialog(
            comment = target,
            onConfirm = { store.reportComment(target) },
            onDismiss = { reportTarget = null }
        )
    }

    if (composerOpen) {
        DantotsuCommentComposerSheet(
            draft = draft,
            onDraftChange = {
                draft = it
                store.clearPostError()
            },
            replyTarget = replyTarget,
            editingTarget = editingTarget,
            isManga = state.isManga,
            composerTag = state.composerTag,
            autoTag = state.autoTag,
            totalUnits = state.totalUnits,
            mediaStatus = state.mediaStatus,
            isPosting = state.isPosting,
            postError = state.postError,
            onChangeTag = { store.setComposerTag(it) },
            onSubmit = ::performSubmit,
            onDismiss = {
                composerOpen = false
                replyTarget = null
                editingTarget = null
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
            onSelectSort = { store.setSort(it) },
            onOpenRules = { showRulesOnly = true },
            onRefresh = { store.refresh() },
            onClose = onClose
        )

        CommentsFilterStrip(
            state = state,
            onToggleProgress = { store.toggleProgressFilter() },
            onOpenFilterDialog = { showFilterDialog = true },
            onClearFilter = { store.setFilterTag(null) }
        )

        HorizontalDivider(color = AniSequelTheme.emphasis.divider)

        if (state.statusMessage != null) {
            StatusBanner(
                message = state.statusMessage!!,
                onDismiss = { store.clearStatusMessage() }
            )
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
            item(key = "composer_entry") {
                WriteCommentEntryCard(
                    state = state,
                    onClick = ::openNewComment
                )
            }

            when {
                state.isLoading && state.nodes.isEmpty() -> {
                    item(key = "loading_state") {
                        CommentsLoadingState()
                    }
                }
                state.loadError != null && state.nodes.isEmpty() -> {
                    item(key = "error_state") {
                        CommentsErrorState(
                            message = state.loadError!!,
                            onRetry = { store.start() }
                        )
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
                    if (state.loadError != null) {
                        item(key = "refresh_error") {
                            CommentsInlineError(
                                message = state.loadError!!,
                                onRetry = { store.refresh() }
                            )
                        }
                    }

                    items(
                        items = state.nodes,
                        key = { it.comment.id }
                    ) { node ->
                        DantotsuCommentCard(
                            node = node,
                            isManga = state.isManga,
                            currentUserId = state.currentUser?.userId,
                            canMutate = state.canMutate,
                            onVote = { id, voteType -> store.vote(id, voteType) },
                            onToggleReplies = { id -> store.toggleReplies(id) },
                            onReply = { parent -> openReply(parent) },
                            onEdit = { target -> openEdit(target) },
                            onDelete = { target -> deleteTarget = target },
                            onReport = { target -> reportTarget = target },
                            onFilterTag = { tag -> store.setFilterTag(tag) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = null,
                                placementSpec = ExpressiveMotion.DefaultSpatialOffset,
                                fadeOutSpec = ExpressiveMotion.ListItemFadeOut
                            )
                        )
                    }

                    if (state.isLoadingMore) {
                        item(key = "loading_more") {
                            Box(
                                modifier = Modifier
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
                    } else if (state.hasMore) {
                        item(key = "load_more_btn") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = { store.loadMore() }) {
                                    Text("Load more comments")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentsTopBar(
    mediaTitle: String,
    isLoading: Boolean,
    sortOrder: CommentSortOrder,
    sortMenuExpanded: Boolean,
    onSortMenuChange: (Boolean) -> Unit,
    onSelectSort: (CommentSortOrder) -> Unit,
    onOpenRules: () -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .testTag("comments_close")
        ) {
            Icon(
                imageVector = AppVectorIcons.Close,
                contentDescription = "Close",
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Dantotsu Comments",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mediaTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onOpenRules) {
            Icon(
                imageVector = AppVectorIcons.CommunityRules,
                contentDescription = "Community commenting rules",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { onSortMenuChange(true) }) {
                Icon(
                    imageVector = AppVectorIcons.SortOrder,
                    contentDescription = "Sort comments",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { onSortMenuChange(false) }
            ) {
                CommentSortOrder.entries.forEach { order ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = order.label,
                                fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal,
                                color = if (order == sortOrder) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        },
                        trailingIcon = if (order == sortOrder) {
                            {
                                Icon(
                                    imageVector = AppVectorIcons.Done,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onSortMenuChange(false)
                            onSelectSort(order)
                        }
                    )
                }
            }
        }
        if (isLoading) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (rememberIsResumed() && ExpressiveMotion.speed != MotionStyle.INSTANT) {
                    ExpressiveLoadingIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = AppVectorIcons.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = AppVectorIcons.Refresh,
                    contentDescription = "Refresh comments",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CommentsFilterStrip(
    state: DantotsuCommentsUiState,
    onToggleProgress: () -> Unit,
    onOpenFilterDialog: () -> Unit,
    onClearFilter: () -> Unit
) {
    val progress = state.userProgress ?: 0
    val manualTag = state.filterTag?.takeIf { it != progress }
    val activeFilter = state.effectiveFilterTag
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (progress > 0) {
            FilterChip(
                selected = state.autoFilterOn || state.filterTag == progress,
                onClick = onToggleProgress,
                leadingIcon = {
                    Icon(
                        imageVector = AppVectorIcons.Tag,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(DantotsuAutoTag.formatChip(progress, state.isManga)) }
            )
        }
        FilterChip(
            selected = manualTag != null,
            onClick = {
                if (manualTag != null) onClearFilter() else onOpenFilterDialog()
            },
            leadingIcon = {
                Icon(
                    imageVector = AppVectorIcons.Filter,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = {
                Text(
                    if (manualTag != null) {
                        "${DantotsuAutoTag.formatChip(manualTag, state.isManga)} \u00d7"
                    } else if (activeFilter != null && progress <= 0) {
                        "${DantotsuAutoTag.formatChip(activeFilter, state.isManga)} \u00d7"
                    } else {
                        "Filter tag"
                    }
                )
            }
        )
        if (state.sortOrder != CommentSortOrder.NEWEST) {
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = state.sortOrder.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun WriteCommentEntryCard(
    state: DantotsuCommentsUiState,
    onClick: () -> Unit
) {
    when {
        !state.canMutate -> {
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
        state.currentUser?.isBanned == true -> {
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
        else -> {
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyPress(pressedScale = 0.98f, interactionSource = interaction)
                    .clip(ExpressiveShapes.pill)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick
                    )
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
