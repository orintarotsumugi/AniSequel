package com.anisequel.data.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The dataset recommendation service.
 *
 * A separate Retrofit service from [AniListApiService] on purpose: it points at a
 * different host, it needs no AniList token, and the client that builds it has no
 * `AuthInterceptor`. An AniList access token must never reach a second service,
 * so the separation is structural rather than a matter of remembering to omit a
 * header.
 *
 * Endpoints (implemented by the reference dataset's FastAPI backend — see
 * `docs/recommendation-api.md`):
 *
 *  - `GET  {base}recommendations/filters` — the values the dataset actually holds
 *  - `GET  {base}anime/search?q=&limit=` — seed lookup by title
 *  - `GET  {base}anime/{id}` — one dataset row, for a seed opened from a title page
 *  - `POST {base}recommendations` — filtered candidates plus the scoring target
 */
interface RecommendationApi {

    @GET("recommendations/filters")
    suspend fun filters(): RecommendationFiltersDto

    @GET("anime/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int
    ): RecommendationSearchDto

    @GET("anime/{id}")
    suspend fun anime(@Path("id") animeId: Int): RecommendationAnimeDto

    @POST("recommendations")
    suspend fun recommend(@Body request: RecommendationRequestDto): RecommendationResponseDto
}
