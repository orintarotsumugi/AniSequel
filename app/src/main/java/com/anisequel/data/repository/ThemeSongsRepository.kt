package com.anisequel.data.repository

import com.anisequel.data.model.MediaCoverKey
import com.anisequel.data.model.ThemeSong
import com.anisequel.data.network.AnimeThemesApi
import java.util.Locale

/**
 * What one request to AnimeThemes produced.
 *
 * A failed request is not an empty answer. The service returning no themes for an
 * AniList id is a real answer with a ten-minute cache; a timeout, a 5xx or a body
 * that is not the documented JSON is not, and caching it would hide the rail for
 * the rest of the window. The repository therefore keeps the two apart and the
 * page can offer the one thing a failure allows: ask again.
 */
internal sealed interface ThemeSongsFetch {
    data class Success(val songs: List<ThemeSong>) : ThemeSongsFetch
    data object Failure : ThemeSongsFetch
}

/**
 * Whether AnimeThemes can answer for this AniList namespace.
 *
 * `null` stays eligible: a list summary often opens before its type arrives, and
 * the detail's poster fill is a cache hit rather than a second request. An
 * explicit MANGA is the only answer that is certainly not anime data.
 */
internal fun themeSongsEligible(mediaType: String?): Boolean =
    !mediaType.equals("MANGA", ignoreCase = true)

/**
 * The title page's openings and endings, kept for a session.
 *
 * ## Why this is cached at all
 *
 * Opening a title is the app's most repeated gesture: the same twelve cards are
 * opened from the dashboard, the library, a profile's favourites, a studio page,
 * and again when the reader comes back from a relation. AnimeThemes is a free,
 * volunteer-run service with a 90-requests-a-minute limit, and this is the one
 * request the app makes that does not come out of AniList's own budget - so the
 * second visit to a title must not spend another one.
 *
 * A theme set changes when a show airs a new opening, which is a scale of days, so
 * a day-long window is short enough to pick that up and long enough that a session
 * costs one request per title.
 *
 * ## The empty answer is cached too, but briefly - and a failure not at all
 *
 * Most of AnimeThemes' catalogue has no themes for a given AniList id (short
 * specials, films, titles nobody has contributed yet). Answering that from memory
 * is the difference between a section that costs nothing and one that hits the
 * service every time the page opens, so a successful empty answer is kept for
 * [MISS_TTL_MILLIS]: long enough to absorb a re-open or a rotation, short enough
 * that a title that gains an ending is not showing a stale count for long.
 *
 * A failed request is not an empty answer, and it is not stored. It used to be:
 * the API caught everything and returned an empty list, and this cache filed that
 * under 'AnimeThemes has none' for ten minutes, so the rail's retry could not
 * leave the device and a timed-out request looked exactly like a gap in the
 * catalogue. [ThemeSongsFetch.Failure] is carried up to the page instead.
 */
class ThemeSongsRepository(
    private val api: AnimeThemesApi = AnimeThemesApi(),
    private val nowMillis: () -> Long = System::currentTimeMillis
) {

    private data class Cached(val songs: List<ThemeSong>, val storedAtMillis: Long)

    /**
     * An id *and* the namespace it belongs to, because a bare id is not an identity.
     *
     * AniList numbers anime and manga independently, so `anime/7` and `manga/7` are
     * two different shows - the same fact [MediaCoverKey] exists to record, and the
     * reason a reader walking a source relation crosses the two namespaces. Keyed on
     * the id alone, the manga visited first filed its answer under the number and the
     * anime then read that back: an empty answer cached for the whole miss window is a
     * title page whose Openings & Endings row simply is not there, and nothing says it
     * was never asked.
     */
    private fun cacheKey(mediaId: Int, mediaType: String?): MediaCoverKey =
        MediaCoverKey(type = mediaType?.uppercase(Locale.ROOT).orEmpty(), id = mediaId)

    /**
     * Small, because this is a section rather than a library: the working set is
     * the handful of titles a session visits, and an LRU keeps a long scroll
     * through a studio page from holding every one of them.
     */
    private val cache = object : LinkedHashMap<MediaCoverKey, Cached>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<MediaCoverKey, Cached>
        ): Boolean = size > MAX_ENTRIES
    }

    /**
     * The themes for one title, distinguishing "none listed" from "could not ask".
     *
     * The request runs on the API's IO dispatcher, so this suspends rather than
     * blocking a composition. A failure is returned rather than thrown: the rail is
     * optional, and a title page that crashed because a third party timed out would
     * be a worse answer than a section with a retry in it.
     */
    internal suspend fun load(
        mediaId: Int,
        mediaType: String?,
        artworkUrl: String?
    ): ThemeSongsFetch {
        // AnimeThemes is an *anime* database keyed by AniList id. Manga carry no
        // openings or endings, and their ids occupy a separate AniList namespace,
        // so asking for `manga/7` could return `anime/7`'s songs and print them
        // under a manga. Refuse before spending the request, not after.
        if (!themeSongsEligible(mediaType)) return ThemeSongsFetch.Success(emptyList())
        val key = cacheKey(mediaId, mediaType)
        val now = nowMillis()
        synchronized(cache) {
            cache[key]?.let { cached ->
                val ttl = if (cached.songs.isEmpty()) MISS_TTL_MILLIS else HIT_TTL_MILLIS
                if (now - cached.storedAtMillis <= ttl) {
                    return ThemeSongsFetch.Success(cached.songs)
                }
                cache.remove(key)
            }
        }

        val songs = try {
            api.themes(mediaId, artworkUrl)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Leaving the page cancels this; that is not a failure to report.
            throw e
        } catch (e: Exception) {
            // Offline, a 5xx, a body that is suddenly HTML: the section is optional,
            // but this is not the same answer as "AnimeThemes has no themes here".
            return ThemeSongsFetch.Failure
        }

        synchronized(cache) {
            cache[key] = Cached(songs, nowMillis())
        }
        return ThemeSongsFetch.Success(songs)
    }

    private companion object {
        /** A day: new openings appear on the scale of a broadcast season. */
        const val HIT_TTL_MILLIS = 24L * 60 * 60 * 1000

        /**
 * Ten minutes. Only a *successful* empty answer is stored here: a failed
 * request is not cached at all, so a retry after a timeout reaches the service
 * immediately.
         */
        const val MISS_TTL_MILLIS = 10L * 60 * 1000

        const val MAX_ENTRIES = 64
    }
}

/** The one repository for this process. See [ThemeSongsRepository] for why. */
object AniThemes {

    @Volatile
    private var instance: ThemeSongsRepository? = null

    fun repository(): ThemeSongsRepository =
        instance ?: synchronized(this) {
            instance ?: ThemeSongsRepository().also { instance = it }
        }
}
