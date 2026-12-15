package com.anisequel.domain.franchise

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.displayName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.isMusicVideo
import com.anisequel.data.model.typeLabel
import com.anisequel.data.model.typeLabelFor
import java.util.Locale

/**
 * AniList relationships, with their owner kept.
 *
 * ## The rule this file exists to enforce
 *
 * AniList returns a relation as an edge *owned by the media whose page carries
 * it*:
 *
 * ```
 * owner --relationType--> related
 * ```
 *
 * `Season 3 --SEQUEL--> Season 4` is a fact about Season 3. It is not a fact
 * about Season 2, and it must never be printed on Season 2's page as though
 * Season 2 owned it. The same applies to `SOURCE`, `ADAPTATION`, `SIDE_STORY`,
 * `SPIN_OFF`, `PARENT` and every other relation type: the original owner and
 * the original enum value are part of the fact.
 *
 * The card therefore never flattens "an edge I found somewhere in the
 * franchise" into "a relation of the title you opened". Every display record
 * carries its [FranchiseRelation.owner], and every indirect record carries a
 * provenance sentence naming that owner.
 *
 * ## What may be expanded
 *
 * The loader follows the verified same-medium spine (`PREQUEL`, `SEQUEL`, and
 * a side story's own `PARENT`) for a bounded number of requests. In a
 * title's own page, `SIDE_STORY` and `SPIN_OFF` are never traversal gateways:
 * they are material attached to a season, not another season. Cross-medium
 * `SOURCE`/`ADAPTATION` edges belong in the franchise list, never in an anime
 * viewing sequence or a manga reading one.
 */

/**
 * The franchise section's categories, from AniList's relation type alone.
 *
 * A format is never a category: a MOVIE or an OVA that AniList files as a
 * SEQUEL is a sequel the reader watches next, and one it files as a SIDE_STORY
 * is optional however it was released. Classifying by format - or by whether a
 * title's name sounds like a continuation - was how the old row put a recap
 * film in the spine. The enum AniList sent is the only source here, and a type
 * this build has not been taught lands in [OTHER] under its own spelled label
 * rather than being guessed into a story position.
 *
 * [PARENT] is kept separate from [OTHER] because it answers a different
 * question: it is the work a side story belongs to, and grouping it under
 * "Other" hid the one relation that tells a reader where a special sits.
 */
enum class FranchiseCategory(val label: String) {
    PREQUEL("Prequels"),
    SEQUEL("Sequels"),
    PARENT("Parent works"),
    SIDE_STORY("Side stories"),
    SPIN_OFF("Spin-offs"),
    ALTERNATIVE("Alternative versions"),
    ADAPTATION("Adaptations & source"),
    OTHER("Other")
}

/** The category one AniList relation type belongs to. */
fun franchiseCategoryOf(relationType: String?): FranchiseCategory =
    when (normalizedRelation(relationType)) {
        "PREQUEL" -> FranchiseCategory.PREQUEL
        "SEQUEL" -> FranchiseCategory.SEQUEL
        "PARENT" -> FranchiseCategory.PARENT
        "SIDE_STORY" -> FranchiseCategory.SIDE_STORY
        "SPIN_OFF" -> FranchiseCategory.SPIN_OFF
        "ALTERNATIVE" -> FranchiseCategory.ALTERNATIVE
        // Both directions of the same-medium-change edge: the adaptation and the
        // work it was adapted from are one group on the card, and the pill on
        // each card still says which way round it is.
        "ADAPTATION", "SOURCE" -> FranchiseCategory.ADAPTATION
        else -> FranchiseCategory.OTHER
    }

/**
 * One display relation: AniList's edge, its owner, and any other owner that
 * independently declared the same relation to the same title.
 *
 * [otherPaths] is not decoration. The same side story can be attached to two
 * seasons, and the same source manga can be the source of every season in a
 * franchise. Collapsing by destination alone lost which season owned which
 * edge; keeping the paths lets the card show the primary relation while still
 * retaining the rest of the evidence.
 */
