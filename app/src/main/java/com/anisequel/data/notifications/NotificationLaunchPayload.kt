package com.anisequel.data.notifications

/**
 * What one launch intent asked the Activity to open, and whether it is new.
 *
 * The trap this exists for is Android's recreation path. A tap into a process
 * that has been killed does not always reach `onNewIntent`: the task's saved
 * state is restored first, so `onCreate` sees a non-null `savedInstanceState`
 * *and* the new intent. The old code read the extras only when the bundle was
 * null, then restored the previous - usually already delivered - request from
 * the bundle, so the tap opened the app wherever it was last left.
 *
 * A rotation is the opposite case: the same intent is replayed with the same
 * extras, and reading it again would yank the reader back to the destination
 * after they had moved on. The token is therefore the identity of one launch
 * payload, not of the Activity; it is saved beside the pending request and
 * compared on recreation. `onNewIntent` does not need the comparison, because
 * that callback only runs for a newly delivered intent.
 *
 * The same guard used to sit on the widget and inbox extras, which had the same
 * dropped-tap failure, so all three are part of one token. The payload is
 * described by primitives rather than by an `Intent` so the decision stays a
 * JVM unit test instead of a lifecycle that can only be exercised on a device.
 */
internal object NotificationLaunchPayload {

    /**
     * Stable identity of one launch's request.
     *
     * The ids are part of it because one group can be re-posted with the same
     * route and a different set (a like folded into an existing row).
     */
    fun token(
        route: String?,
        ids: IntArray?,
        openInbox: Boolean,
        openProfileActivity: Boolean
    ): String = buildString {
        append(route.orEmpty())
        append('|')
        append(ids?.joinToString(",").orEmpty())
        append('|')
        append(if (openInbox) '1' else '0')
        append(if (openProfileActivity) '1' else '0')
    }

    /** Whether this intent asked for anything at all. */
    fun hasPayload(
        route: String?,
        ids: IntArray?,
        openInbox: Boolean,
        openProfileActivity: Boolean
    ): Boolean = !route.isNullOrBlank() || (ids != null && ids.isNotEmpty()) ||
        openInbox || openProfileActivity

    /**
     * True when this launch asks for something other than [handledToken].
     *
     * A null [handledToken] is a first launch or a bundle from an older build:
     * consuming the payload is the safe answer, because a duplicate navigation
     * is visible and a dropped one is not.
     */
    fun isUnhandled(
        route: String?,
        ids: IntArray?,
        openInbox: Boolean,
        openProfileActivity: Boolean,
        handledToken: String?
    ): Boolean {
        if (!hasPayload(route, ids, openInbox, openProfileActivity)) return false
        return token(route, ids, openInbox, openProfileActivity) != handledToken
    }
}
