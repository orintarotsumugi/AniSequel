package com.anisequel.ui.screens.nextup

import com.anisequel.domain.discovery.DiscoveryAdapter
import com.anisequel.domain.discovery.DiscoveryAdapters
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterSpec
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.DiscoveryPickMode
import com.anisequel.domain.discovery.DiscoveryPickSource
import com.anisequel.domain.discovery.DiscoveryPickStatus
import com.anisequel.domain.discovery.FilterSuggestion
import com.anisequel.domain.discovery.NextUpDocument
import com.anisequel.domain.discovery.NextUpEntry
import com.anisequel.domain.discovery.matching
import kotlin.LazyThreadSafetyMode.NONE

/** The four surfaces of the feature. Kept as state so Back is a state change. */
enum class NextUpSection { HOME, DECK, PICKER, COLLECTIONS }

data class NextUpNotice(
    val message: String,
    val canUndo: Boolean = false,
    /**
     * The type the message belongs to.
     *
     * Undo acts on the selected type. A notice left over from the other tab used
     * to describe a manga decision while its Undo button reversed an anime one.
     */
    val mediaType: DiscoveryMediaType
)

/** One row of a collection, resolved against the live Planning pool. */
data class NextUpCollectionRow(
    val entry: NextUpEntry,
    val media: DiscoveryMedia?,
    val stillPlanning: Boolean,
    val queuePosition: Int? = null
)

data class NextUpTypeUi(
    val pool: List<DiscoveryMedia> = emptyList(),
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val document: NextUpDocument = NextUpDocument(),
    /**
     * The shuffled key order for the deck.
     *
     * Keys, not media, so a filter change does not reshuffle the stack and a
     * decision does not need to rebuild it. The cards that remain are the order
     * minus [NextUpDocument.decidedKeys]; undo therefore puts a card back in the
     * exact position it left from.
     */
    val deckOrder: List<DiscoveryKey> = emptyList(),
    val pick: DiscoveryMedia? = null,
    val pickStatus: DiscoveryPickStatus? = null,
    val pickSource: DiscoveryPickSource? = null,
    val suggestions: List<FilterSuggestion> = emptyList()
)

data class NextUpUiState(
    val selectedType: DiscoveryMediaType = DiscoveryMediaType.ANIME,
    val types: Map<DiscoveryMediaType, NextUpTypeUi> =
        DiscoveryMediaType.entries.associateWith { NextUpTypeUi() },
    val section: NextUpSection = NextUpSection.HOME,
    val collection: DiscoveryCollection = DiscoveryCollection.SAVED,
    val pickMode: DiscoveryPickMode = DiscoveryPickMode.SURPRISE_ME,
    val initializing: Boolean = true,
    val notice: NextUpNotice? = null,
    val confirmResetRejected: Boolean = false
) {
    val current: NextUpTypeUi get() = types[selectedType] ?: NextUpTypeUi()

    val adapter: DiscoveryAdapter by lazy(NONE) {
        DiscoveryAdapters.forType(selectedType)
    }

    val specs: List<DiscoveryFilterSpec> by lazy(NONE) { adapter.filterSpecs }

    val filters by lazy(NONE) { current.document.filters }

    val decided: Set<DiscoveryKey> by lazy(NONE) { current.document.decidedKeys() }

    /**
     * The filtered pool, including titles already decided.
     *
     * These derivations are cached per state instance. Several surfaces read
     * them in one composition (hero counts, deck, picker, collection rows), and
     * an uncached pool scan over two thousand Planning titles ran once per read.
     * Every input is immutable, so the cache cannot go stale; a state update
     * creates a new instance rather than mutating this one.
     */
    val matchingPool: List<DiscoveryMedia> by lazy(NONE) {
        current.pool.matching(filters, specs)
    }

    /** What the deck and the random picker may still deal. */
    val eligible: List<DiscoveryMedia> by lazy(NONE) {
        matchingPool.filterNot { it.key in decided }
    }

    val poolByKey: Map<DiscoveryKey, DiscoveryMedia> by lazy(NONE) {
        current.pool.associateBy { it.key }
    }

    /**
     * The deck in key order, narrowed to cards that still pass the filters.
     *
     * Decided cards are omitted rather than removed from [NextUpTypeUi.deckOrder]
     * so undo restores the card to its old position. Filter changes are live for
     * the same reason: relaxing a filter brings back titles the deck had been
     * hiding, without reshuffling the ones already seen.
     */
    val deckCards: List<DiscoveryMedia> by lazy(NONE) {
        val byKey = poolByKey
        val playable = eligible.mapTo(HashSet(eligible.size)) { it.key }
        current.deckOrder.asSequence()
            .mapNotNull(byKey::get)
            .filter { it.key in playable }
            .toList()
    }

    val activeFilterCount: Int by lazy(NONE) { filters.activeCount(specs) }

    val filterSummary by lazy(NONE) { filters.summary(specs) }

    val queueMedia: List<Pair<NextUpEntry, DiscoveryMedia?>> by lazy(NONE) {
        current.document.queue.map { it to poolByKey[it.key] }
    }

    /** The first queued title that still passes the filters, for the Home preview. */
    val nextInQueue: DiscoveryMedia? by lazy(NONE) {
        current.document.queue.asSequence()
            .mapNotNull { poolByKey[it.key] }
            .firstOrNull { filters.match(it, specs).passes }
    }

    fun collectionRows(collection: DiscoveryCollection): List<NextUpCollectionRow> {
        val byKey = poolByKey
        return current.document.entries(collection).mapIndexed { index, entry ->
            NextUpCollectionRow(
                entry = entry,
                media = byKey[entry.key],
                stillPlanning = !current.loaded || byKey.containsKey(entry.key),
                queuePosition = if (collection == DiscoveryCollection.QUEUE) index + 1 else null
            )
        }
    }

    fun typeState(type: DiscoveryMediaType): NextUpTypeUi =
        types[type] ?: NextUpTypeUi()

    /** Which collection already holds [key], or null when it is undecided. */
    fun collectionName(key: DiscoveryKey): DiscoveryCollection? = when {
        current.document.saved.any { it.key == key } -> DiscoveryCollection.SAVED
        current.document.queue.any { it.key == key } -> DiscoveryCollection.QUEUE
        current.document.notInterested.any { it.key == key } ->
            DiscoveryCollection.NOT_INTERESTED

        else -> null
    }
}