data class FranchiseRelation(
    val owner: MediaNode,
    val edge: MediaRelationEdge,
    val otherPaths: List<WatchGraphEdge> = emptyList()
) {
    val node: MediaNode get() = edge.node
    val relationType: String? get() = edge.relationType
    val category: FranchiseCategory get() = franchiseCategoryOf(edge.relationType)

    fun isDirectFrom(subject: MediaNode): Boolean =
        owner.franchiseKey() == subject.franchiseKey()

    /** AniList's own word, read from the side that actually owns the edge. */
    fun labelFor(subject: MediaNode): String =
        if (isDirectFrom(subject)) edge.typeLabelFor(subject) else edge.typeLabel

    /** Why this relation is here, when it was not owned by [subject]. */
    fun provenanceLabel(subject: MediaNode): String? =
        if (isDirectFrom(subject)) null else edge.provenanceLabel(owner, subject)

    /** Distinct additional owners that also declared a path to [node]. */
    val otherOwners: List<MediaNode>
        get() = otherPaths.map { it.owner }
            .distinctBy { it.franchiseKey() }
            .filter { it.franchiseKey() != owner.franchiseKey() }
}

/** One non-empty category of the franchise card, edges already in reading order. */
data class FranchiseGroup(
    val category: FranchiseCategory,
    val relations: List<FranchiseRelation>
) {
    /** The raw edges, for callers that only need AniList's relation value. */
    val edges: List<MediaRelationEdge> get() = relations.map { it.edge }
}

/**
 * Whether [edge] may be shown for [owner]'s side of the franchise.
 *
 * The same admissions [com.anisequel.data.model.relatedMedia] makes - the
 * owner's own medium plus its adaptation pair, a CHARACTER edge only when an
 * end is a music video, never the owner itself - stated once here because the
 * watch order admits and excludes by the same rule and two copies of it are how
 * a manga ends up in an anime's viewing sequence.
 *
 * Identity is namespace + id, not the bare id: an anime and a manga may share a
 * number, and treating the pair as the same title silently dropped the
 * adaptation. A node whose type is null is read as anime, matching [isManga]
 * and [com.anisequel.data.model.namespaceKey].
 */
internal fun MediaRelationEdge.isFranchiseEdgeFrom(owner: MediaNode): Boolean {
    val isCharacterEdge = relationType.equals("CHARACTER", ignoreCase = true)
    val musicVideoConnection = node.isMusicVideo || owner.isMusicVideo
    val ownType = if (owner.isManga) "MANGA" else "ANIME"
    val adaptation = relationType.equals("ADAPTATION", ignoreCase = true) ||
        relationType.equals("SOURCE", ignoreCase = true)
    return node.franchiseKey() != owner.franchiseKey() &&
        (!isCharacterEdge || musicVideoConnection) &&
        (node.type.equals(ownType, ignoreCase = true) || node.type.isNullOrBlank() ||
            adaptation)
}

/** Whether this edge is part of the same-medium story spine. */
internal fun MediaRelationEdge.isSpineRelationFrom(owner: MediaNode): Boolean =
    node.franchiseMedium() == owner.franchiseMedium() &&
        normalizedRelation(relationType) in SPINE_RELATIONS

private val SPINE_RELATIONS = setOf("PREQUEL", "SEQUEL", "PARENT")

/**
 * Namespace + id: the only identity AniList ids are unique inside.
 *
 * The namespace is the node's medium as [isManga] reads it, not the raw
 * `type` string: a node whose type is null (a search result, a fixture)
 * counts as anime everywhere else in the app (`namespaceKey` does the same),
 * and keying it under an empty namespace split one title arriving typed and
 * untyped - once from the subject's edges, once from a fetched neighbour -
 * into two entries with the same name in one sequence.
 */
internal fun MediaNode.franchiseKey(): Pair<String, Int> =
    (if (isManga) "MANGA" else "ANIME") to id

/** The medium a node belongs to for sequencing: manga or anime, never null. */
internal fun MediaNode.franchiseMedium(): String =
    if (isManga) "MANGA" else "ANIME"

/**
 * A start date packed into one ascending number, or [Int.MAX_VALUE] when unknown.
 *
 * Nulls sort last rather than first - an undated entry opening a category reads
 * as a glitch, and a known year with no month counts as the start of that year.
 * The same packing the relation row has always used, kept beside the grouping
 * that now also needs it for release order.
 */
internal fun MediaNode.releaseKey(): Int {
    val year = startDate?.year ?: return Int.MAX_VALUE
    return year * 10_000 + (startDate.month ?: 0) * 100 + (startDate.day ?: 0)
}

