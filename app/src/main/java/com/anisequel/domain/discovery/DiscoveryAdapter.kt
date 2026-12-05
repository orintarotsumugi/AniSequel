package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode

/** One labelled line on a discovery card ("Episodes", "Winter 2024", …). */
data class DiscoveryFact(
    val label: String,
    val value: String
)

/**
 * Everything that genuinely differs between anime and manga discovery.
 *
 * The engine, picker, collections, persistence, navigation and gesture handling
 * are shared. This interface is the seam: each implementation maps its own
 * AniList nodes, describes the filters that make sense for it, and chooses the
 * facts a card prints. Adding a third media type later means one adapter, not a
 * second feature.
 */
interface DiscoveryAdapter {
    val mediaType: DiscoveryMediaType

    /**
     * Maps a node, or returns null when it is not this adapter's media type.
     *
     * Rejecting a mismatch instead of coercing it is what keeps a manga id from
     * entering the anime pool when a query or a stale snapshot returns the wrong
     * type.
     */
    fun adapt(node: MediaNode): DiscoveryMedia?

    /** The media-specific card metadata, in reading order. */
    fun facts(media: DiscoveryMedia): List<DiscoveryFact>

    /** The filter specs this media type offers, grouped by their own group. */
    val filterSpecs: List<DiscoveryFilterSpec>

    /** The status word used on a card: a manga is publishing, not airing. */
    fun releaseStatusLabel(status: String?): String
}
