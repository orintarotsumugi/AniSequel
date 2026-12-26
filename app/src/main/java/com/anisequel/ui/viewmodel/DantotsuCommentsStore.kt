package com.anisequel.ui.viewmodel

import com.anisequel.data.model.DantotsuComment
import com.anisequel.data.model.DantotsuUser
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.repository.DantotsuCommentsRepository
import com.anisequel.domain.comments.CommentSortOrder
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.domain.comments.DantotsuCommentLimits
import com.anisequel.domain.comments.DantotsuVoteMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DantotsuCommentNode(
    val comment: DantotsuComment,
    val replies: List<DantotsuComment> = emptyList(),
    val repliesExpanded: Boolean = false,
    val repliesLoading: Boolean = false,
    val repliesError: String? = null
)

data class DantotsuCommentsUiState(
    val mediaId: Int,
    val isManga: Boolean,
    val mediaTitle: String,
    val userProgress: Int?,
    val totalUnits: Int?,
    val mediaStatus: String?,
    val nodes: List<DantotsuCommentNode> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val loadError: String? = null,
    val sortOrder: CommentSortOrder = CommentSortOrder.NEWEST,
    val filterTag: Int? = null,
    val autoFilterOn: Boolean = false,
    val autoTag: Int? = null,
    val composerTag: Int? = null,
    val currentUser: DantotsuUser? = null,
    val canMutate: Boolean = false,
    val rulesAccepted: Boolean = false,
    val isPosting: Boolean = false,
    val postError: String? = null,
    val statusMessage: String? = null
) {
    val hasMore: Boolean get() = page < totalPages

    val effectiveFilterTag: Int?
        get() = filterTag ?: if (autoFilterOn && (userProgress ?: 0) > 0) userProgress else null
}

sealed interface DantotsuPostOutcome {
    data object Posted : DantotsuPostOutcome
    data object NeedsRulesAcceptance : DantotsuPostOutcome
    data object Failed : DantotsuPostOutcome
}

/**
 * State & mutations controller for Dantotsu Comment DB on a single media title.
 *
 * Automatically computes and attaches [DantotsuCommentsUiState.composerTag] from the viewer's
 * AniList progress (no popup tag prompt when tapping Post/Send).
 */