/**
 * How the card chooses between several paths to one title.
 *
 * The order is a rule, not an accident of AniList's response order:
 *
 * 1. an edge the subject itself owns;
 * 2. a verified same-medium spine edge discovered through a season on that
 *    spine;
 * 3. any other franchise-wide relation;
 * 4. an indirect relation that is supplementary by nature.
 *
 * Only after those does release date and id decide - deterministic even when
 * the API returns two edges in the opposite order on the next request.
 */
internal fun relationPathOrder(subject: MediaNode): Comparator<WatchGraphEdge> {
    val subjectKey = subject.franchiseKey()
    return compareBy<WatchGraphEdge>(
        { if (it.owner.franchiseKey() == subjectKey) 0 else 1 },
        { if (it.edge.isSpineRelationFrom(it.owner)) 0 else 1 },
        { it.owner.releaseKey() },
        { it.owner.id },
        { normalizedRelation(it.edge.relationType) },
        { it.edge.node.id }
    )
}

/**
 * The subject's verified relations, grouped for the franchise card.
 *
 * Direct edges are read first. [related] carries the bounded expansion the info
 * page loads beside the subject, and each of those edges is still owned by the
 * media whose page AniList put it on. A title reachable by both keeps the
 * subject's own edge and its direct label; the other path is retained in
 * [FranchiseRelation.otherPaths] rather than being thrown away.
 *
 * Categories with nothing in them produce no group - an empty "Spin-offs"
 * heading is a promise the card then has to apologize for.
 */
