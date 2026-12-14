package com.anisequel.ui.components.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisequel.data.model.MediaNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * One title's favourite action: the optimistic state the reader sees, the write
 * behind it, and the rollback when the write fails.
 *
 * ## Why this is not inside the icon
 *
 * The heart is drawn twice on this page - in the hero and in the docked bar - and a
 * state owned by either one would let them disagree after a single tap. It lives
 * here, one instance per media namespace, owned by the sheet: the same place that
 * owns the entry draft and the scroll position for a title, and the same place that
 * survives a scroll from the hero to the bar.
 *
 * ## The optimistic rule
 *
 * The tap sets [override] immediately and sends the write. On success the override
 * stays: the call succeeded, and that is the confirmation - not the mutation's
 * paginated `Favorites` payload, which can omit a title that was just added. On
 * failure the override is dropped, which restores whatever the server last said,
 * and the message goes to [onError] so the page can report it.
 *
 * An override is kept rather than replaced by the next detail node, so a background
 * refresh that answers from AniList's not-yet-updated copy cannot clear a heart that
 * was just filled.
 *
 * ## Why a second tap is dropped
 *
 * [isBusy] is checked before anything is changed. Two requests for one press would
 * toggle twice on the server and leave the reader looking at the state they asked
 * *not* for, which is worse than an ignored tap.
 */
internal class DetailFavouriteState {

    /** What the page should draw, before or after any write. Null means unknown. */
    private var override by mutableStateOf<Boolean?>(null)

    /** A toggle is on the wire. The control is not clickable while this is true. */
    var isBusy by mutableStateOf(false)
        private set

    /**
     * The state to draw for [media]: the confirmed toggle if there is one this
     * session, otherwise the node's own viewer-scoped flag.
     *
     * Null is a real answer here - the detail query has not landed - and the page
     * draws the control disabled rather than as an empty heart.
     */
    fun current(media: MediaNode): Boolean? = override ?: media.isFavourite

    /**
     * Sends the opposite of the current state.
     *
     * Refuses when the state is unknown (there is nothing honest to invert) or while
     * a write is in flight. [onError] receives a message for the page's existing
     * error feedback; nothing else about the failure is kept, because the restored
     * state is the whole of what there is to say.
     */
    fun toggle(
        media: MediaNode,
        editor: EntryEditor,
        scope: CoroutineScope,
        onError: (String) -> Unit
    ) {
        if (isBusy) return
        val known = current(media) ?: return
        val target = !known
        override = target
        isBusy = true
        // Read once, at the press: a node that changes under the request must not
        // change which argument the request was sent with.
        val mediaId = media.id
        val mediaType = media.type
        scope.launch {
            // `finally` rather than a write after the call: a scope that is cancelled
            // while the request is out - the sheet closed mid-flight - would otherwise
            // leave `isBusy` true for the life of this state, and the heart would stay
            // dimmed and untappable on a title the reader re-opened.
            try {
                val result = editor.setFavourite(mediaId, mediaType, target)
                result.onFailure { failure ->
                    // Back to the server's answer. Clearing, rather than assigning
                    // `known`, so a detail node that arrived during the request supplies
                    // the newest answer instead of this one's stale copy.
                    override = null
                    onError(failure.message ?: "Could not update your AniList favourites.")
                }
            } finally {
                isBusy = false
            }
        }
    }
}
