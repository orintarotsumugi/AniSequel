package com.anisequel.data.repository

import com.anisequel.BuildConfig
import com.anisequel.data.network.RecommendationApi
import com.anisequel.data.network.RecommendationApiClient
import com.anisequel.data.network.toDomain
import com.anisequel.data.network.toRequest
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationEngine
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationPage
import com.anisequel.domain.recommend.RecommendationQuery

/**
 * Whether this build has a dataset service to talk to.
 *
 * The reference dataset's backend does not expose a recommendation endpoint yet,
 * and this app must not pretend otherwise: a hardcoded URL would report a
 * working feature against a host that does not serve it. The URL therefore comes
 * from `BuildConfig.RECOMMENDATION_API_URL` (the
 * `anisequelRecommendationApiUrl` Gradle property) and defaults to empty.
 */
sealed interface RecommendationRepositoryAvailability {
    /** A base URL is configured; requests are possible. */
    data object Available : RecommendationRepositoryAvailability

    /**
     * No URL is configured. The screen says so and shows what to configure,
     * instead of an empty list or invented results.
     */
    data class NotConfigured(val configurationKey: String) : RecommendationRepositoryAvailability
}

/** Thrown when a request is attempted with no configured backend. */
class RecommendationNotConfiguredException(configurationKey: String) : IllegalStateException(
    "No recommendation dataset is configured. Set `$configurationKey` to the dataset service's base URL."
)

/**
 * The dataset service, as the app needs it.
 *
 * Ranking is done by [RecommendationEngine] on the candidates the service returns
 * rather than by reading a percentage off the wire, so every match figure on
 * screen is derived from the genres and tags of the two titles by the tested
 * Kotlin implementation of `get_similar_anime()`. The service owns the dataset
 * and the filtering; the app owns the arithmetic it displays.
 */
interface RecommendationRepository {
    val availability: RecommendationRepositoryAvailability

    /** Throws [RecommendationNotConfiguredException] or an IO/HTTP failure. */
    suspend fun filterOptions(): RecommendationFilterOptions

    /** Seed lookup by title, newest dataset rows first. */
    suspend fun searchSeeds(query: String, limit: Int = SEARCH_LIMIT): List<DatasetAnime>

    /** One dataset row, for a seed handed over by a title page. */
    suspend fun seed(animeId: Int): DatasetAnime

    /** One page of ranked recommendations. */
    suspend fun recommend(query: RecommendationQuery): RecommendationPage

    companion object {
        const val SEARCH_LIMIT = 12

        /** The Gradle property / BuildConfig field a deployment must set. */
        const val CONFIGURATION_KEY = "RECOMMENDATION_API_URL"
    }
}

class RecommendationRepositoryImpl(
    baseUrl: String = BuildConfig.RECOMMENDATION_API_URL,
    private val engine: RecommendationEngine = RecommendationEngine(),
    private val apiFactory: (String) -> RecommendationApi = { RecommendationApiClient.create(it) }
) : RecommendationRepository {

    private val apiBaseUrl: String = baseUrl.trim()

    override val availability: RecommendationRepositoryAvailability =
        if (apiBaseUrl.isEmpty()) {
            RecommendationRepositoryAvailability.NotConfigured(RecommendationRepository.CONFIGURATION_KEY)
        } else {
            RecommendationRepositoryAvailability.Available
        }

    /**
     * Built on first use, not at construction.
     *
     * The Home teaser and the recommendation screen are both created during app
     * start on some routes; constructing an OkHttp client and Retrofit graph for
     * a feature the reader may never open would be paid on every launch.
     */
    private val api: RecommendationApi? by lazy {
        if (apiBaseUrl.isEmpty()) null else apiFactory(apiBaseUrl)
    }

    override suspend fun filterOptions(): RecommendationFilterOptions =
        requireApi().filters().toDomain()

    override suspend fun searchSeeds(query: String, limit: Int): List<DatasetAnime> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return requireApi().search(query = trimmed, limit = limit.coerceIn(1, 50)).items.map { it.toDomain() }
    }

    override suspend fun seed(animeId: Int): DatasetAnime = requireApi().anime(animeId).toDomain()

    override suspend fun recommend(query: RecommendationQuery): RecommendationPage {
        val response = requireApi().recommend(query.toRequest())
        val target = response.target.toDomain(query)
        val candidates = response.items.map { it.toDomain() }
        val ranked = engine.rank(
            target = target,
            candidates = candidates,
            settings = query.settings,
            filters = query.filters
        )
        return RecommendationPage(
            target = target,
            items = ranked,
            total = response.total,
            offset = response.offset,
            // Advance by what the service sent, not by what survived local
            // ranking. Otherwise one filtered candidate makes the next request
            // overlap this page, and a heavily filtered set never reaches total.
            nextOffset = response.offset + response.items.size,
            datasetVersion = response.datasetVersion
        )
    }

    private fun requireApi(): RecommendationApi =
        api ?: throw RecommendationNotConfiguredException(RecommendationRepository.CONFIGURATION_KEY)
}