fun franchiseGroups(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<FranchiseGroup> {
    val subjectKey = subject.franchiseKey()
    val candidates = buildList {
        subject.relations?.edges.orEmpty().forEach { add(WatchGraphEdge(subject, it)) }
        related.forEach { path ->
            if (path.owner.franchiseKey() != subjectKey) add(path)
        }
    }
    val valid = candidates
        .filter { (owner, edge) ->
            edge.isFranchiseEdgeFrom(owner) &&
                edge.node.franchiseKey() != subjectKey &&
                owner.franchiseKey() != edge.node.franchiseKey()
        }
        .distinctBy { (owner, edge) ->
            Triple(
                owner.franchiseKey(),
                edge.node.franchiseKey(),
                normalizedRelation(edge.relationType)
            )
        }

    // One card per (relation type, destination). The owner paths behind it are
    // kept, so a direct edge wins without deleting the indirect evidence.
    val display = valid
        .groupBy { (_, edge) ->
            normalizedRelation(edge.relationType) to edge.node.franchiseKey()
        }
        .map { (_, paths) ->
            val primary = paths.minWith(relationPathOrder(subject))
            FranchiseRelation(
                owner = primary.owner,
                edge = primary.edge,
                otherPaths = paths.filterNot { it === primary }
            )
        }

    return FranchiseCategory.entries.mapNotNull { category ->
        val inCategory = display
            .filter { it.category == category }
            .sortedWith(
                compareBy(
                    { it.node.releaseKey() },
                    { it.node.id },
                    { normalizedRelation(it.relationType) }
                )
            )
        inCategory.takeIf { it.isNotEmpty() }?.let { FranchiseGroup(category, it) }
    }
}

/**
 * The subject's immediate previous and next seasons, verified from AniList's
 * direct edges.
 *
 * This is deliberately not the franchise's whole sequence. A fourth season
 * reachable through a third is context for the watch-order page, not the
 * second season's immediate sequel; showing the whole spine here was the
 * reported "every descendant is Up next" bug. A candidate must be joined to
 * the subject by one direct spine edge:
 *
 *  - the subject's own `PREQUEL` (previous) or `SEQUEL` (next) edge;
 *  - a fetched neighbour's edge that names the subject: `X --SEQUEL--> subject`
 *    makes X previous, `X --PREQUEL--> subject` makes X next.
 *
 * `PARENT` is not a season position. It names the work a special belongs to,
 * not an entry that airs directly before it, so a side story keeps its parent
 * in the franchise relationships row.
 *
 * ## More than one candidate, and the two-row ceiling
 *
 * AniList can attach several works directly in one direction (a TV sequel, a
 * film, a split cour, or a season page that lists every later season). The
 * verified spine constraints first decide: a candidate that another candidate
 * must air *after* is not the nearer one. When the constraints do not separate
 * them - parallel sequels, or a cycle - [ambiguous] says so rather than release
 * dates or AniList's response order quietly choosing.
 *
 * The card still shows at most two rows, because a title with a long tail was
 * turning the Seasons card into a second watch-order list. One previous season
 * is kept when either side exists, so the visible pair is a prequel and a
 * sequel when both exist, two sequels when there is no previous season, or two
 * prequels when there is no next season. Any further direct candidates stay in
 * the franchise relationships row (they are not in the immediate keys), which
 * is where the extended sequence already lives; [hiddenCount] tells the card
 * that its ambiguity note needs to mention the rest.
 */
data class ImmediateSeasons(
    val previous: List<WatchEntry> = emptyList(),
    val next: List<WatchEntry> = emptyList(),
    val ambiguous: Boolean = false,
    val hiddenCount: Int = 0
) {
    val hasAny: Boolean get() = previous.isNotEmpty() || next.isNotEmpty()
}

/** The card's two-row ceiling: at most one season on each side, or two on one side. */
private const val MAX_IMMEDIATE_SEASONS = 2

/** One direct adjacency before the ambiguity pass. */
private data class SeasonCandidate(
    val node: MediaNode,
    /** The AniList edge that established the adjacency. */
    val evidence: WatchGraphEdge,
    /** True when the subject's own page declared the edge. */
    val declaredBySubject: Boolean,
    /** The relation read from the subject's side: PREQUEL or SEQUEL. */
    val relationForSubject: String
)

fun immediateSeasons(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): ImmediateSeasons {
    val subjectKey = subject.franchiseKey()
    val graph = orderedGraphEdges(subject, related)
    val previousCandidates = mutableListOf<SeasonCandidate>()
    val nextCandidates = mutableListOf<SeasonCandidate>()

    for ((owner, edge) in graph) {
        if (!edge.isFranchiseEdgeFrom(owner)) continue
        if (edge.node.franchiseMedium() != subject.franchiseMedium()) continue
        val ownerKey = owner.franchiseKey()
        val nodeKey = edge.node.franchiseKey()
        val kind = normalizedRelation(edge.relationType)
        when {
            ownerKey == subjectKey && nodeKey != subjectKey -> when (kind) {
                "PREQUEL" -> previousCandidates += SeasonCandidate(
                    node = edge.node,
                    evidence = WatchGraphEdge(owner, edge),
                    declaredBySubject = true,
                    relationForSubject = "PREQUEL"
                )
                "SEQUEL" -> nextCandidates += SeasonCandidate(
                    node = edge.node,
                    evidence = WatchGraphEdge(owner, edge),
                    declaredBySubject = true,
                    relationForSubject = "SEQUEL"
                )
            }
            nodeKey == subjectKey && ownerKey != subjectKey &&
                owner.franchiseMedium() == subject.franchiseMedium() -> when (kind) {
                // The neighbour's own page says subject is its sequel, so the
                // neighbour is the previous season from the subject's side.
                "SEQUEL" -> previousCandidates += SeasonCandidate(
                    node = owner,
                    evidence = WatchGraphEdge(owner, edge),
                    declaredBySubject = false,
                    relationForSubject = "PREQUEL"
                )
                "PREQUEL" -> nextCandidates += SeasonCandidate(
                    node = owner,
                    evidence = WatchGraphEdge(owner, edge),
                    declaredBySubject = false,
                    relationForSubject = "SEQUEL"
                )
            }
        }
    }

    // One row per destination. When both pages declare the same adjacency the
    // subject's own edge wins the label; the neighbour's is the same fact.
    val previous = previousCandidates
        .sortedByDescending { it.declaredBySubject }
        .distinctBy { it.node.franchiseKey() }
    val next = nextCandidates
        .sortedByDescending { it.declaredBySubject }
        .distinctBy { it.node.franchiseKey() }

    val resolvedPrevious = resolveImmediate(previous, subject, graph, nearestIsLatest = true)
    val resolvedNext = resolveImmediate(next, subject, graph, nearestIsLatest = false)
    val balanced = resolvedPrevious.first.isNotEmpty() && resolvedNext.first.isNotEmpty()
    // Previous candidates are sorted oldest first by resolveImmediate; the latest
    // entries are the ones nearest the subject. Next candidates are sorted earliest
    // first, so the first entries are nearest. This is only the tie-break after the
    // verified spine constraints have run, never a replacement for them.
    val shownPrevious = if (balanced) {
        resolvedPrevious.first.takeLast(1)
    } else {
        resolvedPrevious.first.takeLast(MAX_IMMEDIATE_SEASONS)
    }
    val shownNext = if (balanced) {
        resolvedNext.first.take(1)
    } else {
        resolvedNext.first.take(MAX_IMMEDIATE_SEASONS)
    }
    return ImmediateSeasons(
        previous = shownPrevious.map { it.toEntry(subject) },
        next = shownNext.map { it.toEntry(subject) },
        ambiguous = resolvedPrevious.second || resolvedNext.second,
        hiddenCount = (resolvedPrevious.first.size - shownPrevious.size) +
            (resolvedNext.first.size - shownNext.size)
    )
}

/**
 * Keeps the candidates that are not verifiably further from the subject.
 *
 * `after` is the spine's directed constraint graph: `after[A]` holds the works
 * that air after A. Whether "airing later" means "further away" depends on the
 * direction being resolved, which is the trap this function exists to hold:
 *
 *  - A **successor** is further from the subject the later it airs, so a
 *    candidate another candidate airs after is dropped.
 *  - A **predecessor** is further from the subject the *earlier* it airs, so a
 *    candidate that airs before another candidate is dropped. Applying the
 *    successor rule here instead keeps the eldest work - the grandparent a page
 *    listed directly - and drops the actual previous season.
 *
 * Two candidates that cannot reach each other (parallel sequels) both stay, and
 * the caller reports the ambiguity. A cycle makes each member reachable from the
 * other, so neither dominates and both stay honest.
 */
private fun resolveImmediate(
    candidates: List<SeasonCandidate>,
    subject: MediaNode,
    graph: List<WatchGraphEdge>,
    nearestIsLatest: Boolean
): Pair<List<SeasonCandidate>, Boolean> {
    if (candidates.size <= 1) return candidates to false
    val after = spineSuccessors(subject, graph)
    val remaining = candidates.filter { candidate ->
        val key = candidate.node.franchiseKey()
        candidates.none { other ->
            val otherKey = other.node.franchiseKey()
            if (otherKey == key) return@none false
            // true when `further` is verifiably on the far side of `nearer`.
            val furtherIsAfter = reaches(after, otherKey, key) &&
                !reaches(after, key, otherKey)
            val furtherIsBefore = reaches(after, key, otherKey) &&
                !reaches(after, otherKey, key)
            if (nearestIsLatest) furtherIsBefore else furtherIsAfter
        }
    }
    val resolved = remaining.ifEmpty { candidates }
    return resolved.sortedWith(
        compareBy({ it.node.releaseKey() }, { it.node.id })
    ) to (resolved.size != 1)
}

/** Directed spine edges, matching [buildWatchOrder]'s ordering rules. */
private fun spineSuccessors(
    subject: MediaNode,
    graph: List<WatchGraphEdge>
): Map<Pair<String, Int>, Set<Pair<String, Int>>> {
    val subjectKey = subject.franchiseKey()
    val after = mutableMapOf<Pair<String, Int>, MutableSet<Pair<String, Int>>>()
    for ((owner, edge) in graph) {
        if (!edge.isFranchiseEdgeFrom(owner)) continue
        if (edge.node.franchiseMedium() != subject.franchiseMedium()) continue
        val ownerKey = owner.franchiseKey()
        val nodeKey = edge.node.franchiseKey()
        when (normalizedRelation(edge.relationType)) {
            "PREQUEL" -> after.getOrPut(nodeKey) { mutableSetOf() } += ownerKey
            "SEQUEL" -> after.getOrPut(ownerKey) { mutableSetOf() } += nodeKey
            "PARENT" -> if (ownerKey == subjectKey) {
                after.getOrPut(nodeKey) { mutableSetOf() } += ownerKey
            }
        }
    }
    return after
}

private fun reaches(
    after: Map<Pair<String, Int>, Set<Pair<String, Int>>>,
    from: Pair<String, Int>,
    to: Pair<String, Int>
): Boolean {
    if (from == to) return true
    val seen = mutableSetOf(from)
    val stack = ArrayDeque<Pair<String, Int>>()
    stack.addLast(from)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        for (next in after[current].orEmpty()) {
            if (next == to) return true
            if (seen.add(next)) stack.addLast(next)
        }
    }
    return false
}

