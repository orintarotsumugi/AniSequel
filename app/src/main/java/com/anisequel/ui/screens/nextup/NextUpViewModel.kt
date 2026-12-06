package com.anisequel.ui.screens.nextup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.anisequel.data.repository.NextUpStore
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.DiscoveryPickMode
import com.anisequel.domain.discovery.DiscoveryPickStatus
import com.anisequel.domain.discovery.DiscoveryPicker
import com.anisequel.domain.discovery.FilterRelaxation
import com.anisequel.domain.discovery.FilterSuggestion
import com.anisequel.domain.discovery.NextUpDocument
import com.anisequel.domain.discovery.PlanningMediaSource
import com.anisequel.domain.discovery.DiscoveryAdapters
import com.anisequel.domain.discovery.matching
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Next Up's state owner.
 *
 * One ViewModel holds both media types side by side. Switching tabs is therefore
 * a view change, not a reload: the anime deck's position, filters and picker
 * session are still there when the reader comes back from manga. The two pools
 * are never mixed - [NextUpUiState.selectedType] picks one, and every document
 * operation is typed.
 *
 * Persistence is serialized through [writeMutex] and always writes the latest
 * document for the type rather than a captured snapshot. A decision and the undo
 * that follows it can overlap on disk; writing whatever is current when the lock
 * is acquired means the last write cannot put back a document the state has
 * already moved past.
 */
