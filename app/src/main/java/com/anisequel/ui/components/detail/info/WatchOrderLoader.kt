package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.model.MediaNode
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
 * [graphEdges] is the verified graph - the subject's edges, one bounded level of
 * fetched neighbours, and any search candidate whose own page verified it - and
 * the page derives both orderings from it with the pure builder, so switching
 * Recommended/Release never reloads. [unconfirmed] travelled separately by
 * design: it is the half that must never be sequenced.
 */
data class WatchOrderData(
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
internal fun watchOrderLoader(repository: AniListRepository): WatchOrderLoader {
    val fetcher = WatchOrderFetcher(repository)
    return WatchOrderLoader { subject -> fetcher.fetch(subject) }
}

/**
 * The bounded expansion the info page's relationships card reads.
 *
 * Separate from [WatchOrderLoader] on purpose: the order page needs a verified
 * spine and sequences only anime-against-anime, while the card wants every
 * relation the franchise has - side stories included - and must not care whether
 * any of it forms a sequence. Sharing one interface meant the card inherited the
 * order's spine-only expansion, which is exactly why a season's card was missing
 * the side material AniList files against another season.
 *
 * Returns edges, not grouped categories: [com.anisequel.domain.franchise.franchiseGroups]
 * does the grouping, so the loader stays a network walk and the rule that decides
 * a category stays testable without a repository.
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
 * The fetch: bounded, sequential, and deliberately uncached here.
 *
 * Caching was tried and removed on re-read, for two compounding reasons: the
 * adapter built a fresh fetcher per call, so the cache never survived a single
 * load; and a cached answer would have frozen each entry's `mediaListEntry`
 * status and progress at first resolution, so marking a sequel complete in its
 * own page and coming back would still show the old standing. The repository
 * already coalesces and caches detail fetches (`knownDetail`), which is the
 * right layer for both jobs - this loader's only work is deciding which few
 * requests a franchise is worth.
 *
 * Depth is the budget, stated plainly: the subject's own edges (already paid
 * for by the detail query), then details for up to [MAX_DEPTH_TWO_FETCHES]
 * spine neighbours, then - only if no verified spine edge exists at all - one
 * search and up to [MAX_CANDIDATE_FETCHES] verification fetches. Every request
 * is sequential, so the page adds a bounded walk on top of the repository's own
 * coalescing rather than a fan-out against the rate limit. Cancellation is
 * never swallowed into a failure result: a page the reader has left must stop
 * spending requests, not report an error nobody will see.
 */
private class WatchOrderFetcher(
    private val repository: AniListRepository
) {
    suspend fun fetch(subject: MediaNode): Result<WatchOrderData> = try {
        val edges = mutableListOf<WatchGraphEdge>().apply {
            subject.relations?.edges.orEmpty().forEach { edge ->
                this += WatchGraphEdge(subject, edge)
            }
        }
        expandOneLevel(subject, edges)
        val unconfirmed = if (!edges.hasVerifiedSpine(subject)) {
            searchCandidates(subject, edges)
        } else {
            emptyList()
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
     * The card's walk: the subject's edges, then one page each for the franchise
     * neighbours it names.
     *
     * Every relation kind is followed except `CHARACTER` (a voice-credit edge,
     * not a work) and the subject itself. This is where the side stories of an
     * earlier season, the spin-off AniList attached to the original, and the
     * adaptation the subject only mentions in passing arrive on the current
     * season's card. Bounded exactly like the order's expansion, and sequential,
     * so the page adds a handful of requests rather than a fan-out; a neighbour
     * that fails to load contributes no edges instead of failing the card.
     */
    suspend fun fetchFranchise(subject: MediaNode): Result<List<WatchGraphEdge>> = try {
        val edges = mutableListOf<WatchGraphEdge>()
        subject.relations?.edges.orEmpty().forEach { edge ->
            edges += WatchGraphEdge(subject, edge)
        }
        val neighbours = subject.relations?.edges.orEmpty()
            .filter { edge ->
                edge.node.franchiseKeyOf() != subject.franchiseKeyOf() &&
                    !edge.relationType.equals("CHARACTER", ignoreCase = true)
            }
            .map { it.node }
            .distinctBy { it.franchiseKeyOf() }
            .take(MAX_FRANCHISE_EXPANSION_FETCHES)
        for (neighbour in neighbours) {
            val detail = repository.getMediaDetail(neighbour.id, neighbour.type)
                .getOrNull() ?: continue
            detail.relations?.edges.orEmpty().forEach { edge ->
                edges += WatchGraphEdge(detail, edge)
            }
        }
        Result.success(edges)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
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

    /** Namespace + id, with the app's one reading of a null type (anime). */
    private fun MediaNode.franchiseKeyOf(): Pair<String, Int> =
        (if (isManga) "MANGA" else "ANIME") to id

    private fun com.anisequel.data.model.MediaRelationEdge.isSpineOf(
        subject: MediaNode
    ): Boolean {
        if (node.id == subject.id) return false
        val sameMedium = node.isManga == subject.isManga
        val kind = relationType?.uppercase(Locale.ROOT)
        return sameMedium && (kind == "PREQUEL" || kind == "SEQUEL" || kind == "PARENT")
    }

    private companion object {
        const val MAX_DEPTH_TWO_FETCHES = 4
        /** One page per franchise neighbour the card follows; four is one budget. */
        const val MAX_FRANCHISE_EXPANSION_FETCHES = 4
        const val MAX_CANDIDATE_FETCHES = 3
        const val MIN_CANDIDATE_SIMILARITY = 0.5f
    }
}
