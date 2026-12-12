package com.anisequel.domain.franchise

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaRelationEdge
import com.anisequel.data.model.displayName
import com.anisequel.data.model.englishName
import com.anisequel.data.model.isManga
import com.anisequel.data.model.nativeName
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.data.model.romajiName
import com.anisequel.data.model.typeLabelFor
import com.anisequel.domain.list.ListStatuses
import java.util.Locale

/** How the watch-order page sequences its entries. Recommended is the default. */
enum class WatchOrderMode(val label: String) {
    RECOMMENDED("Recommended order"),
    RELEASE("Release order")
}

/**
 * One verified edge and the title it was read from.
 *
 * The owner matters as much as the edge: a depth-two fetch learns "X is a
 * sequel to its prequel" from the prequel's own page, and the ordering
 * constraint that edge creates runs from that owner, not from the subject the
 * reader opened. Carrying the owner is what lets one builder consume the
 * subject's edges and a bounded number of fetched neighbours without pretending
 * either came from the other.
 */
data class WatchGraphEdge(
    val owner: MediaNode,
    val edge: MediaRelationEdge
)

/**
 * One entry in a viewing sequence.
 *
 * [certain] is false for entries AniList relates but does not place - side
 * stories and spin-offs, and anything left over when the verified constraints
 * cycle. The page says so beside the number ("position is not established")
 * rather than numbering them with the same confidence as the spine, because an
 * exact-looking position the data never established is a small lie told in the
 * reader's own list order.
 */
data class WatchEntry(
    val node: MediaNode,
    /** How this entry relates to the subject, when a direct edge says so. */
    val relationToSubject: FranchiseCategory?,
    /**
     * AniList's own words for that edge, from the subject's side ("Parent",
     * "Sequel"), when a direct edge says so.
     *
     * Carried beside the category because the category is a grouping, not a
     * label: a PARENT entry groups under Other on the card, and printing
     * "Other" beside its number in the sequence hid that it was the spine's
     * parent work. The page shows this first and the category only as the
     * grouping it was fetched under.
     */
    val relationLabel: String? = null,
    val isSubject: Boolean,
    val certain: Boolean
)

/** The sequence, with the reader's own progress over it. */
data class WatchOrder(
    val entries: List<WatchEntry>,
    /** Titles found by alias search but never verified - never in [entries]. */
    val unconfirmed: List<MediaNode> = emptyList()
) {
    val completedCount: Int get() = entries.count { isCompletedEntry(it.node) }
    val totalCount: Int get() = entries.size
    val fraction: Float
        get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
}

/**
 * Whether the viewer's entry for [node] counts as finished.
 *
 * The same reading `FindMissedSequelsUseCase` uses for its buckets - a COMPLETED
 * status, or progress that reached the announced total without a status ever
 * being set - because a watch order that disagreed with the missed-sequels page
 * about whether something was watched would be two answers to one question.
 * Stated here over the node alone, since relation nodes carry their own
 * `mediaListEntry` and no collection walk is involved.
 */
/**
 * The edit that marks [node] finished, for the watch order's swipe.
 *
 * Status COMPLETED plus progress at the announced total (episodes for anime,
 * chapters for manga - the unit its entry counts - matching
 * [isCompletedEntry]'s reading), so
 * the saved entry and the sequence's completed count agree by construction.
 * A title with no announced total saves the status alone - AniList accepts
 * COMPLETED with no progress, and inventing a count would be worse. Notes,
 * score and dates are left null: this caller edits none of them, so
 * `MediaEntryEdit`'s contract keeps the stored values untouched.
 */
fun watchCompletionEdit(node: MediaNode): com.anisequel.data.model.MediaEntryEdit {
    // A manga's progress counts chapters in `progress`, never volumes:
    // `progressVolumes` is a second field the entry carries and the editor
    // has no column for. Saving the chapter total there (147 chapters into
    // a volumes field that holds a dozen) was the swipe corrupting the
    // very count the page then read back - the same wrong total
    // `progressTotalUnits` exists to keep every reader on.
    return com.anisequel.data.model.MediaEntryEdit(
        mediaId = node.id,
        status = "COMPLETED",
        progress = node.progressTotalUnits
    )
}

fun isCompletedEntry(node: MediaNode): Boolean {
    val entry = node.mediaListEntry ?: return false
    if (ListStatuses.normalize(entry.status) == ListStatuses.COMPLETED) return true
    val progress = entry.progress ?: return false
    // Chapters, never volumes: a reader 30 chapters into a 3-volume series
    // has not finished it, and the old `chapters ?: volumes` total called
    // exactly that reader completed (30 >= 3) in the header count.
    val total = node.progressTotalUnits
    return total != null && progress >= total
}

