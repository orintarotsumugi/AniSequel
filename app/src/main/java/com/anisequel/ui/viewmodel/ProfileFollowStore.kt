package com.anisequel.ui.viewmodel

import com.anisequel.data.repository.AniListRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The follow relationship on one profile, and the one toggle it makes.
 *
 * ## Why this is not part of `UserOverviewViewModel`
 *
 * The same split `ActivityComposerStore` makes, for the same reason: the profile
 * page is a paged read of somebody's document, while this is one relationship with
 * its own confirmation, in-flight flag and failure state. The overview ViewModel
 * was already at the file-size ceiling before this store existed, and folding a
 * second write pipeline into it would have meant either breaking that ceiling or
 * moving unrelated load code to make room.
 *
 * ## Why the confirmation lives here
 *
 * The follow button's tap must never reach the mutation: AniList's `ToggleFollow`
 * flips in both directions, so a stray or doubled tap does not merely repeat the
 * request, it undoes it. The store therefore holds an explicit `confirming` state
 * between the tap and the request - the UI's only way to the mutation is
 * [confirmToggle], which requires it - and clears its in-flight guard only when
 * the server answers. A test can then pin "no request before confirmation" against
 * the store alone, with no composable in the room.
 *
 * ## Optimism, with rollback
 *
 * [confirmToggle] flips the displayed relationship immediately and restores the
 * previous one if the request fails, keeping the failure beside the button. The
 * optimistic value is a courtesy, not the authority: a success adopts whatever
 * relationship the server returned, so a tap that raced a change made elsewhere
 * (another device unfollowed first) resolves to the server's state, not the
 * tap's. [seed] does the same work for loads and refreshes.
 */
class ProfileFollowStore(
    private val repository: AniListRepository,
    private val scope: CoroutineScope,
    /** The signed-in viewer's id; null signed out and in the demo. */
    private val viewerId: Int?,
    private val isDemo: Boolean
) {

    data class FollowState(
        val userId: Int? = null,
        val isFollowing: Boolean = false,
        val isFollower: Boolean = false,
        /**
         * A follow request is waiting on an approval-required account.
         *
         * Since the 2026-12-23 schema both the profile query and
         * `ToggleFollow` answer `isFollowRequested` directly, and that server
         * flag is preferred everywhere it is present. The older inference - the
         * viewer asked to follow and `isFollowing` still came back false - stays
         * as the fallback for responses without the field, so a pending request
         * on an older payload is not lost. [seed] and [confirmToggle] never
         * derive this from optimism, since the optimistic flip reads as
         * following for the flight.
         */
        val followRequested: Boolean = false,
        val isPending: Boolean = false,
        val error: String? = null,
        val confirming: Boolean = false
    ) {
        /** Both directions held - the only state that is a mutual follow. */
        val isMutual: Boolean get() = isFollowing && isFollower
    }

    private val _state = MutableStateFlow(FollowState())
    val state: StateFlow<FollowState> = _state.asStateFlow()

    /**
     * Adopts the relationship a profile load or refresh reported.
     *
     * A fresh person resets the store - a confirmation armed for one profile must
     * never be confirmable against another. A refresh of the same person adopts
     * the server's flags, except while a toggle is in flight: overwriting the
     * optimistic flip mid-request would make the button flicker back before the
     * answer, and the answer is about to replace both values anyway.
     */
    fun seed(
        userId: Int,
        isFollowing: Boolean,
        isFollower: Boolean,
        isFollowRequested: Boolean? = null
    ) {
        val current = _state.value
        val requested = when {
            isFollowing -> false
            isFollowRequested != null -> isFollowRequested
            // Older payloads omit the field: a pending request still survives a
            // refresh that reports not-following, and following clears it.
            current.userId == userId -> current.followRequested
            else -> false
        }
        _state.value = when {
            current.userId != userId ->
                FollowState(
                    userId = userId,
                    isFollowing = isFollowing,
                    isFollower = isFollower,
                    followRequested = requested
                )
            current.isPending -> current
            else -> current.copy(
                isFollowing = isFollowing,
                isFollower = isFollower,
                followRequested = requested
            )
        }
    }

    /** Whether a follow toggle may be offered for [userId] at all. */
    fun canToggle(userId: Int): Boolean =
        !isDemo && viewerId != null && userId != viewerId

    /**
     * Arms (or disarms) the confirmation.
     *
     * The only entrance to [confirmToggle]; refused for a self-follow, a demo, a
     * signed-out viewer and while a previous toggle is still in flight, so none of
     * those can reach the mutation through a stale button.
     */
    fun setConfirming(confirming: Boolean) {
        val current = _state.value
        val target = current.userId ?: return
        if (!canToggle(target) || current.isPending) return
        _state.value = current.copy(confirming = confirming, error = null)
    }

    /** Drops the last failure, for a fresh attempt or a closed dialog. */
    fun clearError() {
        val current = _state.value
        if (current.error != null) _state.value = current.copy(error = null)
    }

    /**
     * Executes the armed toggle.
     *
     * No-ops unless a confirmation is armed, so a button handler that skipped the
     * dialog cannot spend a mutation. The displayed state flips optimistically;
     * success adopts the server's relationship, failure restores the previous one
     * and keeps the reason.
     */
    fun confirmToggle(note: String? = null) {
        val current = _state.value
        val target = current.userId ?: return
        if (!current.confirming || current.isPending || !canToggle(target)) return

        val flipped = !current.isFollowing
        _state.value = current.copy(
            isFollowing = flipped,
            isPending = true,
            confirming = false,
            error = null
        )
        scope.launch {
            try {
                repository.toggleFollow(target, note).fold(
                    onSuccess = { relationship ->
                        val serverFollowing = relationship.isFollowing ?: flipped
                        val serverRequested = relationship.isFollowRequested
                        _state.value = _state.value.copy(
                            isFollowing = serverFollowing,
                            isFollower = relationship.isFollower
                                ?: _state.value.isFollower,
                            // Prefer the server's explicit flag. Older responses
                            // omit it, so keep the inference as fallback: asked
                            // to follow, server says not following, and no
                            // request was already pending means the account
                            // requires approval and this answer filed a request;
                            // a pending request cancelled by this tap clears.
                            followRequested = when {
                                serverFollowing -> false
                                serverRequested != null -> serverRequested
                                else -> flipped && !serverFollowing &&
                                    !current.followRequested
                            },
                            isPending = false
                        )
                    },
                    onFailure = { error ->
                        _state.value = _state.value.copy(
                            isFollowing = current.isFollowing,
                            isPending = false,
                            error = error.message ?: "Couldn't update the follow."
                        )
                    }
                )
            } catch (cancelled: CancellationException) {
                _state.value = _state.value.copy(
                    isFollowing = current.isFollowing,
                    isPending = false
                )
                throw cancelled
            }
        }
    }
}
