package com.anisequel.ui.screens.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.data.model.ActivityDetail
import com.anisequel.data.model.ActivityLikeState
import com.anisequel.data.model.ActivityReply
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.ProfileActivity
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.CommentMediaSettings
import com.anisequel.data.repository.MediaPreferences
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.screens.profile.ActivityCard
import com.anisequel.ui.screens.profile.ActivityCommentsSheet
import com.anisequel.ui.screens.profile.ActivityLikersSheet
import com.anisequel.ui.screens.profile.ProfileMaxContentWidth
import com.anisequel.ui.screens.profile.rememberNowEpochSecond
import com.anisequel.ui.viewmodel.UserActivityViewModel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * One activity opened outside a feed, as the post itself rather than its comments.
 *
 * A notification for an activity is an alert about a post. The profile feed is the
 * normal place it lands, and this route is what the feed falls back to when the
 * post is older than the loaded pages or the viewer is not available yet. It used
 * to open the comment sheet immediately, which meant an activity notification
 * always looked like a comment notification and the post the reader was notified
 * about was never the page. Now the card is the page; comments and likers are
 * sheets opened by tapping the card's own controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationActivityScreen(
    activityId: Int,
    viewerId: Int?,
    repository: AniListRepository,
    onBack: () -> Unit,
    onOpenUser: (Int, String) -> Unit,
    onOpenMedia: (MediaNode) -> Unit = {}
) {
    val context = LocalContext.current
    val mediaPreferences = remember(context) { MediaPreferences(context.applicationContext) }
    val settings by mediaPreferences.settings.collectAsStateWithLifecycle(
        initialValue = CommentMediaSettings()
    )
    val viewModel: UserActivityViewModel = viewModel(
        factory = UserActivityViewModel.Factory(
            aniListRepository = repository,
            viewerId = viewerId,
            isDemo = false
        )
    )
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val likers by viewModel.likers.collectAsStateWithLifecycle()
    val nowEpochSecond = rememberNowEpochSecond()
    val scope = rememberCoroutineScope()
    var detail by remember(activityId) { mutableStateOf<ActivityDetail?>(null) }
    var loading by remember(activityId) { mutableStateOf(true) }
    var error by remember(activityId) { mutableStateOf<String?>(null) }
    var attempt by remember(activityId) { mutableIntStateOf(0) }
    var likeOverride by remember(activityId) { mutableStateOf<ActivityLikeState?>(null) }
    var likePending by remember(activityId) { mutableStateOf(false) }

    LaunchedEffect(activityId, attempt) {
        loading = true
        error = null
        repository.getActivityDetail(activityId)
            .onSuccess { loaded ->
                detail = loaded
                if (loaded == null) {
                    error = "This activity is no longer available."
                } else {
                    likeOverride = null
                }
            }
            .onFailure { failure ->
                error = failure.message ?: "Couldn't load this activity."
            }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Activity") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppVectorIcons.ChevronRight,
                            contentDescription = "Back",
                            modifier = Modifier.graphicsLayer { rotationZ = 180f }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { padding ->
        val loaded = detail
        when {
            loading && loaded == null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(36.dp))
            }

            loaded == null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = error ?: "Couldn't load this activity.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = { attempt += 1 }) {
                    Text("Retry")
                }
            }

            else -> {
                val activity = loaded.toProfileActivity().let { base ->
                    val overrideState = likeOverride
                    if (overrideState == null) {
                        base
                    } else {
                        base.copy(
                            isLiked = overrideState.isLiked,
                            likeCount = overrideState.likeCount
                        )
                    }
                }
                val author = activity.user
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ActivityCard(
                        activity = activity,
                        modifier = Modifier
                            .widthIn(max = ProfileMaxContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        userName = author?.name,
                        userAvatar = author?.avatar?.large ?: author?.avatar?.medium,
                        onLike = {
                            if (!likePending) {
                                likePending = true
                                scope.launch {
                                    repository.toggleActivityLike(activityId)
                                        .onSuccess { state -> likeOverride = state }
                                    likePending = false
                                }
                            }
                        },
                        onComments = {
                            viewModel.openComments(
                                activityId = activityId,
                                knownReplyCount = activity.replyCount ?: 0,
                                chatView = settings.chatView,
                                head = loaded.toThreadHead()
                            )
                        },
                        onOpenLikers = { viewModel.openLikers(activityId) },
                        onOpenDetail = onOpenMedia,
                        likePending = likePending,
                        nowEpochSecond = nowEpochSecond,
                        onOpenAuthor = author?.let { user ->
                            { onOpenUser(user.id, user.name) }
                        }
                    )
                }
            }
        }
    }

    val currentComments = comments
    if (currentComments != null) {
        ActivityCommentsSheet(
            state = currentComments,
            canPost = viewerId != null,
            viewerId = viewerId,
            onDismiss = {
                viewModel.closeComments()
            },
            onRetry = {
                viewModel.openComments(
                    activityId = activityId,
                    knownReplyCount = detail?.replyCount ?: currentComments.replyCount,
                    chatView = currentComments.isChatView,
                    head = detail?.toThreadHead() ?: currentComments.head
                )
            },
            onPost = viewModel::postComment,
            onLikeReply = viewModel::toggleReplyLike,
            onShowCommentLikers = { replyId -> viewModel.openReplyLikers(activityId, replyId) },
            onLoadOlder = viewModel::loadOlderComments,
            onRevealNewComments = viewModel::revealNewComments,
            onCheckForNewComments = viewModel::checkForNewComments,
            onRefresh = { atBottom -> viewModel.refreshComments(atBottom) },
            pollIntervalMillis = viewModel.commentPollIntervalMillis,
            polling = settings.pollForNewComments,
            gifProvider = settings.resolvedGifProvider,
            tenorApiKey = settings.tenorApiKey,
            klipyApiKey = settings.klipyApiKey,
            giphyApiKey = settings.giphyApiKey,
            nowEpochSecond = nowEpochSecond,
            onOpenReplyActions = viewModel::openReplyActions,
            onReplyActionMode = viewModel::setReplyActionMode,
            onReplyActionDraft = viewModel::updateReplyActionDraft,
            onSubmitReplyEdit = viewModel::submitReplyEdit,
            onSubmitReplyDelete = viewModel::submitReplyDelete,
            onDismissReplyAction = viewModel::dismissReplyAction
        )
    }

    likers?.let { state ->
        ActivityLikersSheet(
            state = state,
            onDismiss = viewModel::dismissLikers,
            onRetry = {
                val replyId = state.replyId
                if (replyId != null) {
                    viewModel.openReplyLikers(state.activityId, replyId)
                } else {
                    viewModel.openLikers(state.activityId)
                }
            },
            onOpenUser = { user -> onOpenUser(user.id, user.name) }
        )
    }
}

