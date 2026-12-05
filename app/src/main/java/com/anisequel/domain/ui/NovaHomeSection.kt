package com.anisequel.domain.ui

/**
 * The shelves on the new Home, in the order the reader arranged them.
 *
 * The list is an ordered enum rather than a set of booleans because the same four
 * rows have to be drawn by Home *and* by the Settings preview, and a setting that
 * only stored "recommendations at the bottom" would make every future move another
 * key. The storage value is a stable name, never the ordinal: adding a section in a
 * later build must not silently move every reader's shelves.
 */
enum class NovaHomeSection(
    val storageValue: String,
    val title: String,
    val subtitle: String
) {
    CONTINUE_WATCHING(
        storageValue = "continue_watching",
        title = "Continue Watching",
        subtitle = "In-progress anime, as a poster rail"
    ),
    ARRIVING(
        storageValue = "arriving",
        title = "Arriving",
        subtitle = "New episodes and releases from your list"
    ),
    MISSED_SEQUELS(
        storageValue = "missed_sequels",
        title = "Missed Sequels",
        subtitle = "Search, quick filters and the sequel feed"
    ),
    RECOMMENDATIONS(
        storageValue = "recommendations",
        title = "Made for You",
        subtitle = "Personal picks from your saved taste"
    );

    companion object {
        /**
         * The shipped order: recommendations at the bottom.
         *
         * They used to sit above the sequel feed, which pushed the list the reader
         * actually opened Home for below a discovery shelf. The bottom is also the
         * natural place for a rail that can be collapsed from its own header.
         */
        val DefaultOrder: List<NovaHomeSection> = listOf(
            CONTINUE_WATCHING,
            ARRIVING,
            MISSED_SEQUELS,
            RECOMMENDATIONS
        )

        fun fromStorage(value: String?): NovaHomeSection? =
            entries.firstOrNull { it.storageValue == value }

        /**
         * Reads a stored order, repairing anything a hand-edited file or an older
         * build left behind.
         *
         * Missing sections are appended in the shipped order rather than dropped:
         * a value written before a section existed must not make that section
         * disappear from Home. Unknown tokens are ignored for the same reason.
         */
        fun parse(raw: String?): List<NovaHomeSection> {
            val parsed = raw
                .orEmpty()
                .split(',')
                .mapNotNull(::fromStorage)
                .distinct()
            if (parsed.isEmpty()) return DefaultOrder
            return parsed + DefaultOrder.filterNot { it in parsed }
        }

        fun serialize(order: List<NovaHomeSection>): String =
            order.distinct().joinToString(",") { it.storageValue }
    }
}
