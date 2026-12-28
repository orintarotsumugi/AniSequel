package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.isManga
import com.anisequel.data.repository.AniListRepository
import com.anisequel.domain.franchise.WatchGraphEdge
import com.anisequel.domain.franchise.candidateSimilarity
import com.anisequel.domain.franchise.hasVerifiedSpineLinkTo
import com.anisequel.domain.franchise.titleAliases
import kotlinx.coroutines.CancellationException
import java.util.Locale

/**
 * Everything the watch-order page needs that the subject's own page did not carry.
 *
 * [graphEdges] is the verified graph - the subject's edges, every same-medium
 * spine season reachable from it, and any search candidate whose own page
 * verified it - and the page derives both orderings from it with the pure
 * builder, so switching Recommended/Release never reloads. [unconfirmed]
 * travelled separately by design: it is the half that must never be sequenced.
 */
data class WatchOrderData(
    val subject: MediaNode,
    val graphEdges: List<WatchGraphEdge>,
    val unconfirmed: List<MediaNode> = emptyList()
)

/**
 * Loads a watch order: the subject's direct edges, then a complete breadth-first
 * walk of the verified season spine, and a single searched alias only when the
 * direct edges leave the spine unverified.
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
internal fun watchOrderLoader(repository: AniListRepository): WatchOrderLoader {
    val fetcher = WatchOrderFetcher(repository)
    return WatchOrderLoader { subject -> fetcher.fetch(subject) }
}

/**
 * The complete expansion the info page's relationships card reads.
 *
 * A separate interface from [WatchOrderLoader] because the two callers ask
 * different questions, even though they now share the same spine walk. The order
 * page needs `WatchOrderData` and its unconfirmed list; the card needs only the
 * edges, so the grouping rule stays in
 * [com.anisequel.domain.franchise.franchiseGroups] and the loader remains a
 * network walk that a test can replace.
 *
 * The card follows the spine, not every relation. Following an adaptation,
 * spin-off or side story as a traversal gateway made that page's relations look
 * like the subject's own; the side material attached to the seasons on the
 * spine is already in their edges, with its real owner preserved.
 */
fun interface FranchiseGraphLoader {
    suspend fun load(subject: MediaNode): Result<List<WatchGraphEdge>>
}

/** Null outside the signed-in app graph, where there is no repository to ask. */
val LocalFranchiseGraphLoader = staticCompositionLocalOf<FranchiseGraphLoader?> { null }

/** The one adapter from [AniListRepository] to the card's loader contract. */
internal fun franchiseGraphLoader(repository: AniListRepository): FranchiseGraphLoader {
    val fetcher = WatchOrderFetcher(repository)
    return FranchiseGraphLoader { subject -> fetcher.fetchFranchise(subject) }
}

/**
 * The fetch: complete, batched by frontier, and deliberately uncached here.
 *
 * Caching was tried and removed on re-read, for two compounding reasons: the
 * adapter built a fresh fetcher per call, so the cache never survived a single
 * load; and a cached answer would have frozen each entry's `mediaListEntry`
 * status and progress at first resolution, so marking a sequel complete in its
 * own page and coming back would still show the old standing. The repository
 * already coalesces and caches detail fetches (`knownDetail`), which is the
 * right layer for both jobs - this loader's only work is deciding which requests
 * a franchise is worth.
 *
 * The walk used to stop after four neighbour fetches, which silently dropped
 * the fifth season of a long franchise and any side material owned by the
 * seasons past the cap. It now follows every verified same-medium spine edge,
 * fetching each breadth-first frontier through `getMediaRelationGraph` in one
 * batched request per wave. The order page still waits for the whole walk before
 * showing entries, so the visible order is complete at first paint.
 *
 * A neighbour whose page fails to load contributes no edges and does not fail
 * the page. Cancellation is rethrown so a page the reader has left stops
 * spending requests, not report an error nobody will see.
 */