/**
 * The tile for one immediate neighbour, carrying the relation from the side the
 * reader is on. A neighbour that declared the edge itself is described with its
 * own sentence rather than being passed off as the subject's direct edge.
 */
private fun SeasonCandidate.toEntry(subject: MediaNode): WatchEntry {
    val category = if (relationForSubject == "PREQUEL") {
        FranchiseCategory.PREQUEL
    } else {
        FranchiseCategory.SEQUEL
    }
    val provenance = if (declaredBySubject) {
        null
    } else {
        val ownerName = evidence.owner.displayName
        val ownerWord = normalizedRelation(evidence.edge.relationType)
            .lowercase(Locale.ROOT)
        "$ownerName lists this title as its $ownerWord"
    }
    return WatchEntry(
        node = node,
        relationToSubject = category,
        relationLabel = if (relationForSubject == "PREQUEL") "Prequel" else "Sequel",
        relationType = evidence.edge.relationType,
        relationOwner = if (declaredBySubject) null else evidence.owner,
        relationProvenance = provenance,
        isSubject = false,
        certain = true
    )
}

/**
 * Everything that is not an immediate season neighbour: the one Relations row.
 *
 * The immediate previous and next seasons already have their own card; the
 * seasons beyond them stay here, with the owner that declared them, so the
 * extended franchise is still reachable without pretending it is the next
 * thing to watch. A different fact about an immediate season (a `SUMMARY`, say)
 * is kept. Each tile still carries the original AniList relation and its owner,
 * so an adaptation owned by Season 3 is never described as Season 2's.
 */
