package com.anisequel.data.repository

import android.content.Context
import com.anisequel.data.diagnostics.AnimeThemesStats
import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.sortedForDisplay
import com.anisequel.data.network.AnimeThemesAnswer
import com.anisequel.data.network.AnimeThemesApi
import com.anisequel.data.network.AnimeThemesFetchOutcome
import com.anisequel.data.network.AnimeThemesFetchReport
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/**
 * What one request to AnimeThemes produced.
 *
 * A failed request is not an empty answer. The service returning no themes
 * for an AniList id is a real answer with a seven-day cache; a timeout, a
 * 5xx or a rejected GraphQL query is not, and caching it would hide the
 * rail for the rest of the window. The repository therefore keeps the two
 * apart. The same goes for a *partial* answer - themes arrived with
 * errors that may have swallowed more: it is shown flagged
 * ([Success.isPartial]) when nothing complete precedes it, discarded over
 * a complete cache, and never filed, so the seven-day entry is always an
 * answer the service actually finished giving. And a failure *with*
 * cached data is its own answer
 * ([Success.refreshFailed]): the reader keeps the themes they had, and the
 * page can say the refresh did not land instead of swapping a working rail
 * for an error.
 */
internal sealed interface ThemeSongsFetch {
    data class Success(
        val themes: List<AnimeTheme>,
        /** When this answer was fetched from the service, cache or network alike. */
        val storedAtMillis: Long,
        /** True when the answer is past its freshness window (served while revalidating, or kept after a failed refresh). */
        val isStale: Boolean,
        /** True when a revalidation was attempted and failed; [themes] is the previous answer. */
        val refreshFailed: Boolean = false,
        /**
         * True when this answer arrived with GraphQL errors the client
         * cannot prove optional: the themes are real but the list may be
         * missing entries the errors swallowed. Shown, never cached as
         * authoritative (see the repository's partial policy).
         */
        val isPartial: Boolean = false
    ) : ThemeSongsFetch

    data object Failure : ThemeSongsFetch
}

/** Whether this answer is still inside its freshness window at [nowMillis]. */
internal fun ThemeSongsFetch.Success.isFreshAt(nowMillis: Long): Boolean =
    !isCacheEntryExpired(nowMillis, storedAtMillis, ThemeSongsRepository.FRESH_TTL_MILLIS)

/**
 * Whether AnimeThemes can answer for this AniList namespace.
 *
 * `null` stays eligible: a list summary often opens before its type arrives,
 * and the detail's poster fill is a cache hit rather than a second request.
 * An explicit MANGA is the only answer that is certainly not anime data.
 */
internal fun themeSongsEligible(mediaType: String?): Boolean =
    !mediaType.equals("MANGA", ignoreCase = true)

/**
 * The disk payload for one title's themes.
 *
 * The hierarchy itself, serialized by Moshi codegen: [SnapshotStore] keeps
 * the payload as an opaque JSON string under its own schema/format guard,
 * so an entry today's models cannot read is a miss and is dropped by the
 * store — the intentional invalidation the rebuild needs, since the old
 * flat model was never written to disk at all (there is nothing to migrate;
 * the memory cache of the previous build died with its process).
 */
@JsonClass(generateAdapter = true)
internal data class ThemeSongsCacheEntry(
    val themes: List<AnimeTheme> = emptyList()
)

