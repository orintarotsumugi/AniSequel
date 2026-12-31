package com.anisequel.ui.viewmodel

import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.MediaFriend
import com.anisequel.data.model.MediaNode
import com.anisequel.data.repository.AniListRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The detail sheet's on-demand media detail.
 *
 * Every screen describes a show with the node its own query returned - a list
 * node, a thin arriving/activity summary, or a pinned favourite - and fetches the
 * heavy fields from AniList when the user opens it. One implementation so the
 * request, the loading flag and the "already have this" guard cannot drift between
 * callers; one *instance* for the Library, the Profile and the studio page, held by
 * `MediaDetailHost`, so the same title is the same page everywhere. The dashboard
 * holds its own because its store also folds each answer into the cards behind the
 * sheet.
 *
 * ## Why a failure is swallowed
 *
 * A detail load only fills in a sheet that is already on screen with the
 * summary's own data. Interrupting the user with an error over a synopsis that
 * simply did not arrive is worse than the sheet quietly keeping what it had -
 * which is what the dashboard did before this was shared.
 */
class MediaDetailStore(
    private val repository: AniListRepository,
    private val scope: CoroutineScope,
    private val isDemo: Boolean,
    /**
     * The clock the freshness windows read.
     *
     * Injected because the windows are ten minutes wide and the only way to test
     * what happens after one is to move the clock: a test that slept would be a
     * test nobody runs. Defaulted to the wall clock, which is the shipped answer;
     * nothing outside a test passes anything else.
     */
    private val now: () -> Long = { System.currentTimeMillis() },
    /**
     * Called with a node the first time it is fetched, so a list that shows the
     * same entry can fold the detail into it without re-fetching.
     */
    private val onLoaded: ((MediaCoverKey, MediaNode) -> Unit)? = null
) {
    /**
     * Description, banner and studio per media, fetched only when opened. LRU-bounded.
     *
     * Keyed on [MediaCoverKey], not a bare id: AniList ids are unique per media
     * namespace rather than globally, so a manga's detail was served out of the
     * anime's entry whenever the two happened to share an id - a title that opened
     * to a synopsis and cast belonging to something else. What is *published* is
     * still keyed by the id alone, because that is what the screens look up by and
     * one screen only ever holds one title.
     */
    private val cache = object : LinkedHashMap<MediaCoverKey, MediaNode>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MediaCoverKey, MediaNode>?): Boolean =
            size > MAX_ENTRIES
    }

    /** Last successful fetch time, so stale details can refresh without a blank page. */
    private val fetchedAt = LinkedHashMap<MediaCoverKey, Long>(64, 0.75f, true)

    /**
     * Every node fetched this session, keyed by media id, under the same bound as
     * [cache].
     *
     * A map rather than a single slot: the user can open one entry, close it and
     * open another before the first response lands, and a single slot would let
     * the slow response paint over the entry they are actually looking at.
     *
     * Keyed by the **id alone**, unlike [cache]. This one is what the screens read
     * and a screen only ever holds one title, so namespacing it would buy nothing
     * and would cost every lookup a second argument. The namespacing that matters
     * is on the fetch, where a wrong hit would persist for the whole session.
     *
     * Bounded the same way [cache] is, and for a while it was not: publishing used
     * to be `_details.value + (id to node)`, so the 251st title evicted an entry
     * from the fetch cache and left the node itself reachable from here - the LRU
     * cap was nominal, and a long session held every synopsis, cast and studio
     * tree it had ever opened. Nothing visibly breaks when this map drops an
     * entry, which is exactly why the leak went unnoticed.
     */
    private val published = object : LinkedHashMap<MediaCoverKey, MediaNode>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MediaCoverKey, MediaNode>?): Boolean =
            size > MAX_ENTRIES
    }

    private val _details = MutableStateFlow<Map<MediaCoverKey, MediaNode>>(emptyMap())

    /**
     * The nodes the screens read: a snapshot of [published].
     *
     * A snapshot rather than the map itself because `MutableStateFlow` compares
     * values by equality, and an access-ordered `LinkedHashMap` mutating in place
     * would hand every collector the same instance without an emission to say it
     * changed.
     */
    val details: StateFlow<Map<MediaCoverKey, MediaNode>> = _details.asStateFlow()

    /**
     * Publishes [detail] for [mediaId], refreshing its recency in [published].
     *
     * A write counts as an access on an access-ordered map, so re-opening an
     * entry refreshes it even when the snapshot already carries the node - which
     * is what keeps the title on screen the last thing the bound would drop. The
     * snapshot is only rebuilt when the screens are actually missing the node.
     */
    private fun publish(key: MediaCoverKey, detail: MediaNode) {
        published[key] = detail
        if (_details.value[key] !== detail) {
            _details.value = LinkedHashMap(published)
        }
    }

    /**
     * Applies a favourite the repository has confirmed to the node this store serves.
     *
     * ## Why the store and not the button
     *
     * `isFavourite` is viewer-scoped and travels on the detail node, so the one
     * place that owns that node for the screens is where a write has to land. A
     * button that patched only its own copy would be right until the sheet closed:
     * reopening the same title is served from [cache], which still held the flag
     * from before the toggle, and the heart would come back empty on a title the
     * account had just favourited. The repository publishes the confirmed flag, and
     * this store - and every store in the app - folds it in.
     *
     * ## What it never does
     *
     * It does not fetch. A read-back after a write is the thing that can overwrite a
     * successful toggle with AniList's not-yet-updated copy, and the write is
     * already the source of truth for this one boolean. It also does not touch the
     * freshness stamps: a favourite is not evidence that the synopsis is newer.
     */
    init {
        // A collector that never completes, so it is deliberately **not** a child of
        // [scope]. As a child it made every `runTest` that builds a store with its own
        // scope wait forever for a `favouriteStates` that never finishes, and it kept
        // the scope's owner alive after its last screen had gone. A parentless job
        // that is cancelled when the scope completes is the same observation without
        // either: invisible to whoever waits for the scope, dead when the scope dies.
        val parent = scope.coroutineContext[Job]
        val observerScope = CoroutineScope(scope.coroutineContext + Job())
        observerScope.launch {
            repository.favouriteStates.collect { flags ->
                if (flags.isEmpty()) return@collect
                var republish = false
                flags.forEach { (key, favourite) ->
                    cache[key]?.takeIf { it.isFavourite != favourite }?.let { node ->
                        cache[key] = node.copy(isFavourite = favourite)
                    }
                    published[key]?.takeIf { it.isFavourite != favourite }?.let { node ->
                        published[key] = node.copy(isFavourite = favourite)
                        republish = true
                    }
                }
                if (republish) _details.value = LinkedHashMap(published)
            }
        }
        parent?.invokeOnCompletion { observerScope.cancel() }
    }

    /**
     * Namespaces currently being fetched, mapped to the store generation that
     * started them.
     *
     * A map rather than a set because a request from before [clear] can finish
     * after a new request for the same title has started. Without the generation
     * its `finally` removed the new request's in-flight marker and spinner, so a
     * third open raced ahead while the second was still on the wire.
     */
    private val detailInFlight = mutableMapOf<MediaCoverKey, Int>()

    /** Detail requests by title so [clear] can cancel them, not merely ignore them. */
    private val detailJobs = mutableMapOf<MediaCoverKey, Job>()

    private val _loading = MutableStateFlow<Set<MediaCoverKey>>(emptySet())

    /**
     * Which media ids are being fetched, for the screens' spinner.
     *
     * Keyed by id rather than by [detailInFlight]'s key, because that is what the
     * consumers ask - "is the title I have open still loading" - and a screen only
     * ever holds one title. Two namespaces sharing an id both appear here, which is
     * harmless for a spinner and is exactly the collision the fetch guard no longer
     * has.
     */
    val loading: StateFlow<Set<MediaCoverKey>> = _loading.asStateFlow()

    /**
     * Followed users' entries per title, fetched separately from the detail.
     *
     * ## Why it is not part of [load]
     *
     * A detail that is already cached returns early, and friends are not part of
     * the detail: the detail query is public, `Page.mediaList(isFollowing:)` is
     * viewer-scoped and can fail on its own (signed out, or the request budget
     * spent). Folding the two together would mean a cached title never asks for
     * friends again, and a failed friends call throwing away a detail that
     * arrived.
     *
     * ## Why the fetch cache is namespaced and the published map is not
     *
     * Same split as [cache] and [published], for the same reason: the fetch cache
     * must never serve `manga/1` out of `anime/1`, but the sheet looks its title
     * up by the id its own node carries, and a screen only ever holds one title.
     * Re-opening a title re-publishes its list synchronously from the fetch cache,
     * so the only wrong state is the frame before that happens - which is exactly
     * what [details] already accepts.
     */
    private val friendsCache = object : LinkedHashMap<MediaCoverKey, List<MediaFriend>>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<MediaCoverKey, List<MediaFriend>>?
        ): Boolean = size > MAX_ENTRIES
    }

    /**
     * The friends lists the screens read, snapshotted from a bounded LRU.
     *
     * This used to be `_friends.value + (key to friends)` with no eviction, so
     * the friends cache was bounded while the published map kept every list the
     * session had ever fetched. Like [published], the map has to lose the oldest
     * entry when it crosses the same bound.
     */
    private val publishedFriends = object : LinkedHashMap<MediaCoverKey, List<MediaFriend>>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<MediaCoverKey, List<MediaFriend>>?
        ): Boolean = size > MAX_ENTRIES
    }

    /**
     * When each entry of [friendsCache] was fetched, for the freshness window.
     *
     * A map beside the cache rather than a field on the value, because the value is
     * the list the screens draw: wrapping it would mean publishing a pair to every
     * card that only ever wants the list. Pruned to the keys still in the cache
     * after each write, so a long session on one account cannot grow it without
     * bound and an evicted entry cannot take a live entry's timestamp with it.
     */
    private val friendsFetchedAt = mutableMapOf<MediaCoverKey, Long>()

    /** The generation matters when a clear is followed by a new request for this key. */
    private val friendsInFlight = mutableMapOf<MediaCoverKey, Int>()

    /** Friends requests by title, cancelled together with the detail requests on [clear]. */
    private val friendsJobs = mutableMapOf<MediaCoverKey, Job>()

    private val _friends = MutableStateFlow<Map<MediaCoverKey, List<MediaFriend>>>(emptyMap())

    /** Friends' entries the screens read, keyed by media id. See [friendsCache]. */
    val friends: StateFlow<Map<MediaCoverKey, List<MediaFriend>>> = _friends.asStateFlow()

    private val _friendsLoading = MutableStateFlow<Set<MediaCoverKey>>(emptySet())

    /** Titles whose separate friends request is still in flight. */
    val friendsLoading: StateFlow<Set<MediaCoverKey>> = _friendsLoading.asStateFlow()

    private fun publishFriends(key: MediaCoverKey, friends: List<MediaFriend>) {
        publishedFriends[key] = friends
        if (_friends.value[key] !== friends) {
            _friends.value = LinkedHashMap(publishedFriends)
        }
    }

    /**
     * Fetches the followed users who have this title on their list.
     *
     * Called alongside [load] rather than by it - see [friends]. A failure is
     * swallowed for the same reason a detail failure is: the page is already
     * complete without this card, and an error over "nobody you follow has seen
     * this" would be a lie about which of the two happened.
     */
    fun loadFriends(mediaId: Int, mediaType: String? = null) {
        // Friends are looked up by the card that draws them, and every screen's
        // card key goes through `MediaNode.mediaCoverKey`, which treats an absent
        // type as ANIME. The detail cache deliberately uses UNSPECIFIED for the
        // same input; filing friends there was a key no screen had, so a typeless
        // arriving/activity summary fetched the row and then never drew it. The
        // friends request is untyped by design (AniList answers the node the id
        // names), so ANIME is the same answer the card is asking about.
        val key = friendsKey(mediaId, mediaType)
        val known = friendsCache[key]
        var stale = false
        known?.let { list ->
            // Published on the first frame, so reopening a title never draws an empty
            // row over a list the session already has - and then the same ten-minute
            // window the detail uses decides whether that list still answers "who
            // follows this *now*". This used to return here unconditionally, which
            // made the first successful fetch the answer for the whole session: the
            // open page refreshed its detail every ten minutes and left the friends
            // card saying what it had said when the sheet opened.
            publishFriends(key, list)
            val lastFetch = friendsFetchedAt[key] ?: 0L
            if (now() - lastFetch < DETAIL_REFRESH_INTERVAL_MILLIS) return
            stale = true
        }
        if (isDemo || key in friendsInFlight) return

        val startedAtGeneration = generation
        friendsInFlight[key] = startedAtGeneration
        // A stale copy is already on screen, so this is a background refresh like
        // [load]'s: the card keeps drawing what it has and must not flash a spinner.
        if (!stale) _friendsLoading.value = _friendsLoading.value + key
        // Lazy so the job is in [friendsJobs] before it can run or complete; a
        // `clear()` on the next frame must find and cancel it.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val thisJob = coroutineContext[Job]
            try {
                repositoryResult {
                    // Forced only when this is a refresh of an answer we already have.
                    // The repository caches this query for the reader's own list
                    // interval, which can be longer than this store's ten minutes - and
                    // without the bypass the "refresh" would be handed back the very
                    // list it is replacing, for up to that interval.
                    repository.getMediaFriends(mediaId, mediaType, forceRefresh = stale)
                }.onSuccess { list ->
                    // Dropped when the store was cleared while this was on the wire,
                    // because the answer belongs to a session that has ended - see
                    // [generation] for what filing it anyway showed the next reader.
                    if (startedAtGeneration == this@MediaDetailStore.generation) {
                        friendsCache[key] = list
                        friendsFetchedAt[key] = now()
                        pruneFriendsFetchedAtToCache()
                        publishFriends(key, list)
                    }
                }
                // A failed friends load draws no card: see above.
            } finally {
                // A cleared request can finish after a new request for the same key
                // starts; only its own generation may clear the new loading marker.
                if (friendsInFlight[key] == startedAtGeneration) {
                    friendsInFlight.remove(key)
                    // Only a fetch that claimed the spinner may clear it; a
                    // background refresh never added this key, and re-assigning the
                    // set anyway would emit a state change on every refresh.
                    if (!stale) _friendsLoading.value = _friendsLoading.value - key
                }
                if (friendsJobs[key] == thisJob) friendsJobs.remove(key)
            }
        }
        friendsJobs[key] = job
        job.start()
    }

    /**
     * Drops timestamps for entries the LRU has already evicted.
     *
     * The old trim removed the *oldest timestamp* whenever the timestamp map
     * exceeded the bound. LRU membership and fetch age are different orders: after
     * re-opening an old-but-still-cached title, the oldest timestamp belonged to
     * that title, while the cache had evicted some other, newer fetch. Removing it
     * made a cached entry read as never fetched and re-requested it on the next
     * open. Keeping timestamps only for live cache keys avoids both stale entries
     * and that false miss.
     */
    private fun pruneFetchedAtToCache() {
        fetchedAt.keys.retainAll(cache.keys)
    }

    private fun pruneFriendsFetchedAtToCache() {
        friendsFetchedAt.keys.retainAll(friendsCache.keys)
    }

    /**
     * The node already fetched for this title, if any, without starting a request.
     *
     * Namespaced for the same reason [load] is - see [cache]. A card reading this
     * for a manga must not be answered out of the anime's entry when the two share
     * an id, because the fold it performs is invisible: the card just quietly keeps
     * rendering the other title's synopsis.
     */
    fun cached(mediaId: Int, mediaType: String? = null): MediaNode? =
        cache[cacheKey(mediaId, mediaType)]

    /**
     * Fetches the synopsis, banner and studio for one entry.
     *
     * These are the fields the list query leaves out on purpose: they are only
     * ever rendered for the entry a user opens, and asking AniList for them
     * across every relation node is what makes it return HTTP 500 on large
     * accounts. [cached] answers a re-open without repeating that request.
     */
    fun load(mediaId: Int, mediaType: String? = null) {
        val key = cacheKey(mediaId, mediaType)
        val cached = cache[key]
        cached?.let { known ->
            // Keep cached details visible immediately. Once they are ten minutes old,
            // continue below and refresh in the background rather than treating the
            // first successful fetch as valid for the whole session.
            publish(key, known)
            val lastFetch = fetchedAt[key] ?: 0L
            if (now() - lastFetch < DETAIL_REFRESH_INTERVAL_MILLIS) return
        }
        // Demo data is already complete, and there is no session to fetch with.
        //
        // The in-flight guard is keyed the same way [cache] is. It used to be a
        // `Set<Int>`, which meant a second open for a *different* namespace sharing
        // an id was dropped as "already loading" while the first was in flight - so
        // opening `manga/1` and then, before it landed, `anime/1`, silently kept
        // the manga's detail for both. The same collision as everywhere else here,
        // in the one place that decides whether a fetch happens at all.
        if (isDemo || key in detailInFlight) return

        // A stale cache entry was already published above, so this fetch is a
        // background refresh: the sheet has content to draw and must not flash a
        // loading spinner over it. The in-flight guard still prevents a second
        // concurrent refresh for the same title.
        val backgroundRefresh = cached != null
        val startedAtGeneration = generation
        detailInFlight[key] = startedAtGeneration
        // The spinner set is read by screens as `media.mediaCoverKey`, which treats
        // an absent type as ANIME. Filing a typeless summary under UNSPECIFIED meant
        // the fetch ran and no skeleton ever appeared for it.
        val screenKey = screenLoadingKey(key)
        if (!backgroundRefresh) _loading.value = _loading.value + screenKey
        // Lazy for the same reason as the friends job: insert into [detailJobs]
        // before it has any chance to finish, so [clear] can cancel it.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val thisJob = coroutineContext[Job]
            try {
                // A repository that throws rather than returning a classified
                // failure used to escape this launch: the `finally` below ran,
                // and then the exception reached the thread's handler and closed
                // the app *while the detail sheet was opening*. `repositoryResult`
                // turns it into the failure this code already swallows, which is
                // the behaviour the sheet was designed around - it keeps drawing
                // the summary it already had.
                repositoryResult {
                    repository.getMediaDetail(mediaId, mediaType)
                }.onSuccess { detail ->
                    // Written only if the store has not been cleared since the
                    // request went out - see [generation]. The `finally` below still
                    // cleans up either way.
                    if (startedAtGeneration == this@MediaDetailStore.generation) {
                        cache[key] = detail
                        fetchedAt[key] = now()
                        pruneFetchedAtToCache()
                        publish(key, detail)
                        // The host's fold is a callback, and `onSuccess` rethrows
                        // anything its lambda throws - so a listener that fails would
                        // still have taken the fetch, and the launch, with it. The
                        // detail is already published at this point; what the host
                        // does with it is its own problem.
                        try {
                            onLoaded?.invoke(key, detail)
                        } catch (_: Exception) {
                            // Deliberately swallowed: see above.
                        }
                    }
                }
                // A failed detail load is not worth interrupting the user over:
                // the sheet shows what the summary query already had.
            } finally {
                // A cleared request can finish after a new request for the same
                // key starts; only its own generation may remove the new marker
                // or clear the spinner the new request claimed.
                if (detailInFlight[key] == startedAtGeneration) {
                    detailInFlight.remove(key)
                    // A background refresh never claimed the loading indicator;
                    // only a fetch that had no cached detail to show did. Keep the
                    // marker while another request still maps to the same screen key.
                    if (!backgroundRefresh &&
                        detailInFlight.keys.none { screenLoadingKey(it) == screenKey }
                    ) {
                        _loading.value = _loading.value - screenKey
                    }
                }
                if (detailJobs[key] == thisJob) detailJobs.remove(key)
            }
        }
        detailJobs[key] = job
        job.start()
    }

    /**
     * One place that turns a caller's id and type into a cache key.
     *
     * Two call sites ([load] and [cached]) and a shared [cache] between them: written
     * out twice, the two could disagree about an absent type or a casing and the
     * cache would then miss on a title it already held, spending a second request
     * to re-fetch what it had. `MediaCoverKey` normalises in its constructor now,
     * so this is one call rather than a second spelling of the same rule.
     */
    private fun cacheKey(mediaId: Int, mediaType: String?): MediaCoverKey =
        MediaCoverKey(mediaType ?: UNSPECIFIED, mediaId)

    /** The key screens look the spinner up by: absent type reads as ANIME, like [com.anisequel.data.model.mediaCoverKey]. */
    private fun screenLoadingKey(key: MediaCoverKey): MediaCoverKey =
        if (key.type == MediaCoverKey.UNSPECIFIED) MediaCoverKey("ANIME", key.id) else key

    /**
     * The key a friends row is filed under.
     *
     * Kept apart from [cacheKey] because the two maps have different readers. The
     * detail map is looked up by [MediaDetailStore.cached], which may legitimately
     * be asked about a summary that does not know its type; the friends map is
     * looked up by the card as `media.mediaCoverKey`, and that property has always
     * treated an absent type as ANIME. Filing friends under UNSPECIFIED made those
     * two answers disagree, so the request completed and the card stayed empty.
     */
    private fun friendsKey(mediaId: Int, mediaType: String?): MediaCoverKey =
        MediaCoverKey(mediaType ?: "ANIME", mediaId)

    /**
     * Bumped by [clear] and checked by every launch before it writes back.
     *
     * Without it a fetch that started before the clear lands after it and re-files
     * its answer in the cache the clear emptied. For the detail half that is merely a
     * stale card; for `friends` it is the previous account's friend list filed under
     * one title, because the query is `isFollowing`-scoped and therefore
     * viewer-scoped - the sheet reopened after a sign-out then reads other people's
     * watching history back out of [friendsCache] for the rest of the session. The
     * repository settles the same question with `listEpoch`; this store needed its
     * own copy of that answer.
     */
    @Volatile
    private var generation = 0

    /** Drops the cache and cancels its in-flight loads; called when the account changes. */
    fun clear() {
        // Before anything is emptied, so a launch that observes the new value can
        // never write into the cache this call is clearing.
        generation++
        val jobsToCancel = detailJobs.values.toList() + friendsJobs.values.toList()
        detailJobs.clear()
        friendsJobs.clear()
        cache.clear()
        fetchedAt.clear()
        // Cleared rather than left to drain: a launch that is still in flight for a
        // collection that no longer exists has nothing to fold its answer into, and
        // leaving it would keep a spinner turning over a list the reader has left.
        detailInFlight.clear()
        published.clear()
        _details.value = emptyMap()
        _loading.value = emptySet()
        friendsCache.clear()
        friendsFetchedAt.clear()
        friendsInFlight.clear()
        publishedFriends.clear()
        _friendsLoading.value = emptySet()
        _friends.value = emptyMap()
        // Cancelled after the maps are emptied so their `finally` blocks see that
        // they no longer own a marker and cannot touch a new request's state.
        jobsToCancel.forEach { it.cancel() }
    }

    /**
     * Internal rather than private so `MediaDetailNamespacingTest` can name the
     * bound it asserts instead of repeating the literal - raising the cap should
     * change the test's arithmetic, not its meaning.
     */
    internal companion object {
        /**
         * The bound on both detail caches: the namespaced fetch cache and the
         * published map the screens read.
         */
        const val MAX_ENTRIES = 250

        /** A detail page refreshes live data at most once every ten minutes while open. */
        const val DETAIL_REFRESH_INTERVAL_MILLIS = 10 * 60_000L

        /**
         * The cache namespace for a title fetched without a known type.
         *
         * AniList's `MediaType` enum has only ANIME and MANGA, so this app-private
         * spelling can never be produced by a real node and can never be served to
         * a caller that asked for one of the real types.
         */
        const val UNSPECIFIED = "UNSPECIFIED"
    }
}
