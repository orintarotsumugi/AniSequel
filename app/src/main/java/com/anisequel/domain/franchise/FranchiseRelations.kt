package com.anisequel.domain.franchise

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.isManga
import com.anisequel.data.model.isMusicVideo
import java.util.Locale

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
 */
enum class FranchiseCategory(val label: String) {
    PREQUEL("Prequels"),
    SEQUEL("Sequels"),
    SIDE_STORY("Side stories"),
    SPIN_OFF("Spin-offs"),
    ALTERNATIVE("Alternative versions"),
    ADAPTATION("Adaptations & source"),
    OTHER("Other")
}

/** The category one AniList relation type belongs to. */
fun franchiseCategoryOf(relationType: String?): FranchiseCategory =
    when (relationType?.uppercase(Locale.ROOT)) {
        "PREQUEL" -> FranchiseCategory.PREQUEL
        "SEQUEL" -> FranchiseCategory.SEQUEL
        "SIDE_STORY" -> FranchiseCategory.SIDE_STORY
        "SPIN_OFF" -> FranchiseCategory.SPIN_OFF
        "ALTERNATIVE" -> FranchiseCategory.ALTERNATIVE
        // Both directions of the same-medium-change edge: the adaptation and the
        // work it was adapted from are one group on the card, and the pill on
        // each card still says which way round it is.
        "ADAPTATION", "SOURCE" -> FranchiseCategory.ADAPTATION
        else -> FranchiseCategory.OTHER
    }

/** One non-empty category of the franchise card, edges already in reading order. */
data class FranchiseGroup(
    val category: FranchiseCategory,
    val edges: List<MediaRelationEdge>
)

/**
 * Whether [edge] is a franchise relation worth showing at all.
 *
 * The same admissions [com.anisequel.data.model.relatedMedia] makes - the
 * subject's own medium plus its adaptation pair, a CHARACTER edge only when a
 * end is a music video, never the subject itself - stated once here because
 * the watch order admits and excludes by the same rule and two copies of it
 * are how a manga ends up in an anime's viewing sequence. Shared by the card
 * and the ordering builder below.
 */
internal fun MediaRelationEdge.isFranchiseEdgeFrom(subject: MediaNode): Boolean {
    val isCharacterEdge = relationType.equals("CHARACTER", ignoreCase = true)
    val musicVideoConnection = node.isMusicVideo || subject.isMusicVideo
    val ownType = if (subject.isManga) "MANGA" else "ANIME"
    val adaptation = relationType.equals("ADAPTATION", ignoreCase = true) ||
        relationType.equals("SOURCE", ignoreCase = true)
    return node.id != subject.id &&
        (!isCharacterEdge || musicVideoConnection) &&
        (node.type.equals(ownType, ignoreCase = true) || node.type.isNullOrBlank() ||
            adaptation)
}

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
 * The subject's verified relations, grouped for the franchise card.
 *
 * Deduped by namespace and id (the same title can arrive through two arcs, and
 * an anime and its manga adaptation can share a number) and ordered within each
 * group by release. Categories with nothing in them produce no group - an empty
 * "Spin-offs" heading is a promise the card then has to apologize for.
 *
 * ## [related] is what makes the card the whole franchise
 *
 * The subject's own edges are only one page's opinion, and AniList files side
 * material against the season it belongs to: a special of season one is not an
 * edge of season three, so season three's card never showed it. [related] carries
 * the bounded expansion the info page loads beside the subject - each neighbour's
 * own edges - and those are merged in here. The subject's edges are read first,
 * so a title reachable by both keeps the subject's own category and label.
 *
 * There is deliberately no per-category cap: a card that silently dropped the
 * thirteenth side story was the "does not get all of them" report. The chip rail
 * now shows one category at a time, so a long category is a sideways scroll
 * rather than a card that grows without end.
 */
fun franchiseGroups(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<FranchiseGroup> {
    val subjectKey = subject.franchiseKey()
    val subjectEdges = subject.relations?.edges.orEmpty().map { subject to it }
    val neighbourEdges = related
        .filter { it.owner.franchiseKey() != subjectKey }
        .map { it.owner to it.edge }
    val edges = (subjectEdges + neighbourEdges)
        .filter { (owner, edge) ->
            edge.isFranchiseEdgeFrom(owner) && edge.node.franchiseKey() != subjectKey
        }
        .distinctBy { (_, edge) -> edge.node.franchiseKey() }
        .map { (_, edge) -> edge }
    return FranchiseCategory.entries.mapNotNull { category ->
        val inCategory = edges
            .filter { franchiseCategoryOf(it.relationType) == category }
            .sortedWith(compareBy<MediaRelationEdge>({ it.node.releaseKey() }, { it.node.id }))
        inCategory.takeIf { it.isNotEmpty() }?.let { FranchiseGroup(category, it) }
    }
}

/**
 * The prequel/sequel spine, oldest first, as the Seasons card draws it.
 *
 * Seasons are separated from the rest of the franchise on the page: a reader
 * deciding "what comes next" is asking a different question from "what else
 * belongs to this title", and the old single row mixed a sequel between two
 * adaptations. Release order is the order a spine is watched in, and it is the
 * only order a card can print without repeating the watch order's judgement
 * about side stories.
 */
fun franchiseSeasons(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<MediaRelationEdge> = franchiseGroups(subject, related)
    .filter { it.category == FranchiseCategory.PREQUEL || it.category == FranchiseCategory.SEQUEL }
    .flatMap { it.edges }
    .sortedWith(compareBy<MediaRelationEdge>({ it.node.releaseKey() }, { it.node.id }))

/**
 * Everything that is not a season: the one Relations row's contents.
 *
 * The groups are flattened in category order, so the row reads side stories,
 * then spin-offs, then alternative versions, then adaptations, each tile still
 * carrying its own relation pill. One row rather than one row per category: the
 * page already separates the seasons, and a shelf per category is the stack
 * that pushed this card below the fold.
 */
fun franchiseSideRelations(
    subject: MediaNode,
    related: List<WatchGraphEdge> = emptyList()
): List<MediaRelationEdge> = franchiseGroups(subject, related)
    .filterNot { it.category == FranchiseCategory.PREQUEL || it.category == FranchiseCategory.SEQUEL }
    .flatMap { it.edges }
