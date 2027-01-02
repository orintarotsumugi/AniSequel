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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.DantotsuComment
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.novamarkdown.NovaMarkdownWithCovers
import com.anisequel.ui.screens.profile.formatRelativeSeconds
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.DantotsuCommentNode
import java.time.Instant

@Composable
internal fun DantotsuCommentCard(
    node: DantotsuCommentNode,
    isManga: Boolean,
    currentUserId: String?,
    canMutate: Boolean,
    onVote: (commentId: Int, voteType: Int) -> Unit,
    onToggleReplies: (commentId: Int) -> Unit,
    onReply: (DantotsuComment) -> Unit,
    onEdit: (DantotsuComment) -> Unit,
    onDelete: (DantotsuComment) -> Unit,
    onReport: (DantotsuComment) -> Unit,
    onFilterTag: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val comment = node.comment
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            DantotsuCommentContent(
                comment = comment,
                isManga = isManga,
                isOwnComment = currentUserId != null && comment.userId == currentUserId,
                canMutate = canMutate,
                showReplyButton = true,
                replyCount = comment.replyCount,
                repliesExpanded = node.repliesExpanded,
                onVote = { voteType -> onVote(comment.id, voteType) },
                onToggleReplies = { onToggleReplies(comment.id) },
                onReply = { onReply(comment) },
                onEdit = { onEdit(comment) },
                onDelete = { onDelete(comment) },
                onReport = { onReport(comment) },
                onFilterTag = onFilterTag
            )

            CommentRepliesSection(
                node = node,
                isManga = isManga,
                currentUserId = currentUserId,
                canMutate = canMutate,
                onVote = onVote,
                onToggleReplies = onToggleReplies,
                onEdit = onEdit,
                onDelete = onDelete,
                onReport = onReport,
                onFilterTag = onFilterTag
            )
        }
    }
}