/**
 * Whether this title's own page links it to [subject]'s franchise.
 *
 * The search fallback's verdict, stated as one pure check so it can be
 * tested without a repository: this node's relations must carry an edge to
 * the subject (same namespace) typed PREQUEL, SEQUEL or PARENT. Read from the
 * candidate's side, so a candidate AniList calls its subject's sequel
 * (candidate → PREQUEL edge to the subject) verifies exactly as does one it
 * calls the subject's prequel. Title resemblance is never consulted here -
 * it shortlisted the candidate for this fetch, and that is all it may do.
 */
fun MediaNode.hasVerifiedSpineLinkTo(subject: MediaNode): Boolean =
    relations?.edges?.any { edge ->
        val kind = edge.relationType?.uppercase(Locale.ROOT)
        edge.node.id == subject.id &&
            edge.node.franchiseMedium() == subject.franchiseMedium() &&
            (kind == "PREQUEL" || kind == "SEQUEL" || kind == "PARENT")
    } ?: false


/**
 * Builds the verified viewing sequence from the subject's edges plus any
 * bounded neighbours the loader fetched.
 *
 * Inclusion is by relationship, same-medium only: prequels, sequels and parents
 * form the spine; side stories and spin-offs follow it marked uncertain.
 * Alternative versions, summaries, compilations and cross-medium adaptations
 * are franchise relations, not viewing positions, so they stay on the franchise
 * card and out of the sequence - an alternative telling watched as a
 * continuation is the exact mistake the spine exists to prevent. A manga never
 * enters an anime's order (or the reverse) whatever the edge says; forcing it
 * into the sequence would print a reading list as a viewing one.
 */
fun buildWatchOrder(
    subject: MediaNode,
    graphEdges: List<WatchGraphEdge>,
    unconfirmed: List<MediaNode> = emptyList(),
    mode: WatchOrderMode = WatchOrderMode.RECOMMENDED
): WatchOrder {
    val nodes = linkedMapOf(subject.franchiseKey() to subject)
    val before = mutableMapOf<Pair<String, Int>, MutableSet<Pair<String, Int>>>()
    val spineKeys = mutableSetOf(subject.franchiseKey())
    val subjectCategory = mutableMapOf<Pair<String, Int>, FranchiseCategory>()
    val subjectLabel = mutableMapOf<Pair<String, Int>, String>()

    fun included(raw: String?): Boolean = when (raw?.uppercase(Locale.ROOT)) {
        "PREQUEL", "SEQUEL", "PARENT", "SIDE_STORY", "SPIN_OFF" -> true
        else -> false
    }
    fun comesFirst(raw: String?): Boolean = when (raw?.uppercase(Locale.ROOT)) {
        "PREQUEL", "PARENT" -> true
        else -> false
    }

    for ((owner, edge) in graphEdges) {
        if (!edge.isFranchiseEdgeFrom(subject)) continue
        if (!included(edge.relationType)) continue
        val node = edge.node
        // Cross-medium edges passed the pair check above for the card; the
        // sequence itself is one medium. Medium is read through `isManga` on
        // both sides - the app's one reading of a null type as anime - so an
        // untyped manga-shaped node can no more slip in here than it can
        // anywhere else, and a typed neighbour fetched at depth two deduplicates
        // against the untyped copy of itself from the subject's edges.
        if (node.franchiseMedium() != subject.franchiseMedium()) continue
        val key = node.franchiseKey()
        nodes.putIfAbsent(key, node)
        val ownerKey = owner.franchiseKey()
        if (comesFirst(edge.relationType)) {
            before.getOrPut(ownerKey) { mutableSetOf() } += key
        } else if (edge.relationType.equals("SEQUEL", ignoreCase = true)) {
            before.getOrPut(key) { mutableSetOf() } += ownerKey
        }
        if (edge.relationType.equals("PREQUEL", ignoreCase = true) ||
            edge.relationType.equals("SEQUEL", ignoreCase = true) ||
            edge.relationType.equals("PARENT", ignoreCase = true)
        ) {
            spineKeys += key
        }
        if (owner.franchiseKey() == subject.franchiseKey()) {
            subjectCategory.putIfAbsent(key, franchiseCategoryOf(edge.relationType))
            subjectLabel.putIfAbsent(key, edge.typeLabelFor(subject))
        }
    }

    val allKeys = nodes.keys
    val orderedKeys = when (mode) {
        WatchOrderMode.RECOMMENDED -> recommendedKeys(allKeys, before, nodes)
        WatchOrderMode.RELEASE -> allKeys.sortedWith(entryOrder(nodes))
    }
    val entries = orderedKeys.map { key ->
        WatchEntry(
            node = nodes.getValue(key),
            relationToSubject = subjectCategory[key],
            relationLabel = subjectLabel[key],
            isSubject = key == subject.franchiseKey(),
            // Spine or subject is certain; side material - and anything the
            // cycle breaker had to append - is numbered but flagged.
            certain = key in spineKeys
        )
    }
    return WatchOrder(entries = entries, unconfirmed = unconfirmed)
}

