package com.anisequel.ui.components.detail.comments

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.comments.CommentSortOrder
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.viewmodel.DantotsuCommentsUiState

/**
 * The comments page's header and filter strip.
 *
 * Split from [MediaCommentsPage] because the controls change for a different
 * reason than the thread below them: this is the page's chrome, and the list is
 * the conversation. Keeping them together also put the file over the size
 * ceiling, which is the point at which the two jobs have to be named apart.
 */
@Composable
internal fun CommentsTopBar(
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
                .size(48.dp)
                .testTag("comments_close")
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.Close,
                    contentDescription = "Close",
                    modifier = Modifier.size(20.dp)
                )
            }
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
        CommentsSortButton(
            sortOrder = sortOrder,
            expanded = sortMenuExpanded,
            onExpandedChange = onSortMenuChange,
            onSelectSort = onSelectSort
        )
        CommentsRefreshButton(isLoading = isLoading, onRefresh = onRefresh)
    }
}

@Composable
private fun CommentsSortButton(
    sortOrder: CommentSortOrder,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectSort: (CommentSortOrder) -> Unit
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(
                imageVector = AppVectorIcons.SortOrder,
                contentDescription = "Sort comments",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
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
                        onExpandedChange(false)
                        onSelectSort(order)
                    }
                )
            }
        }
    }
}

@Composable
private fun CommentsRefreshButton(
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    if (isLoading) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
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

@Composable
internal fun CommentsFilterStrip(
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
            onClick = { if (manualTag != null) onClearFilter() else onOpenFilterDialog() },
            leadingIcon = {
                Icon(
                    imageVector = AppVectorIcons.Filter,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = {
                Text(
                    when {
                        manualTag != null -> "${DantotsuAutoTag.formatChip(manualTag, state.isManga)} \u00d7"
                        activeFilter != null && progress <= 0 ->
                            "${DantotsuAutoTag.formatChip(activeFilter, state.isManga)} \u00d7"
                        else -> "Filter tag"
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
