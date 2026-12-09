package com.anisequel.ui.viewmodel

import com.anisequel.data.network.GifPage
import com.anisequel.data.network.GifResult
import com.anisequel.data.network.GifSearchApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The GIF picker's state: a query, the results it produced, and the next page.
 *
 * ## Why a search has a debounce and a scope
 *
 * A GIF index charges for patience. Typing "naruto" on a phone keyboard is nine
 * keystrokes, and asking for results after every one of them is nine requests and
 * eight sets of tiles that get replaced before they finished loading - and both
 * Safebooru rate-limits anonymous callers and a Tenor key has its own quota, so the
 * ninth request of a burst is the one that comes back empty. One search per pause
 * is what a picker looks like from the inside: the tiles settle, and the budget
 * goes to searches the reader actually meant.
 *
 * [DEBOUNCE_MILLIS] is 450 rather than the 300 a text field usually uses because
 * this field is searched by thumb on glass, where the gap between two keystrokes is
 * longer than on a keyboard.
 *
 * ## Why it is not a ViewModel
 *
 * The picker's whole life is one open composer, and its state has to survive
 * nothing that the composer's own composition does not survive. [scope] is handed
 * in rather than owned so the search dies with the sheet that opened it.
 */
class GifSearchStore(
    private val scope: CoroutineScope,
    private val provider: GifSearchApi
) {

    /**
     * What the browser draws.
     *
     * [note] is the one-sentence line for the states that are not results and not
     * errors: an empty query, a search that legitimately found nothing, a provider
     * whose index does not carry the kind of thing being asked for. A grid that
     * simply goes blank reads as a broken app, and the sentence is what makes it
     * the index's answer rather than the app's failure.
     */
    data class State(
        val query: String = "",
        val results: List<GifResult> = emptyList(),
        val next: String? = null,
        val isSearching: Boolean = false,
        val isLoadingMore: Boolean = false,
        val error: String? = null,
        val note: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Which index the panel is searching, for its hints and placeholder. */
    val providerName: String get() = provider.providerName

    /**
     * Whether the current index re-rolls on a repeated ask, so the picker can
     * offer its shuffle row. A paged index returns the same first page, and a
     * shuffle button there would redraw the tiles already on screen.
     */
    val rerollable: Boolean get() = provider.rerollable

    /**
     * Why that index is not the one the reader chose, or null when it is.
     *
     * Set when the chosen provider needs a key that is not saved and the anonymous
     * booru is answering instead - a substitution the placeholder already reveals in
     * one word and the reader deserves a sentence about.
     */
    val substitutionNote: String? get() = provider.substitutionNote

    private var searchJob: Job? = null
    private var pageJob: Job? = null

    /**
     * First pages already fetched, by normalised query, least recently used first.
     *
     * Backspacing "crying" to "cryin" and typing the "g" again sent the same request
     * twice, and so did every tap on a suggestion chip the reader had already
     * tried - each one a round trip and a skeleton over a grid that was on screen a
     * second ago. A cached query is answered at once, without the debounce, because
     * there is no request left to coalesce.
     */
    private val firstPages = object : LinkedHashMap<String, GifPage>(MAX_CACHED_QUERIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GifPage>?): Boolean =
            size > MAX_CACHED_QUERIES
    }

    /**
     * The GIFs this sheet has already put into a draft, newest first.
     *
     * An empty search box shows them, which is the picker's answer to the most
     * common second visit: the reader is back for the same reaction they used a
     * minute ago. It is session-scoped and says so in the panel rather than
     * pretending to be a library - a durable history of images somebody pasted into
     * a public comment is a thing to think about before shipping, not a side effect
     * of a picker.
     *
     * A [GifResult] is kept rather than its URL, because the strip draws the tile and
     * the tile is only safe when it is the provider's small copy: an animated
     * drawable is decoded at its **intrinsic** frame size however it is displayed,
     * and [com.anisequel.data.network.SafebooruGifs] rejects a full-size animation
     * for exactly that reason. Keeping the embed URL alone threw the tile's whole
     * budget away and put up to twelve full-resolution animations - the catalogue
     * runs to 5200x5200 - in one scrolling grid, which is an OutOfMemoryError rather
     * than a preview. The dimensions come back with the record so the guard still
     * applies.
     *
     * Its own flow rather than a field of [State], because every `State(...)` in this
     * class is a fresh search clearing the grid, and the strip survives one.
     */
    private val _recent = MutableStateFlow<List<GifResult>>(emptyList())
    val recent: StateFlow<List<GifResult>> = _recent.asStateFlow()

    /** Records a pick: newest first, one copy of an embed, capped at [MAX_USED]. */
    fun rememberUsed(gif: GifResult) {
        _recent.value = (
            listOf(gif) + _recent.value.filterNot { it.embedUrl == gif.embedUrl }
            ).take(MAX_USED)
    }

    /** The recent picks, in the order the grid should show them. */
    fun usedThisSession(): List<GifResult> = _recent.value

    /**
     * The searches this sheet has already answered with tiles, newest first.
     *
     * The blank field offers them as chips, which is the picker's answer to the
     * second-most common second visit: the reader is back for a word they already
     * searched, and retyping it is a keyboard's worth of work for an answer the
     * sheet has given before. Session-scoped like the recent picks above, and for
     * the same reason - a durable history of what somebody searched is a thing to
     * think about before shipping, not a side effect of a picker.
     *
     * Only searches that returned tiles are recorded: a chip that re-runs an empty
     * search reads as the picker being broken rather than as a gap in the index.
     * Deduplicated by [cacheKey], so "Holo" and "holo " are one chip, and it
     * survives [reset] - clearing the field is exactly when these chips are drawn.
     */
    private val _recentQueries = MutableStateFlow<List<String>>(emptyList())
    val recentQueries: StateFlow<List<String>> = _recentQueries.asStateFlow()

    private fun rememberQuery(query: String) {
        val term = query.trim()
        val key = cacheKey(term)
        _recentQueries.value = (
            listOf(term) + _recentQueries.value.filterNot { cacheKey(it) == key }
            ).take(MAX_RECENT_QUERIES)
    }

    /** Rewrites the query and schedules the search it deserves. */
    fun setQuery(query: String) {
        val current = _state.value
        if (query == current.query) return
        // Both jobs, not just the search: a page from the *previous* query that
        // is still in flight would otherwise land later and clear the flag it
        // set, and a state left with `isLoadingMore = true` blocks every future
        // page of the new search behind a spinner that never stops.
        searchJob?.cancel()
        pageJob?.cancel()
        if (query.isBlank()) {
            // Clearing the field clears the grid with it. Leaving another search's
            // results under an empty field is how a reader taps a GIF they did not
            // ask for.
            _state.value = State(note = BLANK_QUERY_NOTE)
            return
        }
        // A new query replaces the previous one immediately in state: the results,
        // note and loading flags all belonged to the field's old contents, and
        // leaving any of them on screen would make a stale grid or spinner answer
        // for text the reader has already changed.
        _state.value = State(query = query)
        val cached = synchronized(firstPages) { firstPages.containsKey(cacheKey(query)) }
        searchJob = scope.launch {
            if (!cached) delay(DEBOUNCE_MILLIS)
            runFirstSearch(query)
        }
    }

    /** Runs the search now - the keyboard's Enter, and the retry after a failure. */
    fun searchNow() {
        val query = _state.value.query
        if (query.isBlank()) return
        searchJob?.cancel()
        pageJob?.cancel()
        _state.value = _state.value.copy(isLoadingMore = false, error = null)
        searchJob = scope.launch { runFirstSearch(query) }
    }

    /**
     * Shuffles: throws away the cached answer for the current query and asks again.
     *
     * It exists for providers whose answer is a random draw rather than a ranked
     * page - Gifukai answers a reaction with a batch of scenes drawn fresh per ask
     * and has no cursor, so without the shuffle the reader's only way to another
     * set of scenes is retyping the same word, which the [firstPages] cache answers
     * with the same tiles every time. Evicting the cache entry is the whole
     * mechanism - re-search with the same query returns the fresh draw without
     * waiting out the debounce the reader's typing put in the field's way.
     *
     * Refused when a search or a page-load is in flight: a shuffle is a request,
     * and a picker that fires one on a tapping loop is a rate-limit notice.
     */
    fun reroll() {
        val query = _state.value.query
        if (query.isBlank()) return
        if (_state.value.isSearching || _state.value.isLoadingMore) return
        searchJob?.cancel()
        pageJob?.cancel()
        synchronized(firstPages) { firstPages.remove(cacheKey(query)) }
        _state.value = _state.value.copy(isLoadingMore = false, error = null, note = null)
        searchJob = scope.launch { runFirstSearch(query) }
    }

    private suspend fun runFirstSearch(query: String) {
        val key = cacheKey(query)
        val hit = synchronized(firstPages) { firstPages[key] }
        if (hit == null) _state.value = _state.value.copy(isSearching = true, error = null, note = null)
        val result = if (hit != null) {
            Result.success(hit)
        } else {
            repositoryResult { provider.search(query, cursor = null) }
                .onSuccess { page -> synchronized(firstPages) { firstPages[key] = page } }
        }
        val current = _state.value
        if (current.query != query) {
            // The field moved on, so this answer belongs to nothing. A newer
            // search owns the state now, and mutating it from here would clear the
            // wrong query's loading flag or paint stale results.
            return
        }
        result.fold(
            onSuccess = { page ->
                if (page.results.isNotEmpty()) rememberQuery(query)
                _state.value = current.copy(
                    isSearching = false,
                    isLoadingMore = false,
                    results = page.results,
                    next = page.next,
                    error = null,
                    // The page's own note wins: a hand-off answer says which index
                    // gave it even when the grid is full, and an empty hand-off
                    // says where to go next instead of the chosen index's hint
                    // for a catalogue that never saw the query.
                    note = page.note ?: if (page.results.isEmpty()) emptyNote(query) else null
                )
            },
            onFailure = { error ->
                _state.value = current.copy(
                    isSearching = false,
                    isLoadingMore = false,
                    results = emptyList(),
                    next = null,
                    error = error.message ?: "The GIF search did not answer."
                )
            }
        )
    }

    /**
     * Asks for the page after the ones already on screen.
     *
     * Refused while a search is in flight, and while there is no cursor to ask
     * with: a grid that keeps firing requests at its own end is the difference
     * between a picker and a rate-limit notice.
     *
     * Also refused while a page has already failed. The grid asks for the next
     * page whenever its last rows are visible and no load is in flight, and a
     * failed load ends with the flag lowered - so without this refusal the same
     * scroll position re-fired the same failing page the instant it failed, a
     * request loop aimed at a host that just said no. A failed page waits for
     * [retryPage], which is a tap, not a scroll position.
     */
    fun loadMore() {
        val current = _state.value
        val cursor = current.next ?: return
        if (current.isLoadingMore || current.isSearching || current.query.isBlank()) return
        if (current.error != null) return
        pageJob?.cancel()
        pageJob = scope.launch {
            _state.value = _state.value.copy(isLoadingMore = true, error = null)
            val result = repositoryResult { provider.search(current.query, cursor) }
            val latest = _state.value
            if (latest.query != current.query) {
                // The same race as the first search: this page belongs to a query
                // that is no longer on screen, so it must not touch the state that
                // replaced it.
                return@launch
            }
            result.fold(
                onSuccess = { page ->
                    val seen = latest.results.mapTo(HashSet()) { it.id }
                    _state.value = latest.copy(
                        isLoadingMore = false,
                        results = latest.results + page.results.filter { it.id !in seen },
                        next = page.next
                    )
                },
                onFailure = { error ->
                    _state.value = latest.copy(
                        isLoadingMore = false,
                        error = error.message ?: "The next page did not arrive."
                    )
                }
            )
        }
    }

    /**
     * The explicit retry for a page that failed to arrive.
     *
     * [loadMore] refuses while an error is on the state, so the grid's
     * end-of-list trigger cannot re-fire a failing page in a loop; clearing the
     * error is the one thing that makes the next ask legitimate, and it belongs
     * to a button the reader taps rather than to the scroll position that
     * happened to be parked at the bottom when the host refused.
     */
    fun retryPage() {
        _state.value = _state.value.copy(error = null)
        loadMore()
    }

    /** Drops everything, for a picker that is being closed or re-provisioned. */
    fun reset() {
        searchJob?.cancel()
        pageJob?.cancel()
        _state.value = State(note = BLANK_QUERY_NOTE)
    }

    /**
     * The sentence for a search that came back empty.
     *
     * The provider writes it because the useful advice depends on the index: a booru
     * needs "name one tag", nekos.best needs "try a reaction", and a keyed general
     * index needs neither. Building the booru sentence here gave every narrow index
     * the booru's explanation of a failure it does not have.
     */
    private fun emptyNote(query: String): String = provider.emptyHint(query)

    companion object {
        /** How long a pause in the field has to be before it counts as a search. */
        const val DEBOUNCE_MILLIS = 450L

        /** A sheet's worth of searches; each entry is one page of URLs, not images. */
        const val MAX_CACHED_QUERIES = 16

        private val WHITESPACE_RUN = Regex("\\s+")

        /**
         * "Holo ", "holo" and "HOLO" are one search on both providers.
         *
         * `Locale.ROOT`: the key is compared against itself only, but the
         * same fold feeds the provider search in some paths, and a Turkish
         * fold sends "kiss" to a dotless form no index contains. The regex
         * is hoisted with it - this runs per keystroke, debounced or not.
         */
        internal fun cacheKey(query: String): String =
            query.trim().lowercase(java.util.Locale.ROOT).replace(WHITESPACE_RUN, " ")

        const val BLANK_QUERY_NOTE = "Type to search for a GIF."

        /** How many recent picks the empty search shows. */
        const val MAX_USED = 12

        /** How many answered searches the blank field offers as chips. */
        const val MAX_RECENT_QUERIES = 8
    }
}
