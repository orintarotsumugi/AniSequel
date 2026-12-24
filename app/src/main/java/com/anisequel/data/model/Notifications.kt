package com.anisequel.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * The notification union, flattened.
 *
 * Every member is modelled as nullable optional fields on one node rather than a
 * Moshi polymorphic hierarchy. GraphQL already sends one flat object per row;
 * Moshi polymorphism would need a discriminator that the API only guarantees
 * when `__typename` is asked for, and a missing or new typename would fail the
 * whole page instead of one row. The repository maps by typename and turns any
 * member it does not know into a safe fallback.
 */
@JsonClass(generateAdapter = true)
data class NotificationNode(
    /**
     * Nullable on purpose. The GraphQL field is a union, so a member this build
     * does not know can only be selected as `__typename` - the server sends no id
     * for it. A non-null Kotlin field made that missing id fail the whole page.
     */
    val id: Int? = null,
    @Json(name = "__typename") val typename: String? = null,
    val type: String? = null,
    val createdAt: Int? = null,
    val context: String? = null,
    val contexts: List<String>? = null,
    val episode: Int? = null,
    val animeId: Int? = null,
    val activityId: Int? = null,
    val commentId: Int? = null,
    /** The target user id on follow notifications, present since 2026-12-23. */
    val userId: Int? = null,
    /** `FollowRequestNotification`: whether the request is still pending. */
    val pending: Boolean? = null,
    /** `FollowRequestNotification`: the optional message attached to the request. */
    val note: String? = null,
    val user: FollowUser? = null,
    val media: MediaNode? = null,
    val activity: NotificationActivityNode? = null,
    val message: MessageNode? = null,
    val thread: NotificationThreadNode? = null,
    val comment: NotificationCommentNode? = null,
    val reason: String? = null,
    val deletedMediaTitles: List<String>? = null,
    val deletedMediaTitle: String? = null,
    val status: String? = null,
    val notes: String? = null,
    val submittedTitle: String? = null,
    val staff: NotificationPersonNode? = null,
    val character: NotificationPersonNode? = null
)

/**
 * The activity a like or reply notification points at.
 *
 * `activity` answers `ActivityUnion`, and AniList serialises a member the
 * document does not cover as an **empty object**, not as null - measured against
 * the live endpoint with a public query, not assumed:
 *
 *     Page.activities(type_in: [TEXT]) { ... on ListActivity { id } }
 *     -> "activities": [ {}, {}, {} ]
 *
 * `GET_NOTIFICATIONS` selects `TextActivity` and `ListActivity` only, so a
 * notification about a liked or replied-to **message** activity arrives as that
 * `{}`.
 *
 * This node used to be [ProfileActivity], whose `id` has no default, so Moshi
 * refused the empty object with "Required value 'id' missing at
 * $.data.Page.notifications[3].activity" - for the *whole page*. One such
 * notification made the inbox unrenderable on every retry, and a retry could
 * never help because the same rows come back. Every field is nullable here for
 * the same reason the union is one flat node rather than a polymorphic
 * hierarchy: an unknown or uncovered member may cost its own row's detail, never
 * the page. The notification's own `activityId` is non-null in the schema, so the
 * row still draws (from `context`) and still opens the right target.
 */
@JsonClass(generateAdapter = true)
data class NotificationActivityNode(
    val id: Int? = null,
    @Json(name = "__typename") val typename: String? = null,
    val type: String? = null,
    val text: String? = null,
    val status: String? = null,
    val progress: String? = null,
    val createdAt: Int? = null,
    val siteUrl: String? = null,
    val user: FollowUser? = null,
    val media: MediaNode? = null
)

/**
 * The staff member or character a submission notification is about.
 *
 * Those two union members carry no media: the subject of the row is the entry
 * the viewer submitted, and the entry is a person. Both GraphQL types expose the
 * same shape, so one flat node reads either, the way [PersonName] already reads
 * `CharacterName` and `StaffName`.
 */
@JsonClass(generateAdapter = true)
data class NotificationPersonNode(
    val id: Int,
    val name: PersonName? = null,
    val image: PersonImage? = null
)

@JsonClass(generateAdapter = true)
data class NotificationThreadNode(
    val id: Int,
    val title: String? = null,
    val siteUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class NotificationCommentNode(
    val id: Int,
    val comment: String? = null,
    val siteUrl: String? = null,
    val createdAt: Int? = null,
    val user: FollowUser? = null
)

@JsonClass(generateAdapter = true)
data class NotificationsViewer(
    val unreadNotificationCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class NotificationsPage(
    val pageInfo: PageInfo? = null,
    val notifications: List<NotificationNode>? = null
)

@JsonClass(generateAdapter = true)
data class NotificationsData(
    @Json(name = "Viewer") val viewer: NotificationsViewer? = null,
    @Json(name = "Page") val page: NotificationsPage? = null
)

/** One wire page plus the server count that seeds the first local baseline. */
data class NotificationPage(
    val notifications: List<com.anisequel.domain.notifications.InboxNotification>,
    val hasMore: Boolean,
    val serverUnreadCount: Int?
)