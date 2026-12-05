package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode

/**
 * The one place that answers "which adapter for this type".
 *
 * Screens and the ViewModel take an adapter from here rather than branching on
 * `if (manga)`, so a third type is a registry entry and not a search for every
 * branch.
 */
object DiscoveryAdapters {
    fun forType(type: DiscoveryMediaType): DiscoveryAdapter = when (type) {
        DiscoveryMediaType.ANIME -> AnimeDiscoveryAdapter
        DiscoveryMediaType.MANGA -> MangaDiscoveryAdapter
    }

    /** Maps a relation node whose type may be either; null for an unknown type. */
    fun adaptAny(node: MediaNode): DiscoveryMedia? {
        val type = DiscoveryMediaType.fromNode(node) ?: return null
        return forType(type).adapt(node)
    }
}

/** Where a Next Up pool comes from. Kept abstract so tests need no repository. */
fun interface PlanningMediaSource {
    suspend fun load(
        type: DiscoveryMediaType,
        forceRefresh: Boolean
    ): Result<List<DiscoveryMedia>>
}
