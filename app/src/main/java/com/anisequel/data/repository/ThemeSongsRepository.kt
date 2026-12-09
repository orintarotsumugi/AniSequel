package com.anisequel.data.repository

import android.content.Context
import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.sortedForDisplay
import com.anisequel.data.network.AnimeThemesApi
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.util.Locale

/**
 * What one request to AnimeThemes produced.
 *
 * A failed request is not an empty answer. The service returning no themes
 * for an AniList id is a real answer with a seven-day cache; a timeout, a
 * 5xx or a rejected GraphQL query is not, and caching it would hide the
 * rail for the rest of the window. The repository therefore keeps the two
 * apart, and a failure *with* cached data is its own answer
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
        val refreshFailed: Boolean = false
    ) : ThemeSongsFetch

    data object Failure : ThemeSongsFetch
}

/** Whether this answer is still inside its freshness window at [nowMillis]. */
internal fun ThemeSongsFetch.Success.isFreshAt(nowMillis: Long): Boolean =
    nowMillis - storedAtMillis <= ThemeSongsRepository.FRESH_TTL_MILLIS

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

    private val inFlight = mutableMapOf<MediaCoverKey, Deferred<List<AnimeTheme>>>()

    /**
     * An id *and* the namespace it belongs to, because a bare id is not an
     * identity. AniList numbers anime and manga independently, so `anime/7`
     * and `manga/7` are two different shows — the same fact [MediaCoverKey]
     * exists to record. Keyed on the id alone, the manga visited first
     * filed its answer under the number and the anime then read that back.
     */
    private fun cacheKey(mediaId: Int, mediaType: String?): MediaCoverKey =
        MediaCoverKey(type = mediaType?.uppercase(Locale.ROOT).orEmpty(), id = mediaId)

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
        memory(key)?.let { return it.toSuccess() }
        val stored = store?.read(
            kind = DISK_KIND,
            key = diskKey(key),
            type = ThemeSongsCacheEntry::class.java,
            // Long.MAX_VALUE: the store returns the write time and lets this
            // repository decide freshness; expiring here would delete the
            // very entry stale-while-revalidate exists to serve.
            ttlMillis = Long.MAX_VALUE
        ) ?: return null
        val cached = Cached(stored.value.themes.sortedForDisplay(), stored.storedAtMillis)
        synchronized(cache) { cache[key] = cached }
        return cached.toSuccess()
    }

    /**
     * The themes for one title, distinguishing "none listed" from "could
     * not ask", and fresh from stale.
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
     */
    internal suspend fun load(
        mediaId: Int,
        mediaType: String?,
        forceRefresh: Boolean = false
    ): ThemeSongsFetch {
        // AnimeThemes is an *anime* database keyed by AniList id. Manga carry
        // no themes, and their ids occupy a separate AniList namespace, so
        // asking for `manga/7` could return `anime/7`'s songs and print them
        // under a manga. Refuse before spending the request, not after.
        if (!themeSongsEligible(mediaType)) {
            return ThemeSongsFetch.Success(emptyList(), nowMillis(), isStale = false)
        }
        val key = cacheKey(mediaId, mediaType)
        val existing = cached(mediaId, mediaType)
        if (!forceRefresh && existing != null && existing.isFreshAt(nowMillis())) {
            return existing
        }

        val shared = synchronized(inFlight) {
            inFlight.getOrPut(key) {
                scope.async { api.themes(mediaId) }
            }
        }
        val fetched = try {
            shared.await()
        } catch (cancelled: CancellationException) {
            // Leaving the page cancels this caller; the shared fetch keeps
            // running for any other surface waiting on the same title.
            throw cancelled
        } catch (e: Exception) {
            synchronized(inFlight) { if (inFlight[key] === shared) inFlight.remove(key) }
            return existing?.copy(refreshFailed = true) ?: ThemeSongsFetch.Failure
        }
        synchronized(inFlight) { if (inFlight[key] === shared) inFlight.remove(key) }

        val storedAt = nowMillis()
        val sorted = fetched.sortedForDisplay()
        synchronized(cache) { cache[key] = Cached(sorted, storedAt) }
        store?.write(
            kind = DISK_KIND,
            key = diskKey(key),
            type = ThemeSongsCacheEntry::class.java,
            value = ThemeSongsCacheEntry(sorted),
            storedAtMillis = storedAt
        )
        return ThemeSongsFetch.Success(sorted, storedAt, isStale = false)
    }

    private fun memory(key: MediaCoverKey): Cached? = synchronized(cache) { cache[key] }

    private fun Cached.toSuccess(): ThemeSongsFetch.Success =
        ThemeSongsFetch.Success(
            themes = themes,
            storedAtMillis = storedAtMillis,
            isStale = nowMillis() - storedAtMillis > FRESH_TTL_MILLIS
        )

    companion object {
        /** Seven days: new openings appear on the scale of a broadcast season, and unlisted titles stop costing a request per visit. */
        const val FRESH_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000

        const val MAX_ENTRIES = 64

        /** The SnapshotStore kind (its file) holding theme caches. */
        const val DISK_KIND = "theme_songs"
    }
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
                store = AniListSnapshots.of(context.applicationContext)
            ).also { instance = it }
        }
}
