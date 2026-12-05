package com.anisequel.data.network

import com.anisequel.BuildConfig
import com.anisequel.data.model.DantotsuAuthResponse
import com.anisequel.data.model.DantotsuCommentDto
import com.anisequel.data.model.DantotsuCommentsPageResponse
import com.anisequel.data.model.DantotsuErrorResponse
import com.anisequel.data.model.DantotsuNotificationsResponse
import com.anisequel.data.model.DantotsuUserResponse
import com.anisequel.data.model.FlexibleBooleanAdapter
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

interface DantotsuCommentsApi {

    @FormUrlEncoded
    @POST("authenticate")
    suspend fun authenticate(
        @Field("token") anilistToken: String
    ): Response<DantotsuAuthResponse>

    @GET("user")
    suspend fun getUser(
        @Header("Authorization") authToken: String
    ): Response<DantotsuUserResponse>

    @GET("comments/{mediaId}/{page}")
    suspend fun getComments(
        @Path("mediaId") mediaId: Int,
        @Path("page") page: Int,
        @Query("tag") tag: Int? = null,
        @Query("sort") sort: String? = null,
        @Header("Authorization") authToken: String? = null
    ): Response<DantotsuCommentsPageResponse>

    @GET("comments/parent/{parentId}/{page}")
    suspend fun getReplies(
        @Path("parentId") parentId: Int,
        @Path("page") page: Int,
        @Header("Authorization") authToken: String? = null
    ): Response<DantotsuCommentsPageResponse>

    @GET("comments/{commentId}")
    suspend fun getSingleComment(
        @Path("commentId") commentId: Int,
        @Header("Authorization") authToken: String? = null
    ): Response<DantotsuCommentDto>

    @FormUrlEncoded
    @POST("comments")
    suspend fun postComment(
        @Header("Authorization") authToken: String,
        @Field("user_id") userId: String,
        @Field("media_id") mediaId: Int,
        @Field("content") content: String,
        @Field("tag") tag: Int? = null,
        @Field("parent_comment_id") parentCommentId: Int? = null
    ): Response<DantotsuCommentDto>

    @POST("comments/vote/{commentId}/{voteType}")
    suspend fun vote(
        @Header("Authorization") authToken: String,
        @Path("commentId") commentId: Int,
        @Path("voteType") voteType: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @PUT("comments/{commentId}")
    suspend fun editComment(
        @Header("Authorization") authToken: String,
        @Path("commentId") commentId: Int,
        @Field("content") content: String
    ): Response<ResponseBody>

    @DELETE("comments/{commentId}")
    suspend fun deleteComment(
        @Header("Authorization") authToken: String,
        @Path("commentId") commentId: Int
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("report/{commentId}")
    suspend fun reportComment(
        @Header("Authorization") authToken: String,
        @Path("commentId") commentId: Int,
        @Field("username") username: String,
        @Field("mediaName") mediaName: String,
        @Field("reporter") reporter: String,
        @Field("reportedId") reportedId: String
    ): Response<ResponseBody>

    @GET("notification/reply")
    suspend fun getNotifications(
        @Header("Authorization") authToken: String
    ): Response<DantotsuNotificationsResponse>
}

class DantotsuCommentsException(
    val statusCode: Int,
    override val message: String
) : IOException(message) {
    val isRateLimited: Boolean get() = statusCode == 429
    val isUnauthorized: Boolean get() = statusCode == 401
}

/**
 * Dedicated HTTP + Retrofit client for `https://api.dantotsu.app/`.
 *
 * Kept separate from [NetworkClient]'s AniList client so AniList's `Bearer` header is never
 * attached to Dantotsu requests and the `appauth` handshake header is never sent to AniList
 * or GitHub.
 */
object DantotsuCommentsClient {

    const val BASE_URL = "https://api.dantotsu.app/"
    const val APP_AUTH_KEY = "6*45Qp%W2RS@t38jkXoSKY588Ynj%n"

    val moshi: Moshi = Moshi.Builder()
        .add(Boolean::class.javaPrimitiveType!!, FlexibleBooleanAdapter)
        .add(Boolean::class.javaObjectType, FlexibleBooleanAdapter)
        .add(String::class.java, FlexibleStringAdapter)
        .build()

    private val errorAdapter = moshi.adapter(DantotsuErrorResponse::class.java)

    val api: DantotsuCommentsApi by lazy {
        val builder = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("appauth", APP_AUTH_KEY)
                    .build()
                chain.proceed(request)
            }
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("Authorization")
                    redactHeader("appauth")
                }
            )
        }

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(builder.build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DantotsuCommentsApi::class.java)
    }

    fun parseError(statusCode: Int, errorBody: String?): DantotsuCommentsException {
        val parsedMessage = errorBody
            ?.takeIf { it.trimStart().startsWith("{") }
            ?.let { raw -> runCatching { errorAdapter.fromJson(raw)?.message }.getOrNull() }
            ?.takeIf { it.isNotBlank() }

        val message = when {
            statusCode == 429 -> parsedMessage
                ?: "Too many requests to Dantotsu Comment DB. Please wait 30 seconds and try again."
            parsedMessage != null -> if (statusCode == 500) parsedMessage else "$statusCode: $parsedMessage"
            !errorBody.isNullOrBlank() && errorBody.length < 200 -> "$statusCode: ${errorBody.trim()}"
            else -> "Dantotsu Comment DB returned HTTP $statusCode."
        }
        return DantotsuCommentsException(statusCode = statusCode, message = message)
    }
}