class NextUpViewModel(
    private val source: PlanningMediaSource,
    private val store: NextUpStore,
    private val accountId: Int,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default
) : ViewModel() {

    private val _state = MutableStateFlow(NextUpUiState())
    val state: StateFlow<NextUpUiState> = _state.asStateFlow()

    private val writeMutex = Mutex()
    private val queuedRefreshes = mutableSetOf<DiscoveryMediaType>()
    private var selectionTouched = false

    init {
        viewModelScope.launch { restore() }
        viewModelScope.launch {
            // A Planning write made in the shared detail sheet invalidates the
            // repository cache but does not reach this ViewModel by itself. The
            // deck used to keep offering a title that had just left Planning, or
            // omit one that had just been added, until the process was recreated.
            source.mutations.drop(1).collect {
                val state = _state.value
                if (!state.initializing && state.typeState(state.selectedType).loaded) {
                    loadPool(state.selectedType, forceRefresh = true)
                }
            }
        }
    }

    private suspend fun restore() {
        val lastType = runCatching { store.lastMediaType(accountId) }
            .getOrNull()
            ?: DiscoveryMediaType.ANIME
        val documents = DiscoveryMediaType.entries.associateWith { type ->
            runCatching { store.load(accountId, type) }
                .getOrElse { NextUpDocument() }
        }
        _state.update { current ->
            val selected = if (selectionTouched) current.selectedType else lastType
            current.copy(
                selectedType = selected,
                // A type tap while restore was suspended may already have a pool
                // or a request in flight. Keep that work and replace only the
                // document; overwriting the whole type state lost the tap and
                // could land the pool from the wrong type.
                types = DiscoveryMediaType.entries.associateWith { type ->
                    current.typeState(type).copy(document = documents.getValue(type))
                },
                initializing = false
            )
        }
        loadPool(_state.value.selectedType)
    }

    /** Switches anime/manga without discarding either side. */
    fun selectType(type: DiscoveryMediaType) {
        if (type == _state.value.selectedType) return
        selectionTouched = true
        _state.update {
            it.copy(
                selectedType = type,
                notice = it.notice?.takeIf { notice -> notice.mediaType == type }
            )
        }
        viewModelScope.launch {
            runCatching { store.saveLastMediaType(accountId, type) }
        }
        if (!_state.value.typeState(type).loaded) {
            loadPool(type)
        }
    }

    fun openDeck() {
        _state.update { it.copy(section = NextUpSection.DECK) }
    }

    fun openPicker() {
        _state.update { it.copy(section = NextUpSection.PICKER) }
    }

    fun openCollections(collection: DiscoveryCollection) {
        _state.update {
            it.copy(section = NextUpSection.COLLECTIONS, collection = collection)
        }
    }

    fun selectCollection(collection: DiscoveryCollection) {
        _state.update { it.copy(collection = collection) }
    }

    fun backToHome() {
        _state.update { it.copy(section = NextUpSection.HOME) }
    }

    fun setPickMode(mode: DiscoveryPickMode) {
        _state.update { it.copy(pickMode = mode) }
    }

    /**
     * Loads one type's Planning pool.
     *
     * The existing deck order is kept and only genuinely new titles are shuffled
     * in, so a refresh does not rearrange the cards under the reader's thumb.
     */
    fun loadPool(type: DiscoveryMediaType, forceRefresh: Boolean = false) {
        val current = _state.value.typeState(type)
        if (current.loading) {
            // Do not drop a pull-to-refresh or a mutation refresh just because a
            // load happened to be in flight; run it once that load settles.
            if (forceRefresh) queuedRefreshes += type
            return
        }
        updateType(type) { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            source.load(type, forceRefresh).fold(
                onSuccess = { pool ->
                    updateType(type) { before ->
                        val poolKeys = pool.mapTo(HashSet(pool.size)) { it.key }
                        val existing = before.deckOrder.filter { it in poolKeys }
                        val existingSet = existing.toSet()
                        val added = pool.asSequence()
                            .map { it.key }
                            .filterNot { it in existingSet }
                            .toList()
                            .shuffled(random)
                        before.copy(
                            pool = pool,
                            loaded = true,
                            loading = false,
                            error = null,
                            deckOrder = existing + added
                        )
                    }
                    recomputeSuggestions(type)
                    // A pick made before a refresh may name a title that is no
                    // longer on Planning. Clearing it is more honest than drawing
                    // a card whose collection buttons would re-add a missing key.
                    val state = _state.value
                    state.typeState(type).pick?.let { pick ->
                        if (pool.none { it.key == pick.key }) {
                            updateType(type) {
                                it.copy(pick = null, pickStatus = null, pickSource = null)
                            }
                        }
                    }
                },
                onFailure = { failure ->
                    updateType(type) {
                        it.copy(
                            loading = false,
                            error = failure.message
                                ?: "Couldn't load your Planning list."
                        )
                    }
                }
            )
            if (queuedRefreshes.remove(type)) {
                loadPool(type, forceRefresh = true)
            }
        }
    }

    fun refresh() {
        loadPool(_state.value.selectedType, forceRefresh = true)
    }

    /** Draws the next picker card from the queue or uniformly at random. */
    fun pick() {
        val state = _state.value
        val type = state.selectedType
        val typeState = state.typeState(type)
        if (!typeState.loaded) return
        val document = typeState.document
        val result = DiscoveryPicker.pick(
            pool = state.matchingPool,
            queue = document.queue.map { it.key },
            decided = document.decidedKeys(),
            picked = document.picked,
            lastPicked = document.lastPicked,
            mode = state.pickMode,
            random = random
        )
        when (result.status) {
            DiscoveryPickStatus.PICKED -> {
                val picked = result.media ?: return
                val updated = document.recordPick(picked.key)
                updateType(type) {
                    it.copy(
                        document = updated,
                        pick = picked,
                        pickStatus = result.status,
                        pickSource = result.source
                    )
                }
                persist(type)
            }

            else -> updateType(type) {
                it.copy(
                    pick = null,
                    pickStatus = result.status,
                    pickSource = null
                )
            }
        }
    }

    /** Clears the picker's no-repeat history; filters and decisions stay. */
    fun restartPicker() {
        val type = _state.value.selectedType
        val document = _state.value.typeState(type).document.clearPickSession()
        updateType(type) {
            it.copy(document = document, pick = null, pickStatus = null, pickSource = null)
        }
        persist(type)
    }

    /**
     * Applies a deck or picker decision.
     *
     * The decision is committed and persisted immediately - the exit animation is
     * decoration over state that has already moved on. Undo is captured inside
     * the document, so it can reverse the exact prior arrangement even after the
     * process is killed and restored.
     */
    fun decide(media: DiscoveryMedia, collection: DiscoveryCollection) {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        val existing = _state.value.collectionName(media.key)
        if (existing == collection) {
            _state.update {
                it.copy(
                    notice = NextUpNotice(
                        message = "${media.title} is already in ${collection.label}.",
                        mediaType = type
                    )
                )
            }
            return
        }
        val document = current.document.withDecision(media, collection, clock())
        updateType(type) {
            it.copy(
                document = document,
                pick = it.pick?.takeIf { pick -> pick.key != media.key },
                pickStatus = if (it.pick?.key == media.key) null else it.pickStatus,
                pickSource = if (it.pick?.key == media.key) null else it.pickSource
            )
        }
        _state.update {
            it.copy(
                notice = NextUpNotice(
                    message = decisionMessage(media.title, collection),
                    canUndo = document.undo != null,
                    mediaType = type
                )
            )
        }
        recomputeSuggestions(type)
        persist(type)
    }

    /** Reverses the most recent decision, restoring its collections and queue order. */
    fun undo() {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        val record = current.document.undo ?: return
        val restored = current.document.undoLastDecision() ?: return
        updateType(type) { it.copy(document = restored) }
        _state.update {
            it.copy(
                notice = NextUpNotice(
                    message = "Undid ${record.entry.title} → ${record.collection.label}.",
                    mediaType = type
                )
            )
        }
        recomputeSuggestions(type)
        persist(type)
    }

    /** Removes a decision and returns the title to the discovery pool. */
    fun restore(key: DiscoveryKey) {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        val entry = current.document.entries(DiscoveryCollection.SAVED)
            .firstOrNull { it.key == key }
            ?: current.document.entries(DiscoveryCollection.QUEUE).firstOrNull { it.key == key }
            ?: current.document.entries(DiscoveryCollection.NOT_INTERESTED)
                .firstOrNull { it.key == key }
            ?: return
        val document = current.document.withoutDecision(key)
        updateType(type) {
            it.copy(
                document = document,
                pick = it.pick?.takeIf { pick -> pick.key != key }
            )
        }
        _state.update {
            it.copy(
                notice = NextUpNotice(
                    message = "Returned ${entry.title} to discovery.",
                    mediaType = type
                )
            )
        }
        recomputeSuggestions(type)
        persist(type)
    }

    fun move(key: DiscoveryKey, target: DiscoveryCollection) {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        if (!current.document.contains(key)) return
        updateType(type) { it.copy(document = current.document.moved(key, target)) }
        persist(type)
    }

    fun reorderQueue(key: DiscoveryKey, offset: Int) {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        val reordered = current.document.reorderQueue(key, offset)
        if (reordered == current.document) return
        updateType(type) { it.copy(document = reordered) }
        persist(type)
    }

    fun requestResetNotInterested() {
        _state.update { it.copy(confirmResetRejected = true) }
    }

    fun cancelResetNotInterested() {
        _state.update { it.copy(confirmResetRejected = false) }
    }

    fun confirmResetNotInterested() {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        val count = current.document.notInterested.size
        if (count == 0) {
            _state.update { it.copy(confirmResetRejected = false) }
            return
        }
        updateType(type) {
            it.copy(document = current.document.clearNotInterested())
        }
        _state.update {
            it.copy(
                confirmResetRejected = false,
                notice = NextUpNotice(
                    message = "$count ${if (count == 1) "title" else "titles"} " +
                        "returned to discovery.",
                    mediaType = type
                )
            )
        }
        recomputeSuggestions(type)
        persist(type)
    }

    /** Applies a draft from the sheet. The caller has already chosen it. */
    fun applyFilters(filters: DiscoveryFilterState) {
        val type = _state.value.selectedType
        val current = _state.value.typeState(type)
        if (filters == current.document.filters) return
        updateType(type) {
            it.copy(
                document = it.document.withFilters(filters),
                pick = null,
                pickStatus = null,
                pickSource = null
            )
        }
        recomputeSuggestions(type)
        persist(type)
    }

    fun clearFilters() {
        applyFilters(DiscoveryFilterState())
    }

    /** Applies a relaxation the reader explicitly tapped. */
    fun applySuggestion(suggestion: FilterSuggestion) {
        val type = _state.value.selectedType
        applyFilters(suggestion.filters)
        _state.update {
            it.copy(
                notice = NextUpNotice(
                    message = "Applied: ${suggestion.title}.",
                    mediaType = type
                )
            )
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun recomputeSuggestions(type: DiscoveryMediaType) {
        val state = _state.value
        val typeState = state.typeState(type)
        val adapter = DiscoveryAdapters.forType(type)
        val suggestions = if (
            typeState.loaded &&
            typeState.document.filters.activeCount(adapter.filterSpecs) > 0 &&
            typeState.pool.matching(typeState.document.filters, adapter.filterSpecs).isEmpty()
        ) {
            FilterRelaxation.suggest(
                items = typeState.pool,
                filters = typeState.document.filters,
                specs = adapter.filterSpecs
            )
        } else {
            emptyList()
        }
        updateType(type) { it.copy(suggestions = suggestions) }
    }

    private fun updateType(
        type: DiscoveryMediaType,
        transform: (NextUpTypeUi) -> NextUpTypeUi
    ) {
        _state.update { state ->
            state.copy(types = state.types + (type to transform(state.typeState(type))))
        }
    }

    /**
     * Writes whatever document is current once the lock is held.
     *
     * Deliberately not a captured document: two decisions can be made while the
     * first write is still on disk, and a captured older snapshot would land
     * last. This converges on the newest state no matter which coroutine wins.
     */
    private fun persist(type: DiscoveryMediaType) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            // Start now and do not let leaving the screen cancel a decision the
            // reader already saw acknowledged. A queued launch could be cancelled
            // before its first line, which lost the write entirely.
            withContext(NonCancellable) {
                writeMutex.withLock {
                    val document = _state.value.typeState(type).document
                    runCatching { store.save(accountId, type, document) }
                        .onFailure { failure ->
                            _state.update {
                                it.copy(
                                    notice = NextUpNotice(
                                        message = "Couldn't save Next Up: " +
                                            (failure.message ?: "storage error."),
                                        canUndo = false,
                                        mediaType = type
                                    )
                                )
                            }
                        }
                }
            }
        }
    }

    private fun decisionMessage(title: String, collection: DiscoveryCollection): String =
        when (collection) {
            DiscoveryCollection.SAVED -> "Saved $title for later."
            DiscoveryCollection.QUEUE -> "Added $title to Next Queue."
            DiscoveryCollection.NOT_INTERESTED -> "Noted: not interested in $title."
        }

    companion object {
        fun factory(
            source: PlanningMediaSource,
            store: NextUpStore,
            accountId: Int
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                NextUpViewModel(source, store, accountId) as T
        }
    }
}
