package com.anisequel.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter

/**
 * Normalizes JSON values encoded as `1`/`0`, `true`/`false`, `"1"`/`"0"`, or `null`
 * into a [Boolean]. Dantotsu Comment DB encodes boolean flags as integers (`1` / `0`).
 */
object FlexibleBooleanAdapter : JsonAdapter<Boolean>() {
    override fun fromJson(reader: JsonReader): Boolean {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                false
            }
            JsonReader.Token.BOOLEAN -> reader.nextBoolean()
            JsonReader.Token.NUMBER -> reader.nextInt() != 0
            JsonReader.Token.STRING -> {
                val raw = reader.nextString().trim()
                raw == "1" || raw.equals("true", ignoreCase = true)
            }
            else -> {
                reader.skipValue()
                false
            }
        }
    }

    override fun toJson(writer: JsonWriter, value: Boolean?) {
        writer.value(if (value == true) 1 else 0)
    }
}

@JsonClass(generateAdapter = true)
data class DantotsuUserDto(
    @Json(name = "user_id") val userId: String,
    val username: String = "",
    @Json(name = "profile_picture_url") val profilePictureUrl: String? = null,
    @Json(name = "is_banned") val isBanned: Boolean = false,
    @Json(name = "is_mod") val isMod: Boolean = false,
    @Json(name = "is_admin") val isAdmin: Boolean = false,
    @Json(name = "total_votes") val totalVotes: Int = 0,
    val warnings: Int = 0
)

@JsonClass(generateAdapter = true)
data class DantotsuAuthResponse(
    val authToken: String,
    val user: DantotsuUserDto
)

@JsonClass(generateAdapter = true)
data class DantotsuUserResponse(
    val user: DantotsuUserDto
)

@JsonClass(generateAdapter = true)
data class DantotsuCommentAuthorDto(
    val username: String? = null,
    @Json(name = "profile_picture_url") val profilePictureUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class DantotsuCommentDto(
    @Json(name = "comment_id") val commentId: Int? = null,
    val id: Int? = null,
    @Json(name = "user_id") val userId: String = "",
    @Json(name = "media_id") val mediaId: Int = 0,
    @Json(name = "parent_comment_id") val parentCommentId: Int? = null,
    val content: String = "",
    val timestamp: String = "",
    val deleted: Boolean = false,
    val tag: Int? = null,
    val upvotes: Int = 0,
    val downvotes: Int = 0,
    @Json(name = "user_vote_type") val userVoteType: Int? = null,
    val username: String? = null,
    @Json(name = "profile_picture_url") val profilePictureUrl: String? = null,
    val user: DantotsuCommentAuthorDto? = null,
    @Json(name = "is_mod") val isMod: Boolean = false,
    @Json(name = "is_admin") val isAdmin: Boolean = false,
    @Json(name = "reply_count") val replyCount: Int = 0,
    @Json(name = "total_votes") val totalVotes: Int = 0
)

@JsonClass(generateAdapter = true)
data class DantotsuCommentsPageResponse(
    val comments: List<DantotsuCommentDto> = emptyList(),
    val totalPages: Int = 1
)

@JsonClass(generateAdapter = true)
data class DantotsuNotificationDto(
    @Json(name = "notification_id") val notificationId: Int = 0,
    val type: Int? = null,
    @Json(name = "media_id") val mediaId: Int = 0,
    @Json(name = "comment_id") val commentId: Int = 0,
    val username: String? = null,
    val content: String? = null,
    @Json(name = "media_title") val mediaTitle: String? = null
)

@JsonClass(generateAdapter = true)
data class DantotsuNotificationsResponse(
    val notifications: List<DantotsuNotificationDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DantotsuErrorResponse(
    val message: String? = null
)

data class DantotsuUser(
    val userId: String,
    val username: String,
    val profilePictureUrl: String?,
    val isBanned: Boolean,
    val isMod: Boolean,
    val isAdmin: Boolean,
    val totalVotes: Int,
    val warnings: Int
)

data class DantotsuComment(
    val id: Int,
    val userId: String,
    val mediaId: Int,
    val parentCommentId: Int?,
    val content: String,
    val timestamp: String,
    val deleted: Boolean,
    val tag: Int?,
    val upvotes: Int,
    val downvotes: Int,
    val userVoteType: Int,
    val username: String,
    val profilePictureUrl: String?,
    val isMod: Boolean,
    val isAdmin: Boolean,
    val replyCount: Int,
    val totalVotes: Int
) {
    val score: Int get() = upvotes - downvotes
}

data class DantotsuCommentPage(
    val comments: List<DantotsuComment>,
    val totalPages: Int
)

data class DantotsuReplyNotification(
    val notificationId: Int,
    val type: Int?,
    val mediaId: Int,
    val commentId: Int,
    val username: String,
    val content: String?,
    val mediaTitle: String?
)

fun DantotsuUserDto.toDomain(): DantotsuUser = DantotsuUser(
    userId = userId,
    username = username,
    profilePictureUrl = profilePictureUrl,
    isBanned = isBanned,
    isMod = isMod,
    isAdmin = isAdmin,
    totalVotes = totalVotes,
    warnings = warnings
)

fun DantotsuCommentDto.toDomain(fallbackAuthor: DantotsuUser? = null): DantotsuComment {
    val resolvedId = commentId ?: id ?: 0
    val resolvedUsername = username?.takeIf { it.isNotBlank() }
        ?: user?.username?.takeIf { it.isNotBlank() }
        ?: fallbackAuthor?.username
        ?: ""
    val resolvedAvatar = profilePictureUrl
        ?: user?.profilePictureUrl
        ?: fallbackAuthor?.profilePictureUrl
    return DantotsuComment(
        id = resolvedId,
        userId = userId,
        mediaId = mediaId,
        parentCommentId = parentCommentId,
        content = content,
        timestamp = timestamp,
        deleted = deleted,
        tag = tag,
        upvotes = upvotes,
        downvotes = downvotes,
        userVoteType = userVoteType ?: 0,
        username = resolvedUsername,
        profilePictureUrl = resolvedAvatar,
        isMod = isMod || (fallbackAuthor?.isMod == true && userId == fallbackAuthor.userId),
        isAdmin = isAdmin || (fallbackAuthor?.isAdmin == true && userId == fallbackAuthor.userId),
        replyCount = replyCount,
        totalVotes = if (totalVotes == 0 && fallbackAuthor != null && userId == fallbackAuthor.userId) {
            fallbackAuthor.totalVotes
        } else {
            totalVotes
        }
    )
}
