package com.anisequel.data.repository

import com.anisequel.data.model.MediaSearchType
import com.anisequel.data.model.animeGenreOptions
import com.anisequel.domain.recommend.CandidateSort
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.LibrarySignal
import com.anisequel.domain.recommend.LibraryTasteProfile
import com.anisequel.domain.recommend.LibraryTasteProfileBuilder
import com.anisequel.domain.recommend.RecommendationCandidateRequest
import com.anisequel.domain.recommend.RecommendationEngine
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationPage
import com.anisequel.domain.recommend.RecommendationQuery
import com.anisequel.domain.recommend.RecommendationResult
import com.anisequel.domain.recommend.RecommendationTarget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Whether discovery can run. Always yes now: the old NotConfigured branch
 * existed because this feature needed a dataset service that was never
 * deployed, which is precisely the dependency this rewrite removes.
 */
sealed interface RecommendationRepositoryAvailability {
    data object Available : RecommendationRepositoryAvailability

    /** Retained so a demo or test double can still say it serves nothing. */
    data class NotConfigured(val configurationKey: String) : RecommendationRepositoryAvailability
}

/** Thrown by a repository that is asked for a build with no discovery backend. */
class RecommendationNotConfiguredException(configurationKey: String) : IllegalStateException(
    "Recommendations are unavailable in this build: $configurationKey is missing."
)

/** Thrown when library mode is chosen without a signed-in viewer or a list. */
class RecommendationLibraryUnavailableException(message: String) : IllegalStateException(message)

/**
 * Discovery, as the app needs it.
 *
 * Everything is local now: [RecommendationRepositoryImpl] reads the viewer's
 * AniList list, builds a taste profile on the device, asks AniList for a
 * candidate pool through the app's existing GraphQL client, and hands the pool
 * to [RecommendationEngine]. There is no recommendation endpoint and no
 * third-party scorer; the wire only supplies the same catalogue metadata every
 * other screen already reads.
 */
interface RecommendationRepository {
    val availability: RecommendationRepositoryAvailability

    suspend fun filterOptions(): RecommendationFilterOptions

    /** Title search for the seed picker, limited to anime. */
    suspend fun searchSeeds(query: String, limit: Int = SEARCH_LIMIT): List<DatasetAnime>

    /** One title, for a seed handed over by a title page. */
    suspend fun seed(animeId: Int): DatasetAnime

    /** One page of locally ranked recommendations. */
    suspend fun recommend(query: RecommendationQuery): RecommendationPage

    companion object {
        const val SEARCH_LIMIT = 12
    }
}

/**
 * The local implementation.
 *
 * [viewerId] is a function, not a value, because the navigation graph builds this
 * once per repository and the signed-in viewer can change while the process
 * lives. [AniListRepository] owns the authenticated client, the list cache and
 * the rate-limit handling; this class owns only the recommendation policy.
 */
