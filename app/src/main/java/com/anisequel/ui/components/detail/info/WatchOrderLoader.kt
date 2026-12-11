package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.isManga
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.candidateSimilarity
import com.anisequel.domain.franchise.hasVerifiedSpineLinkTo
import com.anisequel.domain.franchise.titleAliases

/**
 * Everything the watch-order page needs that the subject's own page did not carry.
 *
 * [graphEdges] is the verified graph - the subject's edges, one bounded level of
 * fetched neighbours, and any search candidate whose own page verified it - and
 * the page derives both orderings from it with the pure builder, so switching
 * Recommended/Release never reloads. [unconfirmed] travelled separately by
 * design: it is the half that must never be sequenced.
 */
internal data class WatchOrderData(
    val subject: MediaNode,
    val graphEdges: List<WatchGraphEdge>,
    val unconfirmed: List<MediaNode> = emptyList()
)

/**
 * Loads a watch order: direct edges first, one bounded level beyond them, and a
 * single searched alias only when the direct edges leave the spine unverified.
 *
 * The composition local is the recommendation row's pattern - the info page is a
 * drawing of the facts it was given and must not grow a repository parameter
 * through every sheet host - so the loader is provided once at the app root and
 * is null in previews, where the page builds from the subject's edges alone.
 */
fun interface WatchOrderLoader {
    suspend fun load(subject: MediaNode): Result<WatchOrderData>
}

/** Null outside the signed-in app graph, where there is no repository to ask. */
val LocalWatchOrderLoader = staticCompositionLocalOf<WatchOrderLoader?> { null }

/** The one adapter from [AniListRepository] to the page's loader contract. */
internal fun watchOrderLoader(repository: AniListRepository): WatchOrderLoader =
    WatchOrderLoader { subject -> WatchOrderFetcher(repository).fetch(subject) }

/**
 * The fetch itself, behind a cache.
 *
 * One instance lives at the app root beside the repository, so a title's order
 * is resolved once per process: reopening the same page replays the answer
 * instead of spending the request budget it already spent. Only successes are
 * cached - a failed or partial resolution is not a permanent answer, and the
 * next open may succeed where this one found AniList rate-limited.
 *
 * Depth is the budget, stated plainly: the subject's own edges (already paid
 * for by the detail query), then details for up to [MAX_DEPTH_TWO_FETCHES]
 * spine neighbours, then - only if no verified spine edge exists at all - one
 * search and up to [MAX_CANDIDATE_FETCHES] verification fetches. Every request
 * is sequential, so the page adds a bounded walk on top of the repository's own
 * coalescing rather than a fan-out against the rate limit.
 */