/**
 * Kahn's algorithm over the verified before-constraints, ready-set ties broken
 * by release, then title, then id - deterministic, and total.
 *
 * What is left when the ready set empties is a cycle (AniList edges can loop:
 * a remake filed as both sequel and prequel across two pages) or a node whose
 * only constraint points at a cycle. Those are appended in release order and
 * flagged uncertain by the caller, never dropped: silently losing a verified
 * entry to a loop would be worse than numbering it honestly.
 */
private fun recommendedKeys(
    keys: Set<Pair<String, Int>>,
    before: Map<Pair<String, Int>, MutableSet<Pair<String, Int>>>,
    nodes: Map<Pair<String, Int>, MediaNode>
): List<Pair<String, Int>> {
    val remaining = keys.toMutableSet()
    val placed = mutableSetOf<Pair<String, Int>>()
    val out = mutableListOf<Pair<String, Int>>()
    val keyed = entryOrder(nodes)
    while (remaining.isNotEmpty()) {
        val ready = remaining
            .filter { key -> (before[key] ?: emptySet()).all { it in placed || it !in keys } }
            .sortedWith(keyed)
        if (ready.isEmpty()) {
            out += remaining.sortedWith(keyed)
            break
        }
        val next = ready.first()
        out += next
        placed += next
        remaining -= next
    }
    return out
}

private fun entryOrder(
    nodes: Map<Pair<String, Int>, MediaNode>
): Comparator<Pair<String, Int>> = compareBy<Pair<String, Int>>(
    { nodes[it]?.releaseKey() ?: Int.MAX_VALUE },
    { nodes[it]?.displayName?.lowercase(Locale.ROOT).orEmpty() },
    { it.second }
)

/** Every spelling a title search may reasonably try, best first. */
fun MediaNode.titleAliases(): List<String> = buildList {
    romajiName?.let(::add)
    englishName?.let(::add)
    title?.userPreferred?.takeIf { it.isNotBlank() }?.let(::add)
    nativeName?.let(::add)
    displayName.takeIf { it.isNotBlank() }?.let(::add)
    synonyms.orEmpty().filterTo(this) { it.isNotBlank() }
}.distinctBy { it.lowercase(Locale.ROOT) }

/**
 * How alike two titles read, as a token overlap between 0 and 1.
 *
 * Word sets, punctuation and case stripped; articles dropped so "The Fenrir
 * Saga" and "Fenrir Saga" are the same name. This measures resemblance only -
 * it gates which search candidates are worth a verification fetch and which
 * unverified ones are worth showing as unconfirmed. Resemblance is never
 * promoted to a relationship anywhere in this file.
 */
fun titleSimilarity(a: String, b: String): Float {
    val first = titleTokens(a)
    val second = titleTokens(b)
    if (first.isEmpty() || second.isEmpty()) return 0f
    val shared = first.intersect(second).size
    val union = first.union(second).size
    return shared.toFloat() / union
}

private fun titleTokens(title: String): Set<String> =
    title.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .split(WHITESPACE)
        .filter { it.isNotBlank() && it !in ARTICLES }
        .toSet()

private val WHITESPACE = Regex("\\s+")
private val ARTICLES = setOf("the", "a", "an")

/** The strongest resemblance between [candidate] and any of the subject's spellings. */
fun candidateSimilarity(candidate: MediaNode, subject: MediaNode): Float {
    val subjectSpellings = subject.titleAliases()
    return candidate.titleAliases().maxOfOrNull { alias ->
        subjectSpellings.maxOfOrNull { titleSimilarity(alias, it) } ?: 0f
    } ?: 0f
}