/**
 * One title's themes, kept across the session and across launches.
 *
 * ## Why this is cached at all
 *
 * Opening a title is the app's most repeated gesture: the same themes are
 * opened from the dashboard, the library, a profile's favourites and again
 * when the reader comes back from a relation. AnimeThemes is a free,
 * volunteer-run service, and this is the one request the app makes that
 * does not come out of AniList's own budget — so a repeat visit must not
 * spend another one.
 *
 * ## Two tiers, both the house ones
 *
 * Memory (an LRU of the titles a session visits) in front of
 * [SnapshotStore] on disk, the same store the profile and list snapshots
 * use. The app has no Room database — that absence is a recorded decision,
 * guarded in the build — and a JSON snapshot in private storage is what
 * every other cache here already is. A title opened cold renders from disk
 * immediately; process death stops costing a request per title.
 *
 * ## Freshness: seven days, empty included
 *
 * A theme set changes when a show airs a new opening — days to weeks. The
 * previous cache kept hits for a day and *successful empties* for ten
 * minutes; the empty window was the expensive one, because most titles
 * have no themes listed and every visit re-asked a volunteer service about
 * them. An empty answer from a resolved AniList mapping is a real answer
 * ("listed, with none"), so it now shares the seven-day window. What stays
 * uncached is failure: [ThemeSongsFetch.Failure] is never stored.
 *
 * ## Stale is served, then refreshed
 *
 * Past the window the cached answer is returned as stale rather than
 * blocking the page on a re-fetch, and [load] revalidates: success
 * replaces it, failure keeps it with [ThemeSongsFetch.Success.refreshFailed]
 * set. Simultaneous loads for one title share one request
 * ([inFlight]) — two surfaces opening the same title at once must not
 * spend two.
 */
