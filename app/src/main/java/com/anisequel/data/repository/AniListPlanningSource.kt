package com.anisequel.data.repository

import com.anisequel.domain.discovery.DiscoveryAdapters
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.PlanningMediaSource
import kotlinx.coroutines.flow.Flow

/**
 * Adapts the repository's Planning read to the discovery engine's type.
 *
 * The adapter is chosen per media type, and each node is mapped through it. A
 * node that comes back with the wrong type is dropped rather than coerced; the
 * repository's query is typed, so this only fires on a malformed answer, and
 * "drop" is the safe failure.
 */
class AniListPlanningSource(
    private val repository: AniListRepository,
    private val userId: Int
) : PlanningMediaSource {
    override val mutations: Flow<Long> = repository.listMutationVersion

    override suspend fun load(
        type: DiscoveryMediaType,
        forceRefresh: Boolean
    ): Result<List<DiscoveryMedia>> {
        val adapter = DiscoveryAdapters.forType(type)
        return repository.getPlanningMedia(
            userId = userId,
            mediaType = type.apiValue,
            forceRefresh = forceRefresh
        ).map { nodes -> nodes.mapNotNull(adapter::adapt) }
    }
}