@Composable
private fun CommentRepliesSection(
    node: DantotsuCommentNode,
    isManga: Boolean,
    currentUserId: String?,
    canMutate: Boolean,
    onVote: (commentId: Int, voteType: Int) -> Unit,
    onToggleReplies: (commentId: Int) -> Unit,
    onEdit: (DantotsuComment) -> Unit,
    onDelete: (DantotsuComment) -> Unit,
    onReport: (DantotsuComment) -> Unit,
    onFilterTag: (Int) -> Unit
) {
    val comment = node.comment
    AnimatedVisibility(
        visible = node.repliesLoading || node.repliesError != null || node.repliesExpanded,
        enter = fadeIn(ExpressiveMotion.FastEffects) + expandVertically(ExpressiveMotion.FastSpatialSize),
        exit = fadeOut(ExpressiveMotion.FastEffects) + shrinkVertically(ExpressiveMotion.FastSpatialSize)
    ) {
        val railColor = MaterialTheme.colorScheme.outlineVariant
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, start = 8.dp)
                .drawBehind {
                    drawLine(
                        color = railColor,
                        start = Offset(4.dp.toPx(), 4.dp.toPx()),
                        end = Offset(4.dp.toPx(), size.height - 4.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                .padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                node.repliesLoading -> RepliesLoadingRow()
                node.repliesError != null -> RepliesErrorRow(
                    error = node.repliesError,
                    onRetry = { onToggleReplies(comment.id) }
                )
                node.replies.isEmpty() -> {
                    Text(
                        text = "No replies yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                else -> {
                    node.replies.forEachIndexed { idx, reply ->
                        if (idx > 0) {
                            HorizontalDivider(color = AniSequelTheme.emphasis.divider)
                        }
                        DantotsuCommentContent(
                            comment = reply,
                            isManga = isManga,
                            isOwnComment = currentUserId != null && reply.userId == currentUserId,
                            canMutate = canMutate,
                            showReplyButton = false,
                            replyCount = 0,
                            repliesExpanded = false,
                            onVote = { voteType -> onVote(reply.id, voteType) },
                            onToggleReplies = {},
                            onReply = {},
                            onEdit = { onEdit(reply) },
                            onDelete = { onDelete(reply) },
                            onReport = { onReport(reply) },
                            onFilterTag = onFilterTag
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepliesLoadingRow() {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExpressiveLoadingIndicator(
            modifier = Modifier.size(16.dp),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Loading replies...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RepliesErrorRow(
    error: String,
    onRetry: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRetry) {
            Text("Retry")
        }
    }
}

@Composable
private fun DantotsuCommentContent(
    comment: DantotsuComment,
    isManga: Boolean,
    isOwnComment: Boolean,
    canMutate: Boolean,
    showReplyButton: Boolean,
    replyCount: Int,
    repliesExpanded: Boolean,
    onVote: (Int) -> Unit,
    onToggleReplies: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onFilterTag: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        CommentAuthorHeader(
            comment = comment,
            isManga = isManga,
            isOwnComment = isOwnComment,
            canMutate = canMutate,
            onEdit = onEdit,
            onDelete = onDelete,
            onReport = onReport,
            onFilterTag = onFilterTag
        )
        Spacer(modifier = Modifier.height(8.dp))
        CommentBodyContent(comment = comment)
        Spacer(modifier = Modifier.height(8.dp))
        CommentActionFooter(
            comment = comment,
            showReplyButton = showReplyButton,
            replyCount = replyCount,
            repliesExpanded = repliesExpanded,
            canMutate = canMutate,
            onVote = onVote,
            onToggleReplies = onToggleReplies,
            onReply = onReply
        )
    }
}

@Composable
private fun CommentAuthorHeader(
    comment: DantotsuComment,
    isManga: Boolean,
    isOwnComment: Boolean,
    canMutate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onFilterTag: (Int) -> Unit
) {
    val relativeTime = remember(comment.timestamp) { formatIsoRelativeTime(comment.timestamp) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CommentAuthorAvatar(
            url = comment.profilePictureUrl,
            username = comment.username
        )
        Spacer(modifier = Modifier.width(10.dp))
        CommentAuthorMeta(
            comment = comment,
            isOwnComment = isOwnComment,
            relativeTime = relativeTime,
            modifier = Modifier.weight(1f)
        )
        if (comment.tag != null && comment.tag > 0) {
            CommentTagPill(
                tag = comment.tag,
                isManga = isManga,
                onClick = { onFilterTag(comment.tag) }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        CommentOverflowMenu(
            comment = comment,
            isOwnComment = isOwnComment,
            canMutate = canMutate,
            onEdit = onEdit,
            onDelete = onDelete,
            onReport = onReport
        )
    }
}

@Composable
private fun CommentAuthorAvatar(
    url: String?,
    username: String
) {
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        )
    } else {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = username.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun CommentAuthorMeta(
    comment: DantotsuComment,
    isOwnComment: Boolean,
    relativeTime: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = comment.username.ifBlank { "User #${comment.userId}" },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isOwnComment) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (comment.isAdmin) {
                RoleBadge("ADMIN")
            } else if (comment.isMod) {
                RoleBadge("MOD")
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (relativeTime.isNotEmpty()) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (comment.totalVotes != 0) {
                Text(
                    text = "\u00b7 ${comment.totalVotes} karma",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CommentTagPill(
    tag: Int,
    isManga: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(ExpressiveShapes.pill)
            .clickable(onClick = onClick),
        shape = ExpressiveShapes.pill,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = DantotsuAutoTag.formatChip(tag, isManga),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CommentOverflowMenu(
    comment: DantotsuComment,
    isOwnComment: Boolean,
    canMutate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.ActivityManage,
                contentDescription = "Comment actions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Copy text") },
                onClick = {
                    menuExpanded = false
                    clipboard.setText(AnnotatedString(comment.content))
                }
            )
            if (isOwnComment && !comment.deleted) {
                DropdownMenuItem(
                    text = { Text("Edit") },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
            if (canMutate && !isOwnComment && !comment.deleted) {
                DropdownMenuItem(
                    text = { Text("Report") },
                    onClick = {
                        menuExpanded = false
                        onReport()
                    }
                )
            }
        }
    }
}

@Composable
private fun CommentBodyContent(comment: DantotsuComment) {
    if (comment.deleted || comment.content == "[deleted]") {
        Text(
            text = "[deleted]",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        NovaMarkdownWithCovers(markdown = comment.content, userInputContent = true)
    }
}

@Composable
private fun CommentActionFooter(
    comment: DantotsuComment,
    showReplyButton: Boolean,
    replyCount: Int,
    repliesExpanded: Boolean,
    canMutate: Boolean,
    onVote: (Int) -> Unit,
    onToggleReplies: () -> Unit,
    onReply: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VoteControl(
            icon = AppVectorIcons.VoteUp,
            contentDescription = "Upvote",
            selected = comment.userVoteType == 1,
            selectedTint = MaterialTheme.colorScheme.primary,
            onClick = { onVote(1) }
        )
        Text(
            text = comment.score.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = when (comment.userVoteType) {
                1 -> MaterialTheme.colorScheme.primary
                -1 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        VoteControl(
            icon = AppVectorIcons.VoteDown,
            contentDescription = "Downvote",
            selected = comment.userVoteType == -1,
            selectedTint = MaterialTheme.colorScheme.error,
            onClick = { onVote(-1) }
        )
        Spacer(modifier = Modifier.weight(1f))
        if (showReplyButton && replyCount > 0) {
            RepliesTogglePill(
                replyCount = replyCount,
                expanded = repliesExpanded,
                onClick = onToggleReplies
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        if (showReplyButton && canMutate && !comment.deleted) {
            ReplyActionPill(onClick = onReply)
        }
    }
}

@Composable
private fun RepliesTogglePill(
    replyCount: Int,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val bgColor = if (expanded) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fgColor = if (expanded) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .bouncyPress(interactionSource = source, pressedScale = 0.94f)
            .clip(ExpressiveShapes.pill)
            .background(bgColor)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = AppVectorIcons.ActivityReplies,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = if (expanded) {
                "Hide ($replyCount)"
            } else {
                "$replyCount ${if (replyCount == 1) "reply" else "replies"}"
            },
            style = MaterialTheme.typography.labelMedium,
            color = fgColor
        )
    }
}

@Composable
private fun ReplyActionPill(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .bouncyPress(interactionSource = source, pressedScale = 0.94f)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Reply",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun VoteControl(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    selectedTint: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .bouncyPress(interactionSource = interaction, pressedScale = 0.88f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (selected) selectedTint.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) selectedTint else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RoleBadge(label: String) {
    Surface(
        shape = ExpressiveShapes.extraSmall,
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

internal fun formatIsoRelativeTime(timestamp: String): String {
    if (timestamp.isBlank()) return ""
    val epochSeconds = runCatching { Instant.parse(timestamp).epochSecond.toInt() }.getOrNull()
        ?: return ""
    return formatRelativeSeconds(epochSeconds)
}
