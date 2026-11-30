package com.anisequel.domain.ui

/**
 * How Home's "Made for You" rail draws a recommendation.
 *
 * Every option is deliberately small. This rail sits under the list the reader
 * opened Home for, so a poster large enough to compete with the sequel feed would
 * be the wrong invitation; these three answer "how much detail" instead. The
 * stored value is a stable name, not the ordinal, so adding a style later cannot
 * move an existing choice.
 */
enum class MadeForYouStyle(
    val storageValue: String,
    val displayName: String,
    val blurb: String
) {
    COMPACT(
        storageValue = "compact",
        displayName = "Compact",
        blurb = "Small covers with the match percentage and one line of detail."
    ),
    ROWS(
        storageValue = "rows",
        displayName = "Rows",
        blurb = "A tiny cover beside the title and score - more picks per screen."
    ),
    MINI(
        storageValue = "mini",
        displayName = "Mini",
        blurb = "The smallest covers, a title underneath and no extra metadata."
    );

    companion object {
        val DEFAULT = COMPACT

        fun fromStorage(value: String?): MadeForYouStyle =
            entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}
