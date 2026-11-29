package com.anisequel.data.network

import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationFilters
import com.anisequel.domain.recommend.RecommendationQuery
import com.anisequel.domain.recommend.RecommendationSort
import com.anisequel.domain.recommend.RecommendationTarget
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * The wire contract for the dataset recommendation service.
 *
 * Every optional field has a default so a row missing one cannot fail to decode:
 * the dataset is collected from AniList nightly and a null `score`, a missing
 * cover or an absent `data_source` is ordinary. Decoding is the one place a
 * missing field is allowed to be quiet — the engine treats a null score as 0,
 * exactly as `pd.notna(row['score'])` does.
 *
 * Field names are the reference dataset's CSV/Supabase column names, so the
 * contract reads the same on both sides. See `docs/recommendation-api.md` for the
 * endpoints and the backend-side implementation.
 */
@JsonClass(generateAdapter = true)
data class RecommendationAnimeDto(
    @Json(name = "anime_id") val animeId: Int = 0,
    @Json(name = "title") val title: String = "",
    @Json(name = "english_title") val englishTitle: String? = null,
    @Json(name = "japanese_title") val japaneseTitle: String? = null,
    @Json(name = "cover_image") val coverImage: String? = null,
    @Json(name = "banner_image") val bannerImage: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "episodes") val episodes: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "source") val source: String? = null,
    @Json(name = "season") val season: String? = null,
    @Json(name = "season_year") val seasonYear: Int? = null,
    @Json(name = "studios") val studios: List<String> = emptyList(),
    @Json(name = "genres") val genres: List<String> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "rating") val rating: String? = null,
    @Json(name = "score") val score: Double? = null,
    @Json(name = "popularity") val popularity: Int? = null,
    @Json(name = "members") val members: Int? = null,
    @Json(name = "country_of_origin") val countryOfOrigin: String? = null,
    @Json(name = "is_adult") val isAdult: Boolean = false,
    @Json(name = "data_source") val dataSource: String? = null,
    @Json(name = "synopsis") val synopsis: String? = null,
    @Json(name = "site_url") val siteUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class RecommendationSearchDto(
    @Json(name = "items") val items: List<RecommendationAnimeDto> = emptyList()
)

/**
 * The genres and tags the backend actually scored against.
 *
 * Echoed for both modes: in seed mode it is the dataset's copy of the seed row
 * (which may be newer than anything cached on the device), and in taste mode it
 * is the profile the app sent, so the screen can show what it was measured on.
 */
@JsonClass(generateAdapter = true)
data class RecommendationTargetDto(
    @Json(name = "anime_id") val animeId: Int? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "genres") val genres: List<String> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RecommendationResponseDto(
    @Json(name = "target") val target: RecommendationTargetDto = RecommendationTargetDto(),
    @Json(name = "items") val items: List<RecommendationAnimeDto> = emptyList(),
    @Json(name = "total") val total: Int = 0,
    @Json(name = "offset") val offset: Int = 0,
    @Json(name = "dataset_version") val datasetVersion: String? = null
)

@JsonClass(generateAdapter = true)
data class RecommendationFiltersDto(
    @Json(name = "genres") val genres: List<String> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "types") val types: List<String> = emptyList(),
    @Json(name = "sources") val sources: List<String> = emptyList(),
    @Json(name = "seasons") val seasons: List<String> = emptyList(),
    @Json(name = "years") val years: List<Int> = emptyList(),
    @Json(name = "studios") val studios: List<String> = emptyList(),
    @Json(name = "statuses") val statuses: List<String> = emptyList(),
    @Json(name = "countries") val countries: List<String> = emptyList(),
    @Json(name = "ratings") val ratings: List<String> = emptyList(),
    @Json(name = "data_sources") val dataSources: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RecommendationRequestDto(
    @Json(name = "seed_anime_id") val seedAnimeId: Int? = null,
    @Json(name = "genres") val genres: List<String> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "filters") val filters: RecommendationFilterRequestDto = RecommendationFilterRequestDto(),
    @Json(name = "min_score") val minScore: Double = 60.0,
    @Json(name = "min_similarity") val minSimilarity: Double = 30.0,
    @Json(name = "exclude_sequels") val excludeSequels: Boolean = true,
    @Json(name = "limit") val limit: Int = 10,
    @Json(name = "offset") val offset: Int = 0,
    @Json(name = "sort") val sort: String = "similarity"
)

/**
 * The narrowing the backend applies before it ranks.
 *
 * `genres`/`tags` are includes; the excludes are separate keys because a value can
 * be required in one request and forbidden in the next. `sources` is source
 * material and `data_sources` is provider provenance — two different columns in
 * the dataset, kept as two different keys here.
 */