class ThemeSongsRepository(
    private val api: AnimeThemesApi = AnimeThemesApi(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
    /** The disk tier, or null in tests that only exercise memory and network. */
    private val store: SnapshotStore? = null
) {

    private data class Cached(val themes: List<AnimeTheme>, val storedAtMillis: Long)

    /** Owns the shared fetches; supervisor so one title's failure cannot cancel another's. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val inFlight = mutableMapOf<MediaCoverKey, Deferred<AnimeThemesAnswer>>()

    /**
     * Serialises disk writes and remembers the newest persisted stamp per
     * title, so a slow write of an older answer can never land after - and
     * overwrite - a newer one. Writes are launched, not awaited (see
     * [persistAsync]); this lock is what keeps launch order from becoming
     * write order.
     */
    private val persistMutex = Mutex()
    private val lastPersistedAt = mutableMapOf<MediaCoverKey, Long>()

    /** Writes launched but not yet landed; joined by [awaitPendingWrites]. */
    private val pendingWrites = mutableSetOf<Job>()

    /**
     * An id *and* the namespace it belongs to, because a bare id is not an
     * identity. AniList numbers anime and manga independently, so `anime/7`
     * and `manga/7` are two different shows — the same fact [MediaCoverKey]
     * exists to record. Keyed on the id alone, the manga visited first
     * filed its answer under the number and the anime then read that back.
     *
     * A missing type is the anime namespace, matching
     * [com.anisequel.data.model.namespaceKey] and
     * [com.anisequel.data.model.mediaCoverKey]: a list summary often opens
     * before its type arrives, and the detail's own node must find the
     * summary's answer, not file a second one. This key used to pass the
     * raw nullable type along, so `null` normalised inside [MediaCoverKey]
     * to its `UNSPECIFIED` sentinel while a complete node keyed as `ANIME`
     * - two identities, two disk entries and two in-flight slots for one
     * anime, and the summary's fetch invisible to the detail. Null and
     * blank now mean ANIME here. An explicit MANGA keeps its namespace
     * (and never reaches the network - see [themeSongsEligible]); an
     * exotic non-blank type keeps its own, as it always has, and cannot
     * collide with the anime entry.
     *
     * Entries filed under the old `UNSPECIFIED` disk key are orphaned by
     * this change, not migrated: they expire from the file by size and
     * the app-version format tag, and the one title that had them simply
     * fetches once under its true key.
     */
    private fun cacheKey(mediaId: Int, mediaType: String?): MediaCoverKey =
        MediaCoverKey(
            type = if (mediaType.isNullOrBlank()) "ANIME" else mediaType.uppercase(Locale.ROOT),
            id = mediaId
        )

    private fun diskKey(key: MediaCoverKey): String = "${key.type}/${key.id}"

    /**
     * Small, because this is a section rather than a library: the working
     * set is the handful of titles a session visits, and an LRU keeps a
     * long scroll through a studio page from holding every one of them.
     * Eviction only costs memory — the disk tier still has the entry.
     */
    private val cache = object : LinkedHashMap<MediaCoverKey, Cached>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<MediaCoverKey, Cached>
        ): Boolean = size > MAX_ENTRIES
    }

    /**
     * The cached answer for one title without touching the network — memory
     * first, disk second (promoted to memory on the way through) — or null
     * when neither tier has one. Freshness is the caller's to judge from
     * [ThemeSongsFetch.Success.isStale]; this never drops a stale entry,
     * because stale-while-revalidate needs it.
     */
    internal suspend fun cached(mediaId: Int, mediaType: String?): ThemeSongsFetch.Success? {
        if (!themeSongsEligible(mediaType)) return null
        val key = cacheKey(mediaId, mediaType)
        memory(key)?.let {
            AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.MEMORY)
            return it.toSuccess()
        }
        val readStartedAt = nowMillis()
        val stored = store?.read(
            kind = DISK_KIND,
            key = diskKey(key),
            type = ThemeSongsCacheEntry::class.java,
            // Long.MAX_VALUE: the store returns the write time and lets this
            // repository decide freshness; expiring here would delete the
            // very entry stale-while-revalidate exists to serve.
            ttlMillis = Long.MAX_VALUE
        ) ?: return null
        AnimeThemesStats.recordCacheHit(AnimeThemesStats.CacheSource.DISK)
        AnimeThemesStats.recordDiskRead(nowMillis() - readStartedAt)
        val cached = Cached(stored.value.themes.sortedForDisplay(), stored.storedAtMillis)
        synchronized(cache) { cache[key] = cached }
        return cached.toSuccess()
    }

    /**
     * The themes for one title, distinguishing "none listed" from "could
     * not ask", complete from partial, and fresh from stale.
     *
     * - Fresh cache (either tier): returned as-is, no request.
     * - Stale cache: returned *after* a revalidation attempt — success
     *   replaces it, failure keeps it flagged [ThemeSongsFetch.Success.refreshFailed].
     *   (The composable layer reads [cached] first for the instant paint
     *   and calls this to revalidate; [load] alone still resolves to the
     *   freshest answer it can get.)
     * - No cache: one network request. Failure is [ThemeSongsFetch.Failure],
     *   never stored.
     * - [forceRefresh] skips the freshness check: the reader's retry.
     *
     * Simultaneous calls for the same title share one request. Cancellation
     * of one caller does not cancel the shared fetch for the others.
     *
     * A complete answer is returned the moment it lands in memory; the
     * disk write trails behind it ([persistAsync]) instead of holding the
     * rail hostage to a whole-file rewrite. A partial answer is never
     * cached and never replaces a complete one (see [loadAfterCacheRead]).
     */
    internal suspend fun load(
        mediaId: Int,
        mediaType: String?,
        forceRefresh: Boolean = false
    ): ThemeSongsFetch = loadAfterCacheRead(
        mediaId = mediaId,
        mediaType = mediaType,
        forceRefresh = forceRefresh,
        knownCached = cached(mediaId, mediaType)
    )

    /**
     * [load] for a caller that has already read [cached] for the instant
     * paint: the answer it read is the cache snapshot, so the repository
     * does not pay a second lookup to learn what the page already knows.
     * (The duplicate was cheap after the store's per-kind in-memory file,
     * but it was still a lock, a map and a freshness decision made twice
     * per page open - and the two reads could disagree across a concurrent
     * fill, with the second quietly fresher than the paint. One snapshot,
     * one decision.)
     *
     * Partial policy, exactly: a partial answer never overwrites a cached
     * complete one (the complete answer is kept and flagged
     * [ThemeSongsFetch.Success.refreshFailed]) and is never itself cached,
     * in either tier, at any freshness. With nothing cached, a partial
     * answer that carries themes is shown flagged
     * [ThemeSongsFetch.Success.isPartial]; a partial with no usable themes
     * is a [ThemeSongsFetch.Failure], because there is nothing honest to
     * show and the reader's retry is the correct next step.
     */
    internal suspend fun loadAfterCacheRead(
        mediaId: Int,
        mediaType: String?,
        forceRefresh: Boolean,
        knownCached: ThemeSongsFetch.Success?
    ): ThemeSongsFetch {
        // AnimeThemes is an *anime* database keyed by AniList id. Manga carry
        // no themes, and their ids occupy a separate AniList namespace, so
        // asking for `manga/7` could return `anime/7`'s songs and print them
        // under a manga. Refuse before spending the request, not after.
        if (!themeSongsEligible(mediaType)) {
            return ThemeSongsFetch.Success(emptyList(), nowMillis(), isStale = false)
        }
        val key = cacheKey(mediaId, mediaType)
        val existing = knownCached
        if (!forceRefresh && existing != null && existing.isFreshAt(nowMillis())) {
            return existing
        }

        val shared = synchronized(inFlight) {
            inFlight.getOrPut(key) {
                // Lazy so the completion cleanup is attached after the deferred is
                // in the map: a caller cancelled while awaiting used to skip the
                // post-await removal, leaving a finished/failed fetch in flight
                // forever and defeating a later forceRefresh.
                scope.async(start = CoroutineStart.LAZY) { api.themes(mediaId) }.also { created ->
                    created.invokeOnCompletion { removeInFlight(key, created) }
                    created.start()
                }
            }
        }
        val fetched = try {
            shared.await()
        } catch (cancelled: CancellationException) {
            // Leaving the page cancels this caller; the shared fetch keeps
            // running for any other surface waiting on the same title.
            throw cancelled
        } catch (e: Exception) {
            removeInFlight(key, shared)
            return existing?.copy(refreshFailed = true) ?: ThemeSongsFetch.Failure
        }
        // The completion handler also removes it, but that handler can run on
        // the fetch thread after this caller has already resumed and started a
        // second load; removing here makes the completed entry invisible to
        // that next call.
        removeInFlight(key, shared)

        val storedAt = nowMillis()
        return when (fetched) {
            is AnimeThemesAnswer.Complete -> {
                val sorted = fetched.themes.sortedForDisplay()
                synchronized(cache) { cache[key] = Cached(sorted, storedAt) }
                // Memory first, disk behind: the reader gets the themes now
                // and the file catches up off the critical path. A failed
                // write costs the next launch a fetch, never this screen
                // its answer.
                persistAsync(key, sorted, storedAt)
                ThemeSongsFetch.Success(sorted, storedAt, isStale = false)
            }
            is AnimeThemesAnswer.Partial -> {
                // Never authoritative: a previous complete answer stays
                // exactly as it was, and a partial is not filed anywhere.
                // The next visit asks again - a partial that hardened into
                // a seven-day cache entry is the failure this policy
                // exists to prevent.
                if (existing != null) {
                    existing.copy(refreshFailed = true)
                } else {
                    val sorted = fetched.themes.sortedForDisplay()
                    if (sorted.isEmpty()) {
                        ThemeSongsFetch.Failure
                    } else {
                        ThemeSongsFetch.Success(
                            themes = sorted,
                            storedAtMillis = storedAt,
                            isStale = true,
                            isPartial = true
                        )
                    }
                }
            }
        }
    }

    /**
     * Writes one complete answer to the disk tier behind the scenes.
     *
     * Launched, not awaited: [loadAfterCacheRead] has already put the
     * answer in memory and returned it, and a whole-file rewrite under the
     * store's lock must not delay the rail to say so. Ordering is guarded
     * twice: writes serialise on [persistMutex], and a write whose stamp is
     * older than the newest already persisted for the title is skipped, so
     * launch order can never resurrect a superseded answer. A failed write
     * is recorded for diagnostics and otherwise silent - the in-memory
     * answer the reader is looking at is unaffected either way.
     */
    private fun persistAsync(key: MediaCoverKey, themes: List<AnimeTheme>, storedAt: Long) {
        val store = store ?: return
        val job = scope.launch {
            persistMutex.withLock {
                if (storedAt < (lastPersistedAt[key] ?: Long.MIN_VALUE)) {
                    return@withLock
                }
                val startedAt = nowMillis()
                try {
                    store.write(
                        kind = DISK_KIND,
                        key = diskKey(key),
                        type = ThemeSongsCacheEntry::class.java,
                        value = ThemeSongsCacheEntry(themes),
                        storedAtMillis = storedAt
                    )
                    lastPersistedAt[key] = storedAt
                    AnimeThemesStats.recordCacheWrite(
                        success = true,
                        durationMillis = nowMillis() - startedAt
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    AnimeThemesStats.recordCacheWrite(
                        success = false,
                        durationMillis = nowMillis() - startedAt
                    )
                }
            }
        }
        synchronized(pendingWrites) { pendingWrites.add(job) }
        job.invokeOnCompletion {
            synchronized(pendingWrites) { pendingWrites.remove(job) }
        }
    }

    /**
     * Waits until every launched disk write has landed.
     *
     * Exists for tests - and for any future caller that must know the disk
     * tier holds the answer before it relies on a fresh repository seeing
     * it. Production never waits: the write trails the answer it persists
     * by design, and joining it here would re-impose the delay
     * [persistAsync] removed.
     */
    internal suspend fun awaitPendingWrites() {
        synchronized(pendingWrites) { pendingWrites.toList() }.forEach { it.join() }
    }

    private fun removeInFlight(key: MediaCoverKey, deferred: Deferred<AnimeThemesAnswer>) {
        synchronized(inFlight) {
            if (inFlight[key] === deferred) inFlight.remove(key)
        }
    }

    private fun memory(key: MediaCoverKey): Cached? = synchronized(cache) { cache[key] }

    private fun Cached.toSuccess(): ThemeSongsFetch.Success =
        ThemeSongsFetch.Success(
            themes = themes,
            storedAtMillis = storedAtMillis,
            isStale = isCacheEntryExpired(nowMillis(), storedAtMillis, FRESH_TTL_MILLIS)
        )

    companion object {
        /** Seven days: new openings appear on the scale of a broadcast season, and unlisted titles stop costing a request per visit. */
        const val FRESH_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000

        const val MAX_ENTRIES = 64

        /** The SnapshotStore kind (its file) holding theme caches. */
        const val DISK_KIND = "theme_songs"
    }
}

