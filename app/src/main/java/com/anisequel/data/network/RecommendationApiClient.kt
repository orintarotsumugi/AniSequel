package com.anisequel.data.network

import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Builds the dataset-service client.
 *
 * Deliberately its own `OkHttpClient`, not `NetworkClient`'s: that one carries
 * the AniList `AuthInterceptor`, and this host has no business receiving a
 * session token. It also has no rate-limit interceptor — the retry policy there
 * is written against AniList's 429 headers.
 *
 * The service is only ever constructed when a base URL is configured. A blank
 * URL is the app's honest "this feature has no dataset yet" state
 * ([com.anisequel.data.repository.RecommendationRepositoryAvailability]), not a
 * silently empty list.
 */
object RecommendationApiClient {

    fun create(
        baseUrl: String,
        moshi: Moshi = NetworkClient.json
    ): RecommendationApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            // Bounds the whole call, including a slow body: a trickling server
            // otherwise holds the Apply button's spinner open indefinitely.
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(baseUrl))
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(RecommendationApi::class.java)
    }

    /**
     * Retrofit requires a trailing slash on the base URL.
     *
     * Added rather than assumed: `BuildConfig` values are typed by hand, and
     * `https://host/api` without the slash makes every relative path resolve
     * against `/` and lose the `/api` prefix.
     */
    internal fun normalizeBaseUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }
}