class RecommendationRepositoryImpl(
    private val aniList: AniListRepository,
    private val viewerId: () -> Int?,
    private val engine: RecommendationEngine = RecommendationEngine(),
    private val tasteBuilder: LibraryTasteProfileBuilder = LibraryTasteProfileBuilder(),
    private val now: () -> Long = { System.currentTimeMillis() }
) : RecommendationRepository {

    override val availability: RecommendationRepositoryAvailability =
        RecommendationRepositoryAvailability.Available

    /**
     * Ten minutes. Long enough that paging and a return from a title sheet cost
     * nothing, short enough that a rating changed on another device is seen in
     * the same session. A local list mutation invalidates it immediately through
     * [AniListRepository.listMutationVersion].
     */
    private data class CachedTaste(
        val viewerId: Int,
        val version: Long,
        val storedAtMillis: Long,
        val profile: LibraryTasteProfile
    )

    @Volatile
    private var tasteCache: CachedTaste? = null
    private val tasteMutex = Mutex()

    /**
     * The last complete ranking, kept only so "Load more" can slice it without
     * resolving the target and rebuilding the candidate pool again.
     *
     * Seed mode was the expensive case: every page re-read the seed's detail and
     * re-sent three candidate queries. Caching the ranking makes the second page
     * free and, just as importantly, gives every page the same order. AniList's
     * popularity order can shift between two requests, so a recomputed pool could
     * skip a row at the page boundary. A local list change or a new viewer
     * invalidates the cache; five minutes bounds the rest.
     */
    private data class CachedRanking(
        val query: RecommendationQuery,
        val viewerId: Int?,
        val version: Long,
        val storedAtMillis: Long,
        val target: RecommendationTarget,
        val ranked: List<RecommendationResult>
    )

    @Volatile
    private var rankingCache: CachedRanking? = null

    override suspend fun filterOptions(): RecommendationFilterOptions {
        val tags = aniList.recommendationTagOptions().getOrNull().orEmpty()
        val currentYear = java.time.Year.now().value
        return RecommendationFilterOptions(
            genres = animeGenreOptions,
            tags = tags,
            types = ANIME_FORMATS,
            sources = ANIME_SOURCES,
            seasons = ANIME_SEASONS,
            years = (currentYear downTo 1970).toList(),
            statuses = ANIME_STATUSES,
            countries = ANIME_COUNTRIES,
            // Every candidate is AniList now. A one-option provider chip would
            // promise a filter that can only select the only source.
            dataSources = emptyList()
        )
    }

    override suspend fun searchSeeds(query: String, limit: Int): List<DatasetAnime> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return aniList.searchMedia(trimmed, MediaSearchType.ANIME)
            .getOrElse { throw it }
            .asSequence()
            .filter { it.type == null || it.type.equals("ANIME", ignoreCase = true) }
            .map { it.toRecommendationDataset() }
            .take(limit.coerceIn(1, 50))
            .toList()
    }

    override suspend fun seed(animeId: Int): DatasetAnime =
        aniList.getMediaDetail(animeId, "ANIME")
            .getOrElse { throw it }
            .toRecommendationDataset()

    override suspend fun recommend(query: RecommendationQuery): RecommendationPage {
        // A profile saved against the retired dataset can still carry fields
        // that AniList has no equivalent for. Those categories are hidden now,
        // so leaving them in the query would reject every row with no visible
        // control to clear them. The score floor lives in settings; the hidden
        // filters.minScore and maxPopularity are retired.
        val effective = query.copy(
            filters = query.filters.copy(
                ratings = emptySet(),
                dataSources = emptySet(),
                studios = emptySet(),
                minScore = null,
                maxPopularity = null
            )
        )

        // Snapshot the identity and list version once. Reading them again after
        // a suspension could file one viewer's ranking under another viewer's
        // id, or pair a fresh target with an old profile.
        val viewer = viewerId()
        val version = aniList.listMutationVersion.value

        // A later page is a slice of the ranking that produced the first page,
        // not a fresh opinion about the catalogue. This is also what keeps
        // "Load more" from re-reading the seed and rebuilding the pool.
        val rankingKey = effective.copy(offset = 0)
        rankingCache
            ?.takeIf { it.matches(rankingKey, viewer, version, now()) }
            ?.takeIf { effective.offset > 0 }
            ?.let { return it.page(effective) }

        // Library mode always needs the profile. The other two modes need it only
        // when the reader asked to hide titles already on their list; a signed-out
        // viewer simply has no list to hide.
        val profile = when {
            effective.fromLibrary -> libraryProfile(viewer, required = true, version = version)
            effective.settings.excludeLibrary ->
                libraryProfile(viewer, required = false, version = version)
            else -> null
        }

        val target = resolveTarget(effective, profile)
        if (target.isEmpty) {
            throw IllegalArgumentException(
                if (effective.seedAnimeId != null) {
                    "This title has no genres or tags in AniList yet. Pick another title."
                } else {
                    "Choose a title or at least one genre or tag first."
                }
            )
        }

        val filters = if (profile != null && target.fromLibrary) {
            // A trait that has accumulated more negative than positive evidence
            // is a real exclusion, not a scoring hint. One dropped show cannot
            // trigger it; the builder's threshold handles that.
            effective.filters.copy(
                excludeGenres = effective.filters.excludeGenres + profile.dislikedGenres,
                excludeTags = effective.filters.excludeTags + profile.dislikedTags
            )
        } else {
            effective.filters
        }

        val excludedIds = buildSet<Int> {
            target.seedAnimeId?.let { add(it) }
            if (effective.settings.excludeLibrary) {
                profile?.libraryIds?.let { addAll(it) }
            }
        }

        val candidates = candidatePool(effective, target)
            .asSequence()
            .filterNot { candidate ->
                candidate.id in excludedIds ||
                    (effective.settings.excludeLibrary && candidate.libraryStatus != null)
            }
            .toList()

        val ranked = engine.rankAll(
            target = target,
            candidates = candidates,
            settings = effective.settings,
            filters = filters
        )

        rankingCache = CachedRanking(
            query = rankingKey,
            viewerId = viewer,
            version = version,
            storedAtMillis = now(),
            target = target,
            ranked = ranked
        )
        return RecommendationPage(
            target = target,
            items = pageItems(ranked, effective.offset, effective.settings.sanitized().limit),
            total = ranked.size,
            offset = effective.offset.coerceAtLeast(0),
            nextOffset = nextOffset(ranked, effective.offset, effective.settings.sanitized().limit)
        )
    }

    private fun CachedRanking.matches(
        query: RecommendationQuery,
        viewerId: Int?,
        version: Long,
        atMillis: Long
    ): Boolean = this.query == query &&
        this.viewerId == viewerId &&
        this.version == version &&
        atMillis - storedAtMillis in 0L..RANKING_CACHE_MILLIS

    private fun CachedRanking.page(query: RecommendationQuery): RecommendationPage {
        val limit = query.settings.sanitized().limit
        return RecommendationPage(
            target = target,
            items = pageItems(ranked, query.offset, limit),
            total = ranked.size,
            offset = query.offset.coerceAtLeast(0),
            nextOffset = nextOffset(ranked, query.offset, limit)
        )
    }

    private fun pageItems(
        ranked: List<RecommendationResult>,
        offset: Int,
        limit: Int
    ): List<RecommendationResult> {
        val start = offset.coerceAtLeast(0)
        return if (start >= ranked.size) {
            emptyList()
        } else {
            ranked.subList(start, minOf(start + limit, ranked.size))
        }
    }

    private fun nextOffset(
        ranked: List<RecommendationResult>,
        offset: Int,
        limit: Int
    ): Int {
        val start = offset.coerceAtLeast(0)
        val size = pageItems(ranked, offset, limit).size
        // No rows means there is nothing after this offset. Returning `start`
        // made the screen ask for the same empty slice again; returning the end
        // of the ranking makes `canLoadMore` false on the first answer.
        return if (size == 0) maxOf(start, ranked.size) else start + size
    }

    private suspend fun resolveTarget(
        query: RecommendationQuery,
        profile: LibraryTasteProfile?
    ): RecommendationTarget {
        if (query.fromLibrary) {
            val library = profile
                ?: throw RecommendationLibraryUnavailableException(
                    "Sign in with AniList to build recommendations from your library."
                )
            if (library.isEmpty) {
                throw RecommendationLibraryUnavailableException(
                    "Your AniList list has no genres or tags to build a profile from yet. " +
                        "Score or plan a few titles, then try again."
                )
            }
            return library.toTarget()
        }

        val seedId = query.seedAnimeId
        if (seedId != null) {
            val anime = seed(seedId)
            return anime.toTarget()
        }

        return RecommendationTarget(
            genres = query.tasteGenres.distinct(),
            tags = query.tasteTags.distinct(),
            basis = "Your chosen genres and tags"
        )
    }

    private fun DatasetAnime.toTarget(): RecommendationTarget = RecommendationTarget(
        seedAnimeId = id,
        title = title,
        genres = genres,
        tags = tags,
        studios = studios,
        basis = "Because you like $title"
    )

    /**
     * Fetches at most three small catalogue slices and merges them by id.
     *
     * A genre page and a tag page overlap heavily, so a plan that fails is not
     * fatal while another answers. If every plan fails, the first failure is
     * rethrown: a blank screen with no reason would look like an empty
     * catalogue.
     */
    private suspend fun candidatePool(
        query: RecommendationQuery,
        target: RecommendationTarget
    ): List<DatasetAnime> {
        val plans = candidatePlans(target, query.filters)
        val merged = LinkedHashMap<Int, DatasetAnime>()
        var failure: Throwable? = null
        var answered = false

        for (plan in plans) {
            val result = aniList.recommendationCandidates(plan)
            if (result.isSuccess) {
                answered = true
            } else if (failure == null) {
                failure = result.exceptionOrNull()
            }
            for (node in result.getOrNull().orEmpty()) {
                if (node.isAdult) continue
                val row = node.toRecommendationDataset()
                if (row.id > 0) merged.putIfAbsent(row.id, row)
            }
        }

        // An empty successful page is an answer; only a pool where every plan
        // failed has no answer to show. The old check tested "no rows" instead,
        // so one failed plan plus two genuinely empty ones still became an error.
        val error = failure
        if (!answered && error != null) throw error
        return merged.values.toList()
    }

    /**
     * The catalogue slices that become the candidate pool.
     *
     * The target's own genres are the broadest honest slice, but they are not
     * the only one: in seed and library mode the genre/tag chips narrow the
     * final list, and a popular slice built only from the target can contain
     * none of the narrowed trait. The filter slices exist so a rare
     * "Psychological + Historical" narrowing still has rows to rank. Plans are
     * de-duplicated because an unmodified taste profile has the same genres as
     * the filter, and three identical requests would triple the rate-limit cost
     * for one pool.
     */
    private fun candidatePlans(
        target: RecommendationTarget,
        filters: RecommendationFilters
    ): List<RecommendationCandidateRequest> {
        // An OR slice is not narrower for having more values, and capping the
        // list silently dropped the reader's fourth genre from the pool. The
        // local engine still measures every trait; this only decides what it
        // gets to measure.
        val targetGenres = target.genres.distinct()
        val targetTags = target.tags.distinct()
        val filterGenres = filters.includeGenres.distinct()
        val filterTags = filters.includeTags.distinct()
        // Locale.ROOT, not the device's: these strings are AniList enum
        // tokens on the wire, and the default-locale fold turns "winter"
        // into "WINTER" with a dotted capital I on a Turkish
        // locale - a value no AniList enum has, so the filter silently
        // matched nothing (the same trap the username fold documents).
        val formats = filters.types.map { it.uppercase(java.util.Locale.ROOT) }.distinct()
        val seasonYear = filters.years.singleOrNull()
        val season = filters.seasons.singleOrNull()?.uppercase(java.util.Locale.ROOT)
        val source = filters.sources.singleOrNull()?.uppercase(java.util.Locale.ROOT)
        val country = filters.countries.singleOrNull()?.uppercase(java.util.Locale.ROOT)

        val plans = mutableListOf<RecommendationCandidateRequest>()
        val seen = mutableSetOf<String>()
        fun add(
            genres: List<String> = emptyList(),
            tags: List<String> = emptyList(),
            sort: CandidateSort
        ) {
            if (genres.isEmpty() && tags.isEmpty()) return
            val key = "$sort|${genres.joinToString("|")}|${tags.joinToString("|")}"
            if (!seen.add(key)) return
            plans += RecommendationCandidateRequest(
                genres = genres,
                tags = tags,
                formats = formats,
                sort = sort,
                seasonYear = seasonYear,
                season = season,
                source = source,
                country = country
            )
        }

        add(targetGenres, sort = CandidateSort.POPULARITY)
        add(filterGenres, sort = CandidateSort.POPULARITY)
        if (filterTags.isNotEmpty()) {
            add(tags = filterTags, sort = CandidateSort.SCORE)
        } else {
            add(tags = targetTags, sort = CandidateSort.SCORE)
        }
        add(tags = targetTags, sort = CandidateSort.SCORE)
        add(
            genres = targetGenres.take(1),
            tags = targetTags.take(1),
            sort = CandidateSort.POPULARITY
        )

        if (plans.isEmpty()) {
            // No trait at all can only happen for a seed with no tags, but the
            // fallback keeps a catalogue-wide page better than an empty result.
            plans += RecommendationCandidateRequest(
                formats = formats,
                sort = CandidateSort.POPULARITY,
                seasonYear = seasonYear,
                season = season,
                source = source,
                country = country
            )
        }
        return plans.take(MAX_CANDIDATE_PLANS)
    }

    /**
     * The library profile, cached per viewer and list-mutation version.
     *
     * [required] is false for the exclusion pass in manual modes: no list means
     * no exclusions, not an error, and a signed-in fetch failure degrades the
     * same way rather than blocking recommendations the reader did not ask to be
     * library-filtered. Library mode passes true, where an empty list is a real
     * error because the list *is* the target.
     */
    private suspend fun libraryProfile(
        viewer: Int?,
        required: Boolean,
        version: Long
    ): LibraryTasteProfile? {
        if (viewer == null) {
            if (required) throw RecommendationLibraryUnavailableException(
                "Sign in with AniList to use your library for recommendations."
            )
            return null
        }

        val current = tasteCache
        if (
            current != null &&
            current.viewerId == viewer &&
            current.version == version &&
            now() - current.storedAtMillis in 0..TASTE_CACHE_MILLIS
        ) {
            return current.profile
        }

        return tasteMutex.withLock {
            val again = tasteCache
            if (
                again != null &&
                again.viewerId == viewer &&
                again.version == version &&
                now() - again.storedAtMillis in 0..TASTE_CACHE_MILLIS
            ) {
                return@withLock again.profile
            }

            val result = aniList.getRecommendationLibrary(viewer)
            val collection = if (required) {
                result.getOrElse { throw it }
            } else {
                result.getOrNull() ?: return@withLock null
            }
            val signals = collection.lists
                .orEmpty()
                .flatMap { it.entries.orEmpty() }
                // AniList returns a custom list as another group, so the same
                // entry can arrive twice. Counting it twice inflated every trait
                // and made the basis claim more titles than the reader has.
                .distinctBy { it.media.id }
                .map { entry ->
                    LibrarySignal(
                        anime = entry.media.toRecommendationDataset(),
                        status = entry.status,
                        score = entry.score,
                        updatedAt = entry.updatedAt
                    )
                }
            val storedAt = now()
            val profile = tasteBuilder.build(signals, nowSeconds = storedAt / 1000L)
            tasteCache = CachedTaste(viewer, version, storedAt, profile)
            profile
        }
    }

    private companion object {
        const val MAX_CANDIDATE_PLANS = 3
        const val TASTE_CACHE_MILLIS = 10L * 60L * 1000L

        /** Short enough that a shift in AniList's order is picked up next visit. */
        const val RANKING_CACHE_MILLIS = 5L * 60L * 1000L

        val ANIME_FORMATS = listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL", "MUSIC", "TV_SHORT")
        val ANIME_SOURCES = listOf(
            "ORIGINAL", "MANGA", "LIGHT_NOVEL", "VISUAL_NOVEL", "VIDEO_GAME",
            "NOVEL", "DOUJINSHI", "ANIME", "WEB_NOVEL", "LIVE_ACTION",
            "GAME", "COMIC", "MULTIMEDIA_PROJECT", "PICTURE_BOOK", "OTHER"
        )
        val ANIME_SEASONS = listOf("WINTER", "SPRING", "SUMMER", "FALL")
        val ANIME_STATUSES = listOf(
            "FINISHED", "RELEASING", "NOT_YET_RELEASED", "CANCELLED", "HIATUS"
        )
        val ANIME_COUNTRIES = listOf("JP", "CN", "KR", "TW")
    }
}