/**
 * Forwards one API call's wire facts to the diagnostics counters.
 *
 * The counters self-gate on the diagnostics switch, so this runs on every
 * production fetch and records only under consent - and carries no title
 * id or content either way (see [AnimeThemesStats]).
 */
private fun reportAnimeThemesFetch(report: AnimeThemesFetchReport) {
    AnimeThemesStats.recordFetch(
        outcome = when (report.outcome) {
            AnimeThemesFetchOutcome.COMPLETE -> AnimeThemesStats.Outcome.COMPLETE
            AnimeThemesFetchOutcome.PARTIAL -> AnimeThemesStats.Outcome.PARTIAL
            AnimeThemesFetchOutcome.FAILED_PERMANENT ->
                AnimeThemesStats.Outcome.FAILED_PERMANENT
            AnimeThemesFetchOutcome.FAILED_TRANSIENT ->
                AnimeThemesStats.Outcome.FAILED_TRANSIENT
        },
        attempts = report.attempts,
        httpCode = report.httpCode,
        responseBytes = report.responseBytes,
        durationMillis = report.durationMillis
    )
}

/** The one repository for this process. See [ThemeSongsRepository] for why. */
object AniThemes {

    @Volatile
    private var instance: ThemeSongsRepository? = null

    /**
     * The repository with its disk tier attached. The context is only used
     * to derive the application-scoped snapshot directory, never retained.
     */
    fun repository(context: Context): ThemeSongsRepository =
        instance ?: synchronized(this) {
            instance ?: ThemeSongsRepository(
                api = AnimeThemesApi(reportFetch = ::reportAnimeThemesFetch),
                store = AniListSnapshots.of(context.applicationContext)
            ).also { instance = it }
        }
}
