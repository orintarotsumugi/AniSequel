package com.anisequel.domain.notifications

/**
 * Which kinds of notification the reader wants to see.
 *
 * These are local view preferences, not Android notification permission and not
 * AniList settings. Turning one off hides those rows from this app inbox; it
 * does not dismiss anything on the server, because AniList notification
 * document has no per-type dismissal for a viewer.
 */
data class NotificationPreferences(
    /** Local unread tracking. Off means no dot, no pill count, no new section. */
    val trackingEnabled: Boolean = true,
    /** Opening a row marks it read. */
    val markReadOnOpen: Boolean = true,
    val airing: Boolean = true,
    val likes: Boolean = true,
    val replies: Boolean = true,
    val mentions: Boolean = true,
    val messages: Boolean = true,
    val follows: Boolean = true,
    val mediaUpdates: Boolean = true,
    val submissions: Boolean = true
) {
    fun isEnabled(kind: NotificationKind): Boolean = when (kind.category) {
        NotificationCategory.AIRING -> airing
        NotificationCategory.LIKES -> likes
        NotificationCategory.REPLIES -> replies
        NotificationCategory.MENTIONS -> mentions
        NotificationCategory.MESSAGES -> messages
        NotificationCategory.FOLLOWS -> follows
        NotificationCategory.MEDIA_UPDATES -> mediaUpdates
        NotificationCategory.SUBMISSIONS -> submissions
        null -> true
    }

    fun isFilterEnabled(filter: NotificationFilter): Boolean = when (filter) {
        NotificationFilter.ALL -> true
        // Without local tracking every row is read, so the chip would always
        // open an empty inbox. Hiding it is the honest state, not a bug.
        NotificationFilter.UNREAD -> trackingEnabled
        NotificationFilter.AIRING -> airing
        NotificationFilter.ACTIVITY -> likes || replies || mentions || follows
        NotificationFilter.MESSAGES -> messages
        NotificationFilter.REPLIES -> replies
        NotificationFilter.MENTIONS -> mentions
        NotificationFilter.LIKES -> likes
        NotificationFilter.FOLLOWS -> follows
        NotificationFilter.MEDIA_UPDATES -> mediaUpdates
        NotificationFilter.SUBMISSIONS -> submissions
    }

    /**
     * The chips worth drawing, in the order they are drawn.
     *
     * `UNREAD` is manually placed after `ALL` because `entries` order is the
     * declaration order and the enum declares it second already; the explicit
     * list keeps that true even if a future kind is inserted in the middle.
     */
    fun visibleFilters(): List<NotificationFilter> = buildList {
        add(NotificationFilter.ALL)
        if (trackingEnabled) add(NotificationFilter.UNREAD)
        addAll(
            NotificationFilter.entries.filter {
                it != NotificationFilter.ALL &&
                    it != NotificationFilter.UNREAD &&
                    isFilterEnabled(it)
            }
        )
    }

    /** True when no category at all is on, so the inbox should say so. */
    val allCategoriesOff: Boolean
        get() = !airing && !likes && !replies && !mentions && !messages &&
            !follows && !mediaUpdates && !submissions
}