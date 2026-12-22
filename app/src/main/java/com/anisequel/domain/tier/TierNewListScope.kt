package com.anisequel.domain.tier

import com.anisequel.domain.list.ListStatuses

/**
 * What a brand-new tier list should include when it opens.
 *
 * ## Why a scope instead of carrying the last board's filter over
 *
 * A filter is a question about the board that is open, so moving between existing
 * lists keeps the reader's statuses, genres and search where they were. A new list
 * is a different act: the filter left over from the previous board could be a
 * search for one title or a genre chip that hides everything in the new shelf, and
 * the reader would open a list that looked empty for no visible reason. Asking
 * once, in the same terms the filter sheet already uses, gives the new board a
 * known starting point without inheriting invisible state.
 *
 * The choices are deliberately the three questions a tier list asks first: what am
 * I in the middle of, what have I not started, or everything. Each produces a
 * fresh [TierFilter] for the shelf, clearing the previous query and facet filters so
 * nothing from another board leaks through.
 */
enum class TierNewListScope {
    /** Titles in progress: watching for anime, reading for manga. */
    IN_PROGRESS,

    /** The planning list: plan to watch for anime, plan to read for manga. */
    PLANNING,

    /** Every title on the shelf, planning included. */
    EVERYTHING;

    /**
     * The option's chip label, in the shelf's own words.
     *
     * The tokens are shared and the wording is not: a manga board asks what you
     * are reading, not what you are watching, which is why this reads through
     * [ListStatuses.label] rather than hard-coding either pair.
     */
    fun label(mediaType: TierMediaType): String {
        val isManga = mediaType == TierMediaType.MANGA
        return when (this) {
            IN_PROGRESS -> "${ListStatuses.label(ListStatuses.CURRENT, isManga)} now"
            PLANNING -> ListStatuses.label(ListStatuses.PLANNING, isManga)
            EVERYTHING -> "Everything"
        }
    }

    /** One sentence under the option explaining what the filter will show. */
    fun description(mediaType: TierMediaType): String {
        val isManga = mediaType == TierMediaType.MANGA
        return when (this) {
            IN_PROGRESS ->
                "Only the titles you are ${if (isManga) "reading" else "watching"} right now."

            PLANNING ->
                "Only the titles you plan to ${if (isManga) "read" else "watch"}."

            EVERYTHING ->
                "Every title in your ${mediaType.libraryLabel}, including your plan list."
        }
    }

    /**
     * A fresh filter for a list of [mediaType] opened under this scope.
     *
     * Built from [TierFilter]'s defaults rather than copied from the open board:
     * the status set is the only thing this scope chooses, and every other
     * dimension starts clear. The hidden-status set is derived from the shelf's
     * own options instead of the six-token list so a status added to one shelf
     * cannot be silently invisible on the other.
     */
    fun initialFilter(mediaType: TierMediaType): TierFilter {
        val shownStatus = when (this) {
            IN_PROGRESS -> ListStatuses.CURRENT
            PLANNING -> ListStatuses.PLANNING
            EVERYTHING -> null
        }
        val hidden = if (shownStatus == null) {
            emptySet()
        } else {
            mediaType.listStatusOptions
                .map { it.value }
                .filter { it != shownStatus }
                .toSet()
        }
        return TierFilter(
            hiddenListStatuses = hidden,
            mediaType = mediaType
        )
    }
}
