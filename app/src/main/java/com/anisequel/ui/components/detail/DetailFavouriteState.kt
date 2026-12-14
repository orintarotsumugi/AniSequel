package com.anisequel.ui.components.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisequel.data.model.MediaNode
import kotlinx.coroutines.CancellationException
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
 * The tap sets [pending] immediately and sends the write. On success the override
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
 * [isBusy] is checked before anything is changed, before the request coroutine is
 * even created. Two requests for one press would toggle twice on the server and
 * leave the reader looking at the state they asked *not* for, which is worse than an
 * ignored tap.
 *
 * The check and the rule it applies live in [favouriteGuard], shared with the pure
 * kernel the unit tests press twice on one frame - a `runTest` cannot reproduce that
 * window, because its `StandardTestDispatcher` never runs a coroutine on the
 * caller's thread - so the two cannot drift.
 */
internal class DetailFavouriteState {

    /** What the page should draw, before or after any write. Null means unknown. */
    private var pending by mutableStateOf<Boolean?>(null)

    /** A toggle is on the wire. The control is not clickable while this is true. */
    var isBusy by mutableStateOf(false)
        private set

    /**
     * The synchronous half of [isBusy], and the one [toggle] actually refuses on.
     *
     * A plain field rather than a snapshot-state read on purpose: this is checked on
     * the press, and must answer from the caller's own thread the instant the first
     * press set it. See the comment in [toggle].
     *
     * Internal rather than private so `FavouriteToggleKernelTest` can hand the same
     * value to [favouriteGuard]: a test can write this field, but only a press can
     * set it, which is the property being pinned.
     */
    internal var inFlight = false

    /**
     * The state to draw for [media]: the confirmed toggle if there is one this
     * session, otherwise the node's own viewer-scoped flag.
     *
     * Null is a real answer here - the detail query has not landed - and the page
     * draws the control disabled rather than as an empty heart.
     */
    fun current(media: MediaNode): Boolean? = pending ?: media.isFavourite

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
        val known = current(media)
        if (!favouriteGuard(inFlight = inFlight, serverSays = known)) return
        val target = known != true
        pending = target
        isBusy = true
        // Read once, at the press: a node that changes under the request must not
        // change which argument the request was sent with.
        val mediaId = media.id
        val mediaType = media.type
        // The in-flight guard is taken here, before the coroutine exists, and not
        // only in `isBusy` above.
        //
        // This *was* wrong: the launch was not guaranteed to reach the first
        // suspension before the platform thread returned to Compose, so a second tap
        // in that window read `isBusy == false`, some states in fact kept it false
        // for the whole request, and the reader's double tap sent two writes - one
        // favourite, one unfavourite - and landed on the state they did not ask for.
        // The same flag read by [isBusy] is now set on the caller's thread, so two
        // taps on one main-thread frame can never both get through.
        //
        // The lock is released from the request's completion: a scope that is
        // cancelled while the request is out - the sheet closed mid-flight - would
        // otherwise leave the heart dimmed and untappable on a title the reader
        // re-opened, which is why this is not just a `finally` inside the coroutine.
        inFlight = true
        val job = scope.launch {
            try {
                val result = editor.setFavourite(mediaId, mediaType, target)
                result.onFailure { failure ->
                    // Back to the server's answer. Clearing, rather than assigning
                    // `known`, so a detail node that arrived during the request supplies
                    // the newest answer instead of this one's stale copy.
                    pending = null
                    onError(failure.message ?: "Could not update your AniList favourites.")
                }
            } finally {
                release()
            }
        }
        job.invokeOnCompletion { cause ->
            // Cancelled before the body could run its `finally`: nothing was sent, so
            // nothing is confirmed and the optimistic fill has to go with it.
            if (cause is CancellationException) {
                pending = null
                release()
            }
        }
    }

    /**
     * Ends the request, however it ended.
     *
     * [pending] is only dropped on failure or cancellation, never on success: the
     * successful call is the confirmation the override stands in for.
     */
    private fun release() {
        inFlight = false
        isBusy = false
    }
}