fun franchiseSideRelations(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<FranchiseRelation> {
    val immediateKeys = immediateSeasons(subject, related)
        .let { it.previous + it.next }
        .mapTo(mutableSetOf()) { it.node.franchiseKey() }
    return franchiseGroups(subject, related)
        .flatMap { it.relations }
        .filterNot { relation ->
            relation.node.franchiseKey() in immediateKeys &&
                relation.category in SPINE_CATEGORIES
        }
}

private val SPINE_CATEGORIES = setOf(
    FranchiseCategory.PREQUEL,
    FranchiseCategory.SEQUEL,
    FranchiseCategory.PARENT
)

/** The subject's own edges plus one bounded expansion, deduped by path. */
internal fun orderedGraphEdges(
    subject: MediaNode,
    related: List<WatchGraphEdge>
): List<WatchGraphEdge> {
    val subjectKey = subject.franchiseKey()
    return buildList {
        subject.relations?.edges.orEmpty().forEach { add(WatchGraphEdge(subject, it)) }
        related.forEach { path ->
            if (path.owner.franchiseKey() != subjectKey) add(path)
        }
    }.distinctBy { (owner, edge) ->
        Triple(
            owner.franchiseKey(),
            edge.node.franchiseKey(),
            normalizedRelation(edge.relationType)
        )
    }
}

/**
 * Why an indirect relation is on the page, in the owner's own terms.
 *
 * The sentence names the media page AniList attached the edge to, because
 * `Season 4` discovered while reading `Season 2` is not `Season 2`'s sequel -
 * it is `Season 3`'s. `null` means the subject owns the edge and the relation
 * pill is already the whole story.
 */
fun MediaRelationEdge.provenanceLabel(owner: MediaNode, subject: MediaNode): String? {
    if (owner.franchiseKey() == subject.franchiseKey()) return null
    val ownerName = owner.displayName
    return when (normalizedRelation(relationType)) {
        "PREQUEL" -> "Prequel to $ownerName"
        "SEQUEL" -> "Sequel to $ownerName"
        "PARENT" -> "Parent work of $ownerName"
        "SIDE_STORY" -> "Side story of $ownerName"
        "SPIN_OFF" -> "Spin-off of $ownerName"
        "ALTERNATIVE" -> "Alternative to $ownerName"
        "ADAPTATION" -> "Adaptation of $ownerName"
        "SOURCE" -> "Source material for $ownerName"
        "SUMMARY" -> "Summary of $ownerName"
        "COMPILATION" -> "Compilation of $ownerName"
        "CONTAINS" -> "Included in $ownerName"
        "CHARACTER" -> "Shares characters with $ownerName"
        else -> "Related through $ownerName"
    }
}

/** AniList enum tokens are ASCII API values, never display text. */
internal fun normalizedRelation(relationType: String?): String =
    relationType?.uppercase(Locale.ROOT).orEmpty()
