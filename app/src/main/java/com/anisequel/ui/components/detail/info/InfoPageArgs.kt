package com.anisequel.ui.components.detail.info

import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.EntryEditState
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.NovaQuickEditState
import com.anisequel.ui.viewmodel.QuickAddStatus

/**
 * Everything the title page receives that is not a modifier or a hoisted scroll
 * state.
 *
 * The page used to spell out twenty parameters at its call site. Adding a callback
 * meant editing a list that had to stay in lockstep with the host. One value keeps
 * the host and the page in step, and remains the sheet's one source of callbacks.
 */
internal data class InfoPageArgs(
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
    /**
     * The viewer's entry reader, or null when this sheet is read-only.
     *
     * The inline controls write through the same editor the full tab does, so a
     * host with no session gets no inline control rather than one that draws and
     * cannot save. Kept on this args object instead of a second parameter list so
     * the six hosts that open the page cannot drift about which state it gets.
     */
    val entryEditor: EntryEditor? = null,
    /**
     * The sheet's per-title full-form state.
     *
     * Read for the confirmed entry (the baseline an inline save starts from) and
     * its pending changes (which keep the inline controls disabled). Null on a
     * read-only sheet; [entryEditor] and [quickEditState] have to agree.
     */
    val editState: EntryEditState? = null,
    /**
     * The inline editor's optimistic value and save loop, owned by the sheet
     * beside [editState] so a relation hop keeps each title's in-flight write
     * separate.
     */
    val quickEditState: NovaQuickEditState? = null,
    /** Opens the recommendation screen seeded with [MediaNode.id]; null hides the action. */
    val onFindSimilar: ((MediaNode) -> Unit)? = null,
    /** Opens the poster studio for this title; null hides both entry points. */
    val onOpenPoster: ((MediaNode) -> Unit)? = null,
    /**
     * Opens the dedicated watch-order destination for this title.
     *
     * Null on a host that cannot show the page (previews, read-only sheets):
     * the franchise cards then draw without their route rather than with a
     * button that does nothing - the same rule the studio and staff openers
     * follow.
     */
    val onOpenWatchOrder: (() -> Unit)? = null,
    /**
     * Whether the watch-order section is on at all. The switch that turns
     * it off lives on the watch-order page; the relationships card's foot
     * is where it is turned back on.
     *
     * Off hides the summary card and the relationships card's route to the
     * page (leaving its quiet "hidden - Show" row instead); the franchise
     * relationships themselves stay, grouped as always.
     */
    val watchOrderEnabled: Boolean = true
)
