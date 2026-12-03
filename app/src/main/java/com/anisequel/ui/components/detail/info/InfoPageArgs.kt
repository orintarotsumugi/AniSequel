package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.Immutable
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.viewmodel.QuickAddStatus

/**
 * Everything the title page receives that is not a modifier or a hoisted scroll
 * state.
 *
 * The page used to spell out twenty parameters at its call site. Adding a callback
 * meant editing a list that had to stay in lockstep with the host. One value keeps
 * the host and the page in step, and remains the sheet's one source of callbacks.
 */
@Immutable
data class InfoPageArgs(
    val subject: AnimeDetailSubject,
    val isDetailLoading: Boolean,
    val isFriendsLoading: Boolean = false,
    val canWriteToAniList: Boolean,
    val holdDurationSeconds: Int,
    val swipeEnabled: Boolean,
    val onAddToPlanning: (MissedSequel) -> Unit,
    val onAddToWatching: (MissedSequel) -> Unit,
    val quickAddStatus: QuickAddStatus = QuickAddStatus(),
    val onAddMediaToPlanning: (MediaNode) -> Unit = {},
    val onAddMediaToWatching: (MediaNode) -> Unit = {},
    val friends: List<MediaFriend> = emptyList(),
    val onClose: () -> Unit,
    val onOpenMedia: (MediaNode) -> Unit = {},
    val onOpenStudio: (Int, String?) -> Unit = { _, _ -> },
    val onOpenCharacter: ((Int) -> Unit)? = null,
    val onOpenStaff: ((Int) -> Unit)? = null,
    val onEditEntry: (() -> Unit)? = null,
    /** Opens the recommendation screen seeded with [MediaNode.id]; null hides the action. */
    val onFindSimilar: ((MediaNode) -> Unit)? = null
)