class DantotsuCommentsStore(
    private val repository: DantotsuCommentsRepository,
    private val scope: CoroutineScope,
    initialMedia: MediaNode,
    private val isDemo: Boolean = false,
    lazyStart: Boolean = true
) {
    private var started = false
    private var composerTagEditedManually = false
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var firstPageRequestId = 0

    private val initialAutoTag = DantotsuAutoTag.autoTagFor(
        userProgress = initialMedia.mediaListEntry?.progress,
        totalUnits = if (initialMedia.isManga) initialMedia.chapters else initialMedia.episodes,
        isManga = initialMedia.isManga,
        mediaStatus = initialMedia.status
    )

    private val _state = MutableStateFlow(
        DantotsuCommentsUiState(
            mediaId = initialMedia.id,
            isManga = initialMedia.isManga,
            mediaTitle = initialMedia.displayName,
            userProgress = initialMedia.mediaListEntry?.progress,
            totalUnits = if (initialMedia.isManga) initialMedia.chapters else initialMedia.episodes,
            mediaStatus = initialMedia.status,
            autoTag = initialAutoTag,
            composerTag = initialAutoTag,
            currentUser = repository.currentUser.value,
            canMutate = !isDemo && repository.currentUser.value != null
        )
    )
    val state: StateFlow<DantotsuCommentsUiState> = _state.asStateFlow()

    init {
        scope.launch {
            repository.rulesAcceptedFlow.collect { accepted ->
                _state.update { it.copy(rulesAccepted = accepted) }
            }
        }
        scope.launch {
            repository.currentUser.collect { user ->
                _state.update {
                    it.copy(
                        currentUser = user,
                        canMutate = !isDemo && user != null
                    )
                }
            }
        }
        if (!lazyStart) {
            ensureStarted()
        }
    }

    fun ensureStarted() {
        if (started) return
        started = true
        start()
    }

    fun updateMediaContext(media: MediaNode) {
        if (media.id != _state.value.mediaId) return
        val total = if (media.isManga) media.chapters else media.episodes
        val nextAutoTag = DantotsuAutoTag.autoTagFor(
            userProgress = media.mediaListEntry?.progress,
            totalUnits = total,
            isManga = media.isManga,
            mediaStatus = media.status
        )
        _state.update { current ->
            current.copy(
                isManga = media.isManga,
                mediaTitle = media.displayName,
                userProgress = media.mediaListEntry?.progress,
                totalUnits = total,
                mediaStatus = media.status,
                autoTag = nextAutoTag,
                composerTag = if (composerTagEditedManually) current.composerTag else nextAutoTag
            )
        }
    }

    fun start() {
        started = true
        launchFirstPage(asRefresh = _state.value.nodes.isNotEmpty())
    }

    fun refresh() {
        if (_state.value.isLoading || _state.value.isRefreshing) return
        launchFirstPage(asRefresh = true)
    }

    /**
     * Cancels whatever first-page or pagination read is in flight and asks for
     * page one again. Used by [start], [refresh] and every criteria change, so a
     * sort or tag picked while the previous request is still loading is not
     * silently dropped by the busy guard [refresh] keeps for the refresh button.
     */
    private fun launchFirstPage(asRefresh: Boolean) {
        loadJob?.cancel()
        loadMoreJob?.cancel()
        val requestId = ++firstPageRequestId
        loadJob = scope.launch {
            _state.update {
                it.copy(
                    isLoading = !asRefresh,
                    isRefreshing = asRefresh,
                    // A pagination request is cancelled by this, and a cancelled
                    // coroutine rethrows before it can clear its own flag. Left
                    // set, the list's footer spun forever under a thread that had
                    // already been replaced.
                    isLoadingMore = false,
                    loadError = null
                )
            }
            ensureSessionIfNeeded()
            fetchFirstPage(requestId)
        }
    }

    private suspend fun ensureSessionIfNeeded() {
        if (isDemo) return
        try {
            repository.ensureSession()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Best-effort: a read may still work with the existing session.
        }
    }

    private suspend fun fetchFirstPage(requestId: Int) {
        val current = _state.value
        try {
            val page = repository.getComments(
                mediaId = current.mediaId,
                page = 1,
                tag = current.effectiveFilterTag,
                sort = current.sortOrder
            )
            if (requestId != firstPageRequestId) return
            _state.update {
                it.copy(
                    nodes = page.comments.map { comment -> DantotsuCommentNode(comment = comment) },
                    page = 1,
                    totalPages = page.totalPages,
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    loadError = null
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            if (requestId != firstPageRequestId) return
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isLoadingMore = false,
                    loadError = e.message ?: "Failed to load comments."
                )
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.isLoading || snapshot.isRefreshing || snapshot.isLoadingMore || !snapshot.hasMore) {
            return
        }
        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            _state.update { it.copy(isLoadingMore = true) }
            try {
                val nextPageNumber = snapshot.page + 1
                val page = repository.getComments(
                    mediaId = snapshot.mediaId,
                    page = nextPageNumber,
                    tag = snapshot.effectiveFilterTag,
                    sort = snapshot.sortOrder
                )
                _state.update { current ->
                    val existingIds = current.nodes.mapTo(HashSet()) { it.comment.id }
                    val appended = page.comments
                        .filter { it.id !in existingIds }
                        .map { DantotsuCommentNode(comment = it) }
                    current.copy(
                        nodes = current.nodes + appended,
                        page = nextPageNumber,
                        totalPages = page.totalPages,
                        isLoadingMore = false
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isLoadingMore = false,
                        statusMessage = e.message ?: "Couldn't load more comments."
                    )
                }
            }
        }
    }

    fun setSort(order: CommentSortOrder) {
        if (_state.value.sortOrder == order) return
        _state.update { it.copy(sortOrder = order) }
        restartAfterCriteriaChange()
    }

    fun toggleProgressFilter() {
        val progress = _state.value.userProgress ?: return
        if (progress <= 0) return
        _state.update { current ->
            if (current.filterTag != null && current.filterTag != progress) {
                current.copy(filterTag = null, autoFilterOn = false)
            } else {
                current.copy(filterTag = null, autoFilterOn = !current.autoFilterOn)
            }
        }
        restartAfterCriteriaChange()
    }

    fun setFilterTag(tag: Int?) {
        _state.update {
            it.copy(
                filterTag = tag,
                autoFilterOn = if (tag == null) false else it.autoFilterOn
            )
        }
        restartAfterCriteriaChange()
    }

    private fun restartAfterCriteriaChange() {
        launchFirstPage(asRefresh = _state.value.nodes.isNotEmpty())
    }

    fun setComposerTag(tag: Int?) {
        composerTagEditedManually = true
        _state.update { it.copy(composerTag = tag) }
    }

    fun resetComposerTagToAuto() {
        composerTagEditedManually = false
        _state.update { it.copy(composerTag = it.autoTag) }
    }

    fun toggleReplies(commentId: Int) {
        val node = _state.value.nodes.firstOrNull { it.comment.id == commentId } ?: return
        if (node.repliesExpanded) {
            updateNode(commentId) { it.copy(repliesExpanded = false) }
            return
        }
        if (node.replies.isNotEmpty()) {
            updateNode(commentId) { it.copy(repliesExpanded = true, repliesError = null) }
            return
        }
        if (node.repliesLoading) return
        updateNode(commentId) { it.copy(repliesLoading = true, repliesError = null) }
        scope.launch {
            try {
                val loaded = repository.getAllReplies(commentId)
                updateNode(commentId) {
                    it.copy(
                        replies = loaded,
                        repliesExpanded = true,
                        repliesLoading = false,
                        repliesError = null
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                updateNode(commentId) {
                    it.copy(
                        repliesLoading = false,
                        repliesError = e.message ?: "Couldn't load replies."
                    )
                }
            }
        }
    }

    fun vote(commentId: Int, tappedVote: Int) {
        val snapshot = _state.value
        if (!snapshot.canMutate) {
            _state.update { it.copy(statusMessage = "Sign in with AniList to vote on comments.") }
            return
        }
        if (snapshot.currentUser?.isBanned == true) {
            _state.update { it.copy(statusMessage = "Your account is banned from commenting or voting.") }
            return
        }
        val targetComment = findComment(commentId) ?: return
        val outcome = DantotsuVoteMath.applyVote(
            upvotes = targetComment.upvotes,
            downvotes = targetComment.downvotes,
            currentVote = targetComment.userVoteType,
            tappedVote = tappedVote
        )
        replaceComment(
            targetComment.copy(
                upvotes = outcome.upvotes,
                downvotes = outcome.downvotes,
                userVoteType = outcome.userVoteType
            )
        )
        scope.launch {
            try {
                repository.vote(commentId, outcome.userVoteType)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                replaceComment(targetComment)
                _state.update { it.copy(statusMessage = e.message ?: "Failed to cast vote.") }
            }
        }
    }

    suspend fun acceptRules() {
        repository.acceptRules()
        _state.update { it.copy(rulesAccepted = true) }
    }

    suspend fun submitComment(
        content: String,
        parentCommentId: Int? = null
    ): DantotsuPostOutcome {
        val snapshot = _state.value
        if (isDemo || !snapshot.canMutate) {
            _state.update { it.copy(postError = "Sign in with AniList to post comments.") }
            return DantotsuPostOutcome.Failed
        }
        if (snapshot.currentUser?.isBanned == true) {
            _state.update { it.copy(postError = "You are banned from commenting.") }
            return DantotsuPostOutcome.Failed
        }
        if (!snapshot.rulesAccepted && !repository.hasAcceptedRules()) {
            return DantotsuPostOutcome.NeedsRulesAcceptance
        }
        val trimmed = content.trim()
        when (DantotsuCommentLimits.check(trimmed)) {
            DantotsuCommentLimits.Verdict.Blank -> {
                _state.update { it.copy(postError = "Comment cannot be empty.") }
                return DantotsuPostOutcome.Failed
            }
            DantotsuCommentLimits.Verdict.TooLong -> {
                _state.update {
                    it.copy(postError = "Comment cannot exceed ${DantotsuCommentLimits.MAX_COMMENT_LENGTH} characters.")
                }
                return DantotsuPostOutcome.Failed
            }
            DantotsuCommentLimits.Verdict.Valid -> Unit
        }
        if (snapshot.isPosting) return DantotsuPostOutcome.Failed

        _state.update { it.copy(isPosting = true, postError = null) }
        return try {
            // Auto-tag is applied directly for top-level comments without any prompt dialog.
            val appliedTag = if (parentCommentId == null) snapshot.composerTag else null
            val created = repository.postComment(
                mediaId = snapshot.mediaId,
                content = trimmed,
                tag = appliedTag,
                parentCommentId = parentCommentId
            )
            composerTagEditedManually = false
            _state.update { current ->
                val updatedNodes = if (parentCommentId == null) {
                    listOf(DantotsuCommentNode(comment = created)) + current.nodes
                } else {
                    current.nodes.map { node ->
                        if (node.comment.id == parentCommentId) {
                            node.copy(
                                comment = node.comment.copy(replyCount = node.comment.replyCount + 1),
                                replies = listOf(created) + node.replies,
                                repliesExpanded = true
                            )
                        } else {
                            node
                        }
                    }
                }
                current.copy(
                    nodes = updatedNodes,
                    composerTag = current.autoTag,
                    isPosting = false,
                    postError = null
                )
            }
            DantotsuPostOutcome.Posted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isPosting = false,
                    postError = e.message ?: "Failed to post comment."
                )
            }
            DantotsuPostOutcome.Failed
        }
    }

    suspend fun editComment(commentId: Int, content: String): Boolean {
        // The submit path refuses a second post while one is in flight; the edit
        // path had no such guard, so a double tap on Save could send two edits.
        if (_state.value.isPosting) return false
        val trimmed = content.trim()
        if (DantotsuCommentLimits.check(trimmed) != DantotsuCommentLimits.Verdict.Valid) {
            _state.update {
                it.copy(postError = "Comment must be 1–${DantotsuCommentLimits.MAX_COMMENT_LENGTH} characters.")
            }
            return false
        }
        _state.update { it.copy(isPosting = true, postError = null) }
        return try {
            repository.editComment(commentId, trimmed)
            val existing = findComment(commentId)
            if (existing != null) {
                replaceComment(existing.copy(content = trimmed))
            }
            _state.update {
                it.copy(
                    isPosting = false,
                    postError = null,
                    statusMessage = "Comment updated."
                )
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isPosting = false,
                    postError = e.message ?: "Failed to update comment."
                )
            }
            false
        }
    }

    fun deleteComment(commentId: Int) {
        scope.launch {
            try {
                repository.deleteComment(commentId)
                _state.update { current ->
                    val wasTopLevel = current.nodes.any { it.comment.id == commentId }
                    val nextNodes = if (wasTopLevel) {
                        current.nodes.filterNot { it.comment.id == commentId }
                    } else {
                        current.nodes.map { node ->
                            val hadReply = node.replies.any { it.id == commentId }
                            if (hadReply) {
                                node.copy(
                                    comment = node.comment.copy(
                                        replyCount = (node.comment.replyCount - 1).coerceAtLeast(0)
                                    ),
                                    replies = node.replies.filterNot { it.id == commentId }
                                )
                            } else {
                                node
                            }
                        }
                    }
                    current.copy(nodes = nextNodes, statusMessage = "Comment deleted.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _state.update { it.copy(statusMessage = e.message ?: "Failed to delete comment.") }
            }
        }
    }

    fun reportComment(comment: DantotsuComment) {
        val current = _state.value
        if (!current.canMutate) {
            _state.update { it.copy(statusMessage = "Sign in with AniList to report comments.") }
            return
        }
        scope.launch {
            try {
                repository.reportComment(comment, current.mediaTitle)
                _state.update { it.copy(statusMessage = "Report sent to Dantotsu moderators.") }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _state.update { it.copy(statusMessage = e.message ?: "Failed to submit report.") }
            }
        }
    }

    fun clearPostError() {
        _state.update { it.copy(postError = null) }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private fun findComment(commentId: Int): DantotsuComment? {
        for (node in _state.value.nodes) {
            if (node.comment.id == commentId) return node.comment
            node.replies.firstOrNull { it.id == commentId }?.let { return it }
        }
        return null
    }

    private fun replaceComment(updated: DantotsuComment) {
        _state.update { current ->
            current.copy(
                nodes = current.nodes.map { node ->
                    if (node.comment.id == updated.id) {
                        node.copy(comment = updated)
                    } else if (node.replies.any { it.id == updated.id }) {
                        node.copy(
                            replies = node.replies.map { r -> if (r.id == updated.id) updated else r }
                        )
                    } else {
                        node
                    }
                }
            )
        }
    }

    private fun updateNode(
        commentId: Int,
        transform: (DantotsuCommentNode) -> DantotsuCommentNode
    ) {
        _state.update { current ->
            current.copy(
                nodes = current.nodes.map { node ->
                    if (node.comment.id == commentId) transform(node) else node
                }
            )
        }
    }
}