@JsonClass(generateAdapter = true)
data class RecommendationFilterRequestDto(
    @Json(name = "genres") val genres: List<String> = emptyList(),
    @Json(name = "exclude_genres") val excludeGenres: List<String> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "exclude_tags") val excludeTags: List<String> = emptyList(),
    @Json(name = "types") val types: List<String> = emptyList(),
    @Json(name = "sources") val sources: List<String> = emptyList(),
    @Json(name = "seasons") val seasons: List<String> = emptyList(),
    @Json(name = "years") val years: List<Int> = emptyList(),
    @Json(name = "studios") val studios: List<String> = emptyList(),
    @Json(name = "statuses") val statuses: List<String> = emptyList(),
    @Json(name = "countries") val countries: List<String> = emptyList(),
    @Json(name = "ratings") val ratings: List<String> = emptyList(),
    @Json(name = "data_sources") val dataSources: List<String> = emptyList(),
    @Json(name = "min_popularity") val minPopularity: Int? = null,
    @Json(name = "max_popularity") val maxPopularity: Int? = null
)

internal fun RecommendationAnimeDto.toDomain(): DatasetAnime = DatasetAnime(
    id = animeId,
    title = title,
    englishTitle = englishTitle,
    japaneseTitle = japaneseTitle,
    coverImage = coverImage,
    bannerImage = bannerImage,
    type = type,
    episodes = episodes,
    status = status,
    source = source,
    season = season,
    seasonYear = seasonYear,
    studios = studios,
    genres = genres,
    tags = tags,
    rating = rating,
    score = score,
    popularity = popularity,
    members = members,
    countryOfOrigin = countryOfOrigin,
    isAdult = isAdult,
    dataSource = dataSource,
    synopsis = synopsis,
    siteUrl = siteUrl
)

internal fun RecommendationFiltersDto.toDomain(): RecommendationFilterOptions =
    RecommendationFilterOptions(
        genres = genres.sortedWith(String.CASE_INSENSITIVE_ORDER),
        // Tags are the long list: sorted so the searchable picker is stable between
        // visits, rather than ordered by whatever the database happened to return.
        tags = tags.sortedWith(String.CASE_INSENSITIVE_ORDER),
        types = types.sortedWith(String.CASE_INSENSITIVE_ORDER),
        sources = sources.sortedWith(String.CASE_INSENSITIVE_ORDER),
        seasons = seasons.sortedWith(String.CASE_INSENSITIVE_ORDER),
        years = years.sortedDescending(),
        studios = studios.sortedWith(String.CASE_INSENSITIVE_ORDER),
        statuses = statuses.sortedWith(String.CASE_INSENSITIVE_ORDER),
        countries = countries.sortedWith(String.CASE_INSENSITIVE_ORDER),
        ratings = ratings.sortedWith(String.CASE_INSENSITIVE_ORDER),
        dataSources = dataSources.sortedWith(String.CASE_INSENSITIVE_ORDER)
    )

internal fun RecommendationTargetDto.toDomain(query: RecommendationQuery): RecommendationTarget =
    RecommendationTarget(
        seedAnimeId = animeId ?: query.seedAnimeId,
        title = title,
        genres = genres.ifEmpty { query.tasteGenres },
        tags = tags.ifEmpty { query.tasteTags }
    )

internal fun RecommendationQuery.toRequest(): RecommendationRequestDto {
    val effective = settings.sanitized()
    val narrowing = filters.copy(
        includeGenres = emptySet(),
        includeTags = emptySet()
    )
    val requestFilters = RecommendationFilterRequestDto(
        // The chosen genres and tags are both the similarity target in taste mode
        // and a narrowing in seed mode. Sending them once, as includes, is what
        // makes the two modes agree about what a selected chip means.
        genres = tasteGenres,
        excludeGenres = narrowing.excludeGenres.sorted(),
        tags = tasteTags,
        excludeTags = narrowing.excludeTags.sorted(),
        types = narrowing.types.sorted(),
        sources = narrowing.sources.sorted(),
        seasons = narrowing.seasons.sorted(),
        years = narrowing.years.sorted(),
        studios = narrowing.studios.sorted(),
        statuses = narrowing.statuses.sorted(),
        countries = narrowing.countries.sorted(),
        ratings = narrowing.ratings.sorted(),
        dataSources = narrowing.dataSources.sorted(),
        minPopularity = narrowing.minPopularity,
        maxPopularity = narrowing.maxPopularity
    )
    return RecommendationRequestDto(
        seedAnimeId = seedAnimeId,
        genres = if (seedAnimeId == null) tasteGenres else emptyList(),
        tags = if (seedAnimeId == null) tasteTags else emptyList(),
        filters = requestFilters,
        minScore = narrowing.minScore ?: effective.minScore,
        minSimilarity = effective.minSimilarityPercentage,
        excludeSequels = effective.excludeSequels,
        limit = effective.limit,
        offset = offset.coerceAtLeast(0),
        sort = effective.sort.name.lowercase()
    )
}

/** The wire value the backend's `sort` parameter understands. */
internal fun RecommendationSort.wireValue(): String = name.lowercase()