private class WatchOrderFetcher(
    private val repository: AniListRepository
) {
    suspend fun fetch(subject: MediaNode): Result<WatchOrderData> = try {
        val edges = expandSpine(subject)
        var unconfirmed = emptyList<MediaNode>()
        if (!edges.hasVerifiedSpine(subject)) {
            val search = searchCandidates(subject, edges)
            unconfirmed = search.unconfirmed
            if (search.verified.isNotEmpty()) {
                // A verified search candidate is a real page for an adjacent
                // season. Continue the same breadth-first walk through it so a
                // franchise AniList did not wire back from the subject still
                // arrives complete instead of stopping at the verified title.
                val knownOwners = edges.mapTo(mutableSetOf()) { it.owner.franchiseKeyOf() }
                knownOwners += subject.franchiseKeyOf()
                walkSpine(subject, edges, search.verified, knownOwners)
            }
        }
        // A candidate one fetch verified can also arrive inside another
        // candidate's edges; any node the verified graph now contains belongs
        // to the sequence alone, never to both lists at once.
        val sequenced = edges.mapTo(mutableSetOf()) { it.edge.node.franchiseKeyOf() } +
            subject.franchiseKeyOf()
        Result.success(
            WatchOrderData(
                subject = subject,
                graphEdges = edges,
                unconfirmed = unconfirmed.filter { it.franchiseKeyOf() !in sequenced }
            )
        )
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    /**
     * The complete spine walk: the subject's edges, then every reachable
     * verified season neighbour, breadth first.
     *
     * Only `PREQUEL` and `SEQUEL` neighbours are followed (plus the subject's
     * own `PARENT`, when the subject is a side story). `SIDE_STORY`, `SPIN_OFF`,
     * `ALTERNATIVE`, `SUMMARY` and the cross-medium `SOURCE`/`ADAPTATION` pair
     * are not traversal gateways: following them is how every incidental relation
     * node became another season. The side material attached to every fetched
     * season is already in that season's edges, with its real owner preserved.
     */
    private suspend fun expandSpine(subject: MediaNode): MutableList<WatchGraphEdge> {
        val subjectKey = subject.franchiseKeyOf()
        val edges = mutableListOf<WatchGraphEdge>().apply {
            subject.relations?.edges.orEmpty().forEach { edge ->
                this += WatchGraphEdge(subject, edge)
            }
        }
        walkSpine(
            subject = subject,
            edges = edges,
            seeds = listOf(subject),
            alreadyFetched = setOf(subjectKey)
        )
        return edges
    }

    /**
     * Fetches each breadth-first frontier in one batch, then queues the next.
     *
     * [alreadyFetched] holds every page whose edges are already in [edges] -
     * including the subject and any search-verified page - so the walk neither
     * refetches them nor loops forever on a cyclic relation graph.
     */
    private suspend fun walkSpine(
        subject: MediaNode,
        edges: MutableList<WatchGraphEdge>,
        seeds: List<MediaNode>,
        alreadyFetched: Set<Pair<String, Int>>
    ) {
        val fetched = alreadyFetched.toMutableSet()
        val scheduled = alreadyFetched.toMutableSet()
        val queue = ArrayDeque<MediaNode>()
        seeds.forEach { owner ->
            enqueueSpine(subject, owner, edges, fetched, scheduled, queue)
        }

        while (queue.isNotEmpty()) {
            val frontier = mutableListOf<MediaNode>()
            while (queue.isNotEmpty()) {
                val neighbour = queue.removeFirst()
                val key = neighbour.franchiseKeyOf()
                if (key in fetched) continue
                fetched += key
                frontier += neighbour
            }
            if (frontier.isEmpty()) break
            val pages = fetchPages(frontier).associateBy { it.franchiseKeyOf() }
            frontier.forEach { neighbour ->
                val detail = pages[neighbour.franchiseKeyOf()] ?: return@forEach
                detail.relations?.edges.orEmpty().forEach { edge ->
                    edges += WatchGraphEdge(detail, edge)
                }
                enqueueSpine(subject, detail, edges, fetched, scheduled, queue)
            }
        }
    }

    /**
     * One frontier's pages from the batched relation query.
     *
     * The batch is one `Page.media(id_in:, type:)` request; if a repository does
     * not serve that endpoint (demo, previews, an older test double), every node
     * falls back to `getMediaDetail` so the walk still completes. A failure in
     * either path skips that node rather than failing the whole order.
     */
    private suspend fun fetchPages(nodes: List<MediaNode>): List<MediaNode> {
        if (nodes.isEmpty()) return emptyList()
        val type = if (nodes.first().isManga) "MANGA" else "ANIME"
        val ids = nodes.map { it.id }.distinct()
        val batched = try {
            repository.getMediaRelationGraph(type, ids)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            null
        }
        if (batched != null && batched.isSuccess) {
            val byId = batched.getOrNull().orEmpty().associateBy { it.id }
            return nodes.mapNotNull { byId[it.id] }
        }
        return nodes.mapNotNull { node ->
            repository.getMediaDetail(node.id, node.type).getOrNull()
        }
    }

    /**
     * Queues the next season-spine neighbours [owner] declares.
     *
     * `PARENT` is followed only from the subject itself. A parent discovered on
     * a fetched season is that season's parent, not this sequence's head, and
     * promoting it would put an unrelated work at the front of the order.
     */
    private fun enqueueSpine(
        subject: MediaNode,
        owner: MediaNode,
        edges: List<WatchGraphEdge>,
        fetched: Set<Pair<String, Int>>,
        scheduled: MutableSet<Pair<String, Int>>,
        queue: ArrayDeque<MediaNode>
    ) {
        val ownerKey = owner.franchiseKeyOf()
        val subjectKey = subject.franchiseKeyOf()
        edges.asSequence()
            .filter { (edgeOwner, _) -> edgeOwner.franchiseKeyOf() == ownerKey }
            .map { it.edge }
            .filter { edge ->
                val node = edge.node
                val nodeKey = node.franchiseKeyOf()
                val kind = edge.relationType?.uppercase(Locale.ROOT)
                val spine = kind == "PREQUEL" || kind == "SEQUEL" ||
                    (kind == "PARENT" && ownerKey == subjectKey)
                spine &&
                    nodeKey != subjectKey &&
                    nodeKey !in fetched &&
                    nodeKey !in scheduled &&
                    node.isManga == subject.isManga
            }
            .sortedWith(
                compareBy(
                    { it.node.startDate?.year ?: Int.MAX_VALUE },
                    { it.node.id }
                )
            )
            .forEach { edge ->
                val key = edge.node.franchiseKeyOf()
                scheduled += key
                queue.addLast(edge.node)
            }
    }

    /**
     * The card's walk: the same complete spine expansion as the order.
     *
     * The card used to follow almost every direct relation except `CHARACTER`,
     * which made an adaptation, spin-off or side story a gateway into another
     * page's relations. That is how a side story of season one appeared on
     * season three's card with no indication it belonged to season one. The
     * card now pays for the spine only; the side material attached to those
     * seasons is already in their edges, with its real owner preserved.
     */
    suspend fun fetchFranchise(subject: MediaNode): Result<List<WatchGraphEdge>> = try {
        Result.success(expandSpine(subject))
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }

    private data class CandidateSearch(
        val unconfirmed: List<MediaNode>,
        val verified: List<MediaNode>
    )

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
    ): CandidateSearch {
        val query = subject.titleAliases().firstOrNull()
            ?: return CandidateSearch(emptyList(), emptyList())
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

        val pages = fetchPages(shortlist).associateBy { it.id }
        val unconfirmed = mutableListOf<MediaNode>()
        val verified = mutableListOf<MediaNode>()
        for (candidate in shortlist) {
            val detail = pages[candidate.id]
            if (detail != null && detail.hasVerifiedSpineLinkTo(subject)) {
                detail.relations?.edges.orEmpty().forEach { edge ->
                    edges += WatchGraphEdge(detail, edge)
                }
                verified += detail
            } else {
                unconfirmed += candidate
            }
        }
        return CandidateSearch(unconfirmed, verified)
    }

    /** Whether any direct edge already proves a spine through the subject. */
    private fun List<WatchGraphEdge>.hasVerifiedSpine(subject: MediaNode): Boolean =
        any { (owner, edge) ->
            owner.franchiseKeyOf() == subject.franchiseKeyOf() && edge.isSpineOf(subject)
        }

    /** Namespace + id, with the app's one reading of a null type (anime). */
    private fun MediaNode.franchiseKeyOf(): Pair<String, Int> =
        (if (isManga) "MANGA" else "ANIME") to id

    private fun MediaRelationEdge.isSpineOf(
        subject: MediaNode
    ): Boolean {
        if (node.franchiseKeyOf() == subject.franchiseKeyOf()) return false
        val sameMedium = node.isManga == subject.isManga
        val kind = relationType?.uppercase(Locale.ROOT)
        return sameMedium && (kind == "PREQUEL" || kind == "SEQUEL" || kind == "PARENT")
    }

    private companion object {
        /**
         * Verified search candidates fetched when the subject has no spine edge.
         * Kept small because this is the fallback for a franchise page that is
         * not wired at all, not the main walk.
         */
        const val MAX_CANDIDATE_FETCHES = 3
        const val MIN_CANDIDATE_SIMILARITY = 0.5f
    }
}
