package com.anisequel.data.model

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.domain.recommend.RecommendationProfile
import com.anisequel.domain.recommend.RecommendationSettings
import com.anisequel.domain.recommend.RecommendationSort
import com.squareup.moshi.JsonClass

/**
 * The stored form of a [RecommendationProfile].
 *
 * A separate type rather than annotating the domain profile: the domain package
 * is pure Kotlin with no serialization concern, and a stored file written by an
 * older build is exactly the thing that should be able to fail to decode without
 * taking the engine with it.
 *
 * Every field is defaulted, so a file written before a category existed decodes
 * into "no selection" for it instead of failing the whole restore.
 */
@JsonClass(generateAdapter = true)
data class StoredRecommendationPreferences(
    val mode: String = RecommendationMode.TASTE.name,
    val seedAnimeId: Int? = null,
    val seedTitle: String? = null,
    val seedEnglishTitle: String? = null,
    val seedCoverImage: String? = null,
    val seedGenres: List<String> = emptyList(),
    val seedTags: List<String> = emptyList(),
    val seedScore: Double? = null,
    val seedType: String? = null,
    val seedEpisodes: Int? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val excludedGenres: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val filters: StoredRecommendationFilters = StoredRecommendationFilters(),
    val settings: StoredRecommendationSettings = StoredRecommendationSettings()
) {

    fun toProfile(): RecommendationProfile = RecommendationProfile(
        mode = runCatching { RecommendationMode.valueOf(mode) }.getOrDefault(RecommendationMode.TASTE),
        seed = seedAnimeId?.takeIf { it > 0 }?.let { id ->
            DatasetAnime(
                id = id,
                title = seedTitle.orEmpty(),
                englishTitle = seedEnglishTitle,
                coverImage = seedCoverImage,
                genres = seedGenres,
                tags = seedTags,
                score = seedScore,
                type = seedType,
                episodes = seedEpisodes
            )
        },
        genres = genres.toSet(),
        tags = tags.toSet(),
        excludedGenres = excludedGenres.toSet(),
        excludedTags = excludedTags.toSet(),
        filters = filters.toDomain(),
        settings = settings.toDomain()
    )

    companion object {
        fun from(profile: RecommendationProfile): StoredRecommendationPreferences =
            StoredRecommendationPreferences(
                mode = profile.mode.name,
                seedAnimeId = profile.seed?.id,
                seedTitle = profile.seed?.title,
                seedEnglishTitle = profile.seed?.englishTitle,
                seedCoverImage = profile.seed?.coverImage,
                seedGenres = profile.seed?.genres.orEmpty(),
                seedTags = profile.seed?.tags.orEmpty(),
                seedScore = profile.seed?.score,
                seedType = profile.seed?.type,
                seedEpisodes = profile.seed?.episodes,
                genres = profile.genres.sorted(),
                tags = profile.tags.sorted(),
                excludedGenres = profile.excludedGenres.sorted(),
                excludedTags = profile.excludedTags.sorted(),
                filters = StoredRecommendationFilters.from(profile.filters),
                settings = StoredRecommendationSettings.from(profile.settings)
            )
    }
}

@JsonClass(generateAdapter = true)
data class StoredRecommendationFilters(
    val types: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val seasons: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
    val studios: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val ratings: List<String> = emptyList(),
    val dataSources: List<String> = emptyList(),
    val minScore: Double? = null,
    val minPopularity: Int? = null,
    val maxPopularity: Int? = null
) {
    fun toDomain(): RecommendationFilters = RecommendationFilters(
        types = types.toSet(),
        sources = sources.toSet(),
        seasons = seasons.toSet(),
        years = years.toSet(),
        studios = studios.toSet(),
        statuses = statuses.toSet(),
        countries = countries.toSet(),
        ratings = ratings.toSet(),
        dataSources = dataSources.toSet(),
        minScore = minScore,
        minPopularity = minPopularity,
        maxPopularity = maxPopularity
    )

    companion object {
        fun from(filters: RecommendationFilters): StoredRecommendationFilters =
            StoredRecommendationFilters(
                types = filters.types.sorted(),
                sources = filters.sources.sorted(),
                seasons = filters.seasons.sorted(),
                years = filters.years.sorted(),
                studios = filters.studios.sorted(),
                statuses = filters.statuses.sorted(),
                countries = filters.countries.sorted(),
                ratings = filters.ratings.sorted(),
                dataSources = filters.dataSources.sorted(),
                minScore = filters.minScore,
                minPopularity = filters.minPopularity,
                maxPopularity = filters.maxPopularity
            )
    }
}

@JsonClass(generateAdapter = true)
data class StoredRecommendationSettings(
    val minScore: Double = RecommendationSettings.DEFAULT_MIN_SCORE,
    val minSimilarityPercentage: Double = RecommendationSettings.DEFAULT_MIN_SIMILARITY_PERCENTAGE,
    val limit: Int = RecommendationSettings.DEFAULT_LIMIT,
    val excludeSequels: Boolean = true,
    val sort: String = RecommendationSort.SIMILARITY.name,
    val excludeLibrary: Boolean = true,
    val diversify: Boolean = true
) {
    fun toDomain(): RecommendationSettings = RecommendationSettings(
        minScore = minScore,
        minSimilarityPercentage = minSimilarityPercentage,
        limit = limit,
        excludeSequels = excludeSequels,
        sort = runCatching { RecommendationSort.valueOf(sort) }.getOrDefault(RecommendationSort.SIMILARITY),
        excludeLibrary = excludeLibrary,
        diversify = diversify
    ).sanitized()

    companion object {
        fun from(settings: RecommendationSettings): StoredRecommendationSettings =
            StoredRecommendationSettings(
                minScore = settings.minScore,
                minSimilarityPercentage = settings.minSimilarityPercentage,
                limit = settings.limit,
                excludeSequels = settings.excludeSequels,
                sort = settings.sort.name,
                excludeLibrary = settings.excludeLibrary,
                diversify = settings.diversify
            )
    }
}