/**
 * Turns the fetched root into the activity model the shared card draws.
 *
 * The detail query's ListActivity and TextActivity fragments carry the same
 * fields the feed selects, so the card can be the same one - including the
 * poster, status line and body. It carries no __typename, which is harmless:
 * a list post has media and a text post has text with no media, and the
 * card's own tests only need those two fields.
 */
private fun ActivityDetail.toProfileActivity(): ProfileActivity {
    val id = id ?: 0
    return ProfileActivity(
        id = id,
        status = status,
        progress = progress,
        text = text,
        createdAt = createdAt,
        likeCount = likeCount,
        replyCount = replyCount,
        isLiked = isLiked,
        user = user,
        media = media
    )
}

/**
 * Turns the fetched root into the row the comment sheet draws at the top.
 *
 * A ListActivity has no body: its sentence is the status, the progress and the
 * title. Building it here keeps that union knowledge out of the sheet, which
 * only knows how to draw an ActivityReply. Null means there is nothing honest
 * to show - an empty head is better than an invented post.
 */
private fun ActivityDetail.toThreadHead(): ActivityReply? {
    val id = id ?: return null
    val body = when {
        !text.isNullOrBlank() -> text
        !status.isNullOrBlank() -> buildString {
            // Same lower-casing as NotificationFormattingSentences: Locale.ROOT,
            // because the Turkish i turns "REPEATING" into "repeatıng" in a sheet
            // that is otherwise English.
            append(status.orEmpty().replace('_', ' ').lowercase(Locale.ROOT))
            if (!progress.isNullOrBlank()) append(" ").append(progress)
            media?.title?.userPreferred?.takeIf { it.isNotBlank() }?.let { title ->
                append(" of ").append(title)
            }
        }
        else -> null
    } ?: return null
    return ActivityReply(
        id = id,
        text = body,
        likeCount = likeCount,
        isLiked = isLiked,
        createdAt = createdAt,
        user = user
    )
}