private class WatchOrderFetcher(
    private val repository: AniListRepository
) {
    private val cache = mutableMapOf<String, WatchOrderData>()

    suspend fun fetch(subject: MediaNode): Result<WatchOrderData> {
        val key = subject.namespaceKey
        cache[key]?.let { return Result.success(it) }
        return runCatching {
            val edges = mutableListOf<WatchGraphEdge>().apply {
                subject.relations?.edges.orEmpty().forEach { edge ->
                    this += WatchGraphEdge(subject, edge)
                }
            }
            var unconfirmed: List<MediaNode> = emptyList()

            expandOneLevel(subject, edges)

            if (!edges.hasVerifiedSpine(subject)) {
                unconfirmed = searchCandidates(subject, edges)
            }
            WatchOrderData(subject, edges, unconfirmed)
        }.onSuccess { cache[key] = it }
    }

    /**
     * One level past the subject: the details of its prequels and sequels, whose
     * own edges extend the spine in both directions (the season before the
     * prequel, the season after the sequel) without crawling the franchise.
     * Side material is not fetched - nothing beyond it belongs in a sequence -
     * and a neighbour whose detail fails to load simply contributes no edges.
     */
    private suspend fun expandOneLevel(subject: MediaNode, edges: MutableList<WatchGraphEdge>) {
        val spineNodes = edges.mapNotNull { (owner, edge) ->
            if (owner.franchiseKeyOf() != subject.franchiseKeyOf()) null
            else edge.node.takeIf { edge.isSpineOf(subject) }
        }.distinctBy { it.franchiseKeyOf() }
        for (neighbour in spineNodes.take(MAX_DEPTH_TWO_FETCHES)) {
            val detail = repository.getMediaDetail(neighbour.id, neighbour.type)
                .getOrNull() ?: continue
            detail.relations?.edges.orEmpty().forEach { edge ->
                edges += WatchGraphEdge(detail, edge)
            }
        }
    }

    /**
     * The alias fallback, for a franchise AniList never wired together.
     *
     * One search on the subject's strongest spelling (romaji first - the order
     * [titleAliases] already encodes), shortlisted by token resemblance so a
     * neighbouring franchise that merely shares a word does not spend a fetch,
     * then verified the only honest way: the candidate's own page must carry an
     * edge back to the subject saying sequel, prequel or parent. Resemblance
     * alone promotes nobody; the unverified shortlist is returned separately
     * for the page to label as exactly that.
     */
    private suspend fun searchCandidates(
        subject: MediaNode,
        edges: MutableList<WatchGraphEdge>
    ): List<MediaNode> {
        val query = subject.titleAliases().firstOrNull() ?: return emptyList()
        val searchType = if (subject.isManga) MediaSearchType.MANGA else MediaSearchType.ANIME
        val found = repository.searchMedia(query, searchType).getOrNull().orEmpty()
        val known = edges.mapTo(mutableSetOf()) { it.edge.node.franchiseKeyOf() } +
            subject.franchiseKeyOf()
        val shortlist = found
            .filter { it.franchiseKeyOf() !in known }
            .map { candidate -> candidate to candidateSimilarity(candidate, subject) }
            .filter { (_, similarity) -> similarity >= MIN_CANDIDATE_SIMILARITY }
            .sortedWith(
                compareByDescending<Pair<MediaNode, Float>> { it.second }.thenBy { it.first.id }
            )
            .map { it.first }
            .take(MAX_CANDIDATE_FETCHES)

        val unconfirmed = mutableListOf<MediaNode>()
        for (candidate in shortlist) {
            val detail = repository.getMediaDetail(candidate.id, candidate.type).getOrNull()
            if (detail != null && detail.hasVerifiedSpineLinkTo(subject)) {
                detail.relations?.edges.orEmpty().forEach { edge ->
                    edges += WatchGraphEdge(detail, edge)
                }
            } else {
                unconfirmed += candidate
            }
        }
        return unconfirmed
    }

    /** Whether any direct edge already proves a spine through the subject. */
    private fun List<WatchGraphEdge>.hasVerifiedSpine(subject: MediaNode): Boolean =
        any { (owner, edge) ->
            owner.franchiseKeyOf() == subject.franchiseKeyOf() && edge.isSpineOf(subject)
        }

    private fun MediaNode.franchiseKeyOf(): Pair<String, Int> =
        type?.uppercase().orEmpty() to id

    private fun com.anisequel.data.model.MediaRelationEdge.isSpineOf(
        subject: MediaNode
    ): Boolean {
        if (node.id == subject.id) return false
        val ownType = if (subject.isManga) "MANGA" else "ANIME"
        val sameMedium = node.type.equals(ownType, ignoreCase = true) ||
            node.type.isNullOrBlank()
        val kind = relationType?.uppercase(java.util.Locale.ROOT)
        return sameMedium && (kind == "PREQUEL" || kind == "SEQUEL" || kind == "PARENT")
    }

    private companion object {
        const val MAX_DEPTH_TWO_FETCHES = 4
        const val MAX_CANDIDATE_FETCHES = 3
        const val MIN_CANDIDATE_SIMILARITY = 0.5f
    }
}
