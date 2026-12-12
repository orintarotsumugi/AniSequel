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
 * The verified season spine, oldest first, as the Seasons card draws it.
 *
 * This is the same builder the watch-order page uses, filtered to entries the
 * graph actually placed. The subject is included, so the card can say "you are
 * here"; only the first entry after it is ever "Up next". A descendant found
 * two links away keeps its owner's provenance instead of being promoted to the
 * subject's immediate sequel.
 */
fun franchiseSeasons(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<WatchEntry> = buildWatchOrder(
    subject = subject,
    graphEdges = orderedGraphEdges(subject, related),
    mode = WatchOrderMode.RECOMMENDED
).entries.filter { it.certain }

/**
 * Everything that is not the verified season spine: the one Relations row.
 *
 * A spine relation to a title already drawn in the Seasons card is removed;
 * a different fact about the same title (a `SUMMARY` of a season, say) is
 * kept. Each tile still carries the original AniList relation and its owner,
 * so an adaptation owned by Season 3 is never described as Season 2's.
 */
fun franchiseSideRelations(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<FranchiseRelation> {
    val spineKeys = franchiseSeasons(subject, related)
        .filterNot { it.isSubject }
        .mapTo(mutableSetOf()) { it.node.franchiseKey() }
    return franchiseGroups(subject, related)
        .flatMap { it.relations }
        .filterNot { relation ->
            relation.node.franchiseKey() in spineKeys &&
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
