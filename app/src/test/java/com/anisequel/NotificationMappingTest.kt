package com.anisequel

import com.anisequel.data.model.MessageNode
import com.anisequel.data.model.NotificationCommentNode
import com.anisequel.data.model.NotificationNode
import com.anisequel.data.model.NotificationPersonNode
import com.anisequel.data.model.PersonImage
import com.anisequel.data.model.PersonName
import com.anisequel.data.model.NotificationThreadNode
import com.anisequel.data.model.NotificationsData
import com.anisequel.data.model.NotificationsPage
import com.anisequel.data.model.NotificationsViewer
import com.anisequel.data.model.PageInfo
import com.anisequel.data.repository.parseNotifications
import com.anisequel.domain.notifications.ActivityNotification
import com.anisequel.domain.notifications.AiringNotification
import com.anisequel.domain.notifications.CharacterSubmissionNotification
import com.anisequel.domain.notifications.FollowNotification
import com.anisequel.domain.notifications.MessageNotification
import com.anisequel.domain.notifications.NotificationKind
import com.anisequel.domain.notifications.NotificationTarget
import com.anisequel.domain.notifications.StaffSubmissionNotification
import com.anisequel.domain.notifications.ThreadNotification
import com.anisequel.domain.notifications.UnknownNotification
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wire-to-domain boundary.
 *
 * A notification union grows without this build, and one unreadable member must
 * not take the page down with it. These cases pin the three outcomes a row can
 * have: a known type mapped to its domain shape, an unknown type kept as a
 * visible fallback, and a duplicate id collapsed without disturbing the order.
 */
class NotificationMappingTest {

    @Test
    fun `known types map without asking the UI to read a typename`() {
        val data = NotificationsData(
            viewer = NotificationsViewer(unreadNotificationCount = 4),
            page = NotificationsPage(
                pageInfo = PageInfo(hasNextPage = false),
                notifications = listOf(
                    NotificationNode(
                        id = 5,
                        typename = "AiringNotification",
                        type = "AIRING",
                        createdAt = 100,
                        episode = 3,
                        contexts = listOf("Episode 3")
                    ),
                    NotificationNode(
                        id = 6,
                        typename = "ActivityMessageNotification",
                        type = "ACTIVITY_MESSAGE",
                        createdAt = 200,
                        activityId = 11,
                        message = MessageNode(
                            id = 11,
                            message = "hello",
                            messengerId = 7
                        )
                    ),
                    NotificationNode(
                        id = 10,
                        typename = "ActivityReplyNotification",
                        type = "ACTIVITY_REPLY",
                        createdAt = 50,
                        context = "a reply",
                        activityId = null
                    )
                )
            )
        )

        val page = parseNotifications(data)

        assertEquals(3, page.notifications.size)
        assertTrue(page.notifications[0] is MessageNotification)
        assertTrue(page.notifications[1] is AiringNotification)
        val reply = page.notifications[2] as ActivityNotification
        assertEquals(NotificationKind.ACTIVITY_REPLY, reply.kind)
        assertEquals("a reply", reply.context)
        assertEquals(4, page.serverUnreadCount)
        assertFalse(page.hasMore)
    }

    @Test
    fun `follow requests and acceptances carry their kind, note, pending flag and target`() {
        val rows = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 20,
                            typename = "FollowRequestNotification",
                            type = "FOLLOW_REQUEST",
                            userId = 99,
                            pending = true,
                            note = "I loved your review",
                            context = "requested to follow you",
                            createdAt = 200,
                            user = com.anisequel.data.model.FollowUser(
                                id = 7,
                                name = "Requester",
                                avatar = com.anisequel.data.model.UserAvatar(large = "https://img/r.jpg")
                            )
                        ),
                        NotificationNode(
                            id = 21,
                            typename = "FollowRequestAcceptedNotification",
                            type = "FOLLOW_REQUEST_ACCEPTED",
                            userId = 42,
                            context = "accepted your follow request",
                            createdAt = 210,
                            user = com.anisequel.data.model.FollowUser(id = 8, name = "Approver")
                        ),
                        NotificationNode(
                            id = 22,
                            typename = "FollowRequestNotification",
                            type = "FOLLOW_REQUEST",
                            userId = 43,
                            pending = false,
                            note = "no sender payload",
                            createdAt = 220
                        )
                    )
                )
            )
        ).notifications

        val request = rows.first { it.id == 20 } as FollowNotification
        assertEquals(NotificationKind.FOLLOW_REQUEST, request.kind)
        assertEquals("I loved your review", request.note)
        assertEquals(true, request.pending)
        assertEquals(99, request.userId)
        assertEquals(NotificationTarget.User(7, "Requester"), request.target)

        val accepted = rows.first { it.id == 21 } as FollowNotification
        assertEquals(NotificationKind.FOLLOW_REQUEST_ACCEPTED, accepted.kind)
        assertEquals(NotificationTarget.User(8, "Approver"), accepted.target)

        val noActor = rows.first { it.id == 22 } as FollowNotification
        assertEquals(false, noActor.pending)
        assertEquals(NotificationTarget.User(43, null), noActor.target)
    }

    @Test
    fun `an unknown typename becomes a visible fallback not a dropped row`() {
        val data = NotificationsData(
            page = NotificationsPage(
                notifications = listOf(
                    NotificationNode(
                        id = 7,
                        typename = "FutureNotification",
                        type = "FUTURE",
                        createdAt = 300,
                        context = "something new"
                    )
                )
            )
        )

        val row = parseNotifications(data).notifications.single()
        assertTrue(row is UnknownNotification)
        assertEquals("FutureNotification", (row as UnknownNotification).typename)
        assertEquals("something new", row.context)
    }

    @Test
    fun `a union member without an id is skipped instead of failing the page`() {
        val page = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(id = null, typename = "FutureNotification", type = "FUTURE"),
                        NotificationNode(id = 12, typename = "FollowingNotification", type = "FOLLOWING")
                    )
                )
            )
        )

        assertEquals(listOf(12), page.notifications.map { it.id })
    }

    @Test
    fun `moshi accepts an unknown member that only carries a typename`() {
        val json = """
            {
              "Viewer": { "unreadNotificationCount": 1 },
              "Page": {
                "pageInfo": { "hasNextPage": false },
                "notifications": [ { "__typename": "FutureNotification" } ]
              }
            }
        """.trimIndent()
        val parsed = Moshi.Builder().build()
            .adapter(NotificationsData::class.java)
            .fromJson(json)

        val page = requireNotNull(parsed).page
        val node = requireNotNull(page).notifications?.single()
        assertEquals("FutureNotification", node?.typename)
        assertEquals(null, node?.id)
        assertTrue(parseNotifications(parsed).notifications.isEmpty())
    }

    @Test
    fun `a node with no typename is a fallback rather than a crash`() {
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(NotificationNode(id = 8, context = "bare"))
                )
            )
        ).notifications.single()

        assertTrue(row is UnknownNotification)
        assertEquals(NotificationKind.UNKNOWN, row.kind)
    }

    @Test
    fun `duplicate ids are collapsed and the page is sorted newest first`() {
        val duplicate = NotificationNode(
            id = 5,
            typename = "AiringNotification",
            type = "AIRING",
            createdAt = 100
        )
        val page = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        duplicate,
                        NotificationNode(id = 5, typename = "AiringNotification", type = "AIRING", createdAt = 100),
                        NotificationNode(id = 0, typename = "FollowingNotification", type = "FOLLOWING", createdAt = 999),
                        NotificationNode(
                            id = 9,
                            typename = "ThreadCommentLikeNotification",
                            type = "THREAD_COMMENT_LIKE",
                            createdAt = null,
                            thread = NotificationThreadNode(id = 2, title = "thread"),
                            comment = NotificationCommentNode(id = 3, comment = "comment")
                        )
                    )
                )
            )
        )

        assertEquals(listOf(5, 9), page.notifications.map { it.id })
        assertTrue(page.notifications[1] is ThreadNotification)
        assertNull(page.notifications[1].createdAt)
    }

    @Test
    fun `a thread comment uses the canonical URL instead of a guessed anchor`() {
        val commentUrl = "https://anilist.co/forum/thread/2/comment/3"
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 10,
                            typename = "ThreadCommentReplyNotification",
                            type = "THREAD_COMMENT_REPLY",
                            createdAt = 10,
                            thread = NotificationThreadNode(
                                id = 2,
                                title = "thread",
                                siteUrl = "https://anilist.co/forum/thread/2"
                            ),
                            comment = NotificationCommentNode(
                                id = 3,
                                comment = "reply",
                                siteUrl = commentUrl,
                                createdAt = 9
                            )
                        )
                    )
                )
            )
        ).notifications.single() as ThreadNotification

        val target = row.target as NotificationTarget.Thread
        assertEquals(commentUrl, target.siteUrl)
        assertEquals("reply", target.commentText)
        assertEquals(9, target.commentCreatedAt ?: 0)
    }

    @Test
    fun `a page with no notifications still reports its server count`() {
        val page = parseNotifications(
            NotificationsData(
                viewer = NotificationsViewer(unreadNotificationCount = 2),
                page = NotificationsPage(notifications = null)
            )
        )

        assertTrue(page.notifications.isEmpty())
        assertEquals(2, page.serverUnreadCount)
        // No pageInfo and no rows: the conservative answer is no further pages.
        assertFalse(page.hasMore)
    }

    @Test
    fun `a full page without pageInfo is treated as having more`() {
        val rows = (1..25).map { id ->
            NotificationNode(id = id, typename = "FollowingNotification", type = "FOLLOWING", createdAt = id)
        }
        val page = parseNotifications(NotificationsData(page = NotificationsPage(notifications = rows)))

        assertTrue(page.hasMore)
    }
    @Test
    fun `every documented union member maps to a named kind`() {
        // One row per NotificationUnion member in the live schema. The enum is
        // the stable half, so each pair is the exact `type` AniList sends.
        val cases = listOf(
            "AiringNotification" to "AIRING",
            "FollowingNotification" to "FOLLOWING",
            "FollowRequestNotification" to "FOLLOW_REQUEST",
            "FollowRequestAcceptedNotification" to "FOLLOW_REQUEST_ACCEPTED",
            "ActivityMessageNotification" to "ACTIVITY_MESSAGE",
            "ActivityMentionNotification" to "ACTIVITY_MENTION",
            "ActivityReplyNotification" to "ACTIVITY_REPLY",
            "ActivityReplySubscribedNotification" to "ACTIVITY_REPLY_SUBSCRIBED",
            "ActivityLikeNotification" to "ACTIVITY_LIKE",
            "ActivityReplyLikeNotification" to "ACTIVITY_REPLY_LIKE",
            "ThreadCommentMentionNotification" to "THREAD_COMMENT_MENTION",
            "ThreadCommentReplyNotification" to "THREAD_COMMENT_REPLY",
            // Yes, the server answers THREAD_SUBSCRIBED for the object named
            // ThreadCommentSubscribedNotification. This pair is the regression
            // pin for mapping the longer spelling only.
            "ThreadCommentSubscribedNotification" to "THREAD_SUBSCRIBED",
            "ThreadCommentLikeNotification" to "THREAD_COMMENT_LIKE",
            "ThreadLikeNotification" to "THREAD_LIKE",
            "RelatedMediaAdditionNotification" to "RELATED_MEDIA_ADDITION",
            "MediaDataChangeNotification" to "MEDIA_DATA_CHANGE",
            "MediaMergeNotification" to "MEDIA_MERGE",
            "MediaDeletionNotification" to "MEDIA_DELETION",
            "MediaSubmissionUpdateNotification" to "MEDIA_SUBMISSION_UPDATE",
            "StaffSubmissionUpdateNotification" to "STAFF_SUBMISSION_UPDATE",
            "CharacterSubmissionUpdateNotification" to "CHARACTER_SUBMISSION_UPDATE"
        )
        val expected = mapOf(
            "AiringNotification" to NotificationKind.AIRING,
            "FollowingNotification" to NotificationKind.FOLLOWING,
            "FollowRequestNotification" to NotificationKind.FOLLOW_REQUEST,
            "FollowRequestAcceptedNotification" to NotificationKind.FOLLOW_REQUEST_ACCEPTED,
            "ActivityMessageNotification" to NotificationKind.ACTIVITY_MESSAGE,
            "ActivityMentionNotification" to NotificationKind.ACTIVITY_MENTION,
            "ActivityReplyNotification" to NotificationKind.ACTIVITY_REPLY,
            "ActivityReplySubscribedNotification" to NotificationKind.ACTIVITY_REPLY_SUBSCRIBED,
            "ActivityLikeNotification" to NotificationKind.ACTIVITY_LIKE,
            "ActivityReplyLikeNotification" to NotificationKind.ACTIVITY_REPLY_LIKE,
            "ThreadCommentMentionNotification" to NotificationKind.THREAD_COMMENT_MENTION,
            "ThreadCommentReplyNotification" to NotificationKind.THREAD_COMMENT_REPLY,
            "ThreadCommentSubscribedNotification" to NotificationKind.THREAD_COMMENT_SUBSCRIBED,
            "ThreadCommentLikeNotification" to NotificationKind.THREAD_COMMENT_LIKE,
            "ThreadLikeNotification" to NotificationKind.THREAD_LIKE,
            "RelatedMediaAdditionNotification" to NotificationKind.RELATED_MEDIA_ADDITION,
            "MediaDataChangeNotification" to NotificationKind.MEDIA_DATA_CHANGE,
            "MediaMergeNotification" to NotificationKind.MEDIA_MERGE,
            "MediaDeletionNotification" to NotificationKind.MEDIA_DELETION,
            "MediaSubmissionUpdateNotification" to NotificationKind.MEDIA_SUBMISSION_UPDATE,
            "StaffSubmissionUpdateNotification" to NotificationKind.STAFF_SUBMISSION_UPDATE,
            "CharacterSubmissionUpdateNotification" to NotificationKind.CHARACTER_SUBMISSION_UPDATE
        )
        val rows = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = cases.mapIndexed { index, (typename, type) ->
                        NotificationNode(id = index + 1, typename = typename, type = type, createdAt = index)
                    }
                )
            )
        ).notifications.associateBy { it.id }

        assertEquals(cases.size, rows.size)
        cases.forEachIndexed { index, (typename, _) ->
            assertEquals(expected.getValue(typename), rows.getValue(index + 1).kind)
        }
    }

    @Test
    fun `a subscription update is mapped by its typename when the enum is absent`() {
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 3,
                            typename = "ThreadCommentSubscribedNotification",
                            thread = NotificationThreadNode(id = 2, title = "thread"),
                            comment = NotificationCommentNode(id = 4, comment = "reply")
                        )
                    )
                )
            )
        ).notifications.single()

        assertEquals(NotificationKind.THREAD_COMMENT_SUBSCRIBED, row.kind)
        assertTrue(row is ThreadNotification)
    }

    @Test
    fun `the thread subscribed wire enum does not fall to the unknown row`() {
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 5,
                            type = "THREAD_SUBSCRIBED",
                            thread = NotificationThreadNode(id = 2, title = "thread"),
                            comment = NotificationCommentNode(id = 4, comment = "reply")
                        )
                    )
                )
            )
        ).notifications.single()

        assertTrue(row is ThreadNotification)
        assertEquals(NotificationKind.THREAD_COMMENT_SUBSCRIBED, row.kind)
    }

    @Test
    fun `a staff submission keeps the staff member and its verdict`() {
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 41,
                            typename = "StaffSubmissionUpdateNotification",
                            type = "STAFF_SUBMISSION_UPDATE",
                            createdAt = 90,
                            status = "ACCEPTED",
                            notes = "Looks good",
                            contexts = listOf("Staff submission"),
                            staff = NotificationPersonNode(
                                id = 42,
                                name = PersonName(full = "Yoshida"),
                                image = PersonImage(large = "https://img.example/s.jpg")
                            )
                        )
                    )
                )
            )
        ).notifications.single() as StaffSubmissionNotification

        assertEquals(NotificationKind.STAFF_SUBMISSION_UPDATE, row.kind)
        assertEquals(42, row.staffId)
        assertEquals("ACCEPTED", row.status)
        assertEquals("Looks good", row.notes)
        assertEquals("Yoshida", row.actor?.name)
        assertEquals("https://img.example/s.jpg", row.actor?.avatarUrl)
        assertEquals(NotificationTarget.None, row.target)
    }

    @Test
    fun `a character submission is visible without a type field`() {
        val row = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    notifications = listOf(
                        NotificationNode(
                            id = 51,
                            typename = "CharacterSubmissionUpdateNotification",
                            createdAt = 70,
                            status = "REJECTED",
                            character = NotificationPersonNode(
                                id = 52,
                                name = PersonName(native = "主人公")
                            )
                        )
                    )
                )
            )
        ).notifications.single() as CharacterSubmissionNotification

        assertEquals(NotificationKind.CHARACTER_SUBMISSION_UPDATE, row.kind)
        assertEquals(52, row.characterId)
        assertEquals("主人公", row.actor?.name)
        assertNull(row.actor?.avatarUrl)
    }

    @Test
    fun `pageInfo decides whether another page exists`() {
        val page = parseNotifications(
            NotificationsData(
                page = NotificationsPage(
                    pageInfo = PageInfo(hasNextPage = true),
                    notifications = listOf(
                        NotificationNode(id = 1, typename = "FollowingNotification", type = "FOLLOWING")
                    )
                )
            )
        )

        assertTrue(page.hasMore)
    }

    /**
     * The regression pin for the inbox that would not load.
     *
     * `activity` is an `ActivityUnion` - TextActivity | ListActivity |
     * MessageActivity - and the inbox document selects the first two, so a
     * notification about a liked or replied-to **message** carries an empty
     * `activity` object. That is the live endpoint's own serialisation of a
     * union member no fragment covers: verified with a public query, three
     * `type_in: [TEXT]` rows and only a ListActivity fragment answered
     * `"activities": [{}, {}, {}]`, not nulls.
     *
     * Decoded as `ProfileActivity`, whose `id` has no default, that object made
     * Moshi reject the *entire page* ("Required value 'id' missing at
     * $.data.Page.notifications[3].activity"), so one such notification left the
     * inbox showing its error state on every retry - the retry re-sent the same
     * request and got the same rows back.
     *
     * This test decodes real JSON rather than building the node by hand, because
     * the defect lived in the Moshi adapter and a hand-built node cannot express
     * it.
     */
    @Test
    fun `an activity no fragment covers decodes instead of failing the page`() {
        val json = """
            {
              "Viewer": { "unreadNotificationCount": 2 },
              "Page": {
                "pageInfo": { "hasNextPage": false },
                "notifications": [
                  {
                    "__typename": "ActivityLikeNotification",
                    "id": 91,
                    "type": "ACTIVITY_LIKE",
                    "activityId": 555,
                    "context": "liked your activity",
                    "createdAt": 100,
                    "user": { "id": 7, "name": "Someone", "avatar": { "large": "https://img/u.jpg" } },
                    "activity": {}
                  },
                  {
                    "__typename": "ActivityReplyNotification",
                    "id": 92,
                    "type": "ACTIVITY_REPLY",
                    "activityId": 777,
                    "context": "replied to your activity",
                    "createdAt": 200,
                    "user": { "id": 8, "name": "Other" },
                    "activity": {
                      "id": 777,
                      "type": "ANIME_LIST",
                      "status": "completed",
                      "progress": "12 of 12",
                      "createdAt": 190,
                      "siteUrl": "https://anilist.co/activity/777",
                      "user": { "id": 9, "name": "Author" },
                      "media": {
                        "id": 44,
                        "type": "ANIME",
                        "title": { "romaji": "A Title" },
                        "coverImage": { "large": "https://img/44.jpg" }
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val decoded = Moshi.Builder().build()
            .adapter(NotificationsData::class.java)
            .fromJson(json)
        val rows = parseNotifications(requireNotNull(decoded)).notifications

        // Both rows survive: the uncovered activity costs its own row detail, not
        // the page, and the page stays newest-first.
        assertEquals(listOf(92, 91), rows.map { it.id })

        val reply = rows[0] as ActivityNotification
        assertEquals(NotificationKind.ACTIVITY_REPLY, reply.kind)
        assertEquals(777, reply.activityId)
        assertEquals(44, reply.media?.id)
        assertEquals(NotificationTarget.Activity(777, 44), reply.target)

        val like = rows[1] as ActivityNotification
        assertEquals(NotificationKind.ACTIVITY_LIKE, like.kind)
        assertEquals(555, like.activityId)
        // The notification's own `context` and non-null `activityId` are what the
        // row still draws and opens; the uncovered body is simply absent.
        assertEquals("liked your activity", like.context)
        assertNull(like.activityText)
        assertNull(like.activityUrl)
        assertEquals("Someone", like.actor?.name)
        assertEquals(NotificationTarget.Activity(555, null), like.target)
    }

    @Test
    fun `a covered activity keeps its body and link`() {
        val json = """
            {
              "Page": {
                "pageInfo": { "hasNextPage": false },
                "notifications": [
                  {
                    "__typename": "ActivityMentionNotification",
                    "id": 61,
                    "type": "ACTIVITY_MENTION",
                    "activityId": 888,
                    "context": "mentioned you",
                    "createdAt": 40,
                    "activity": {
                      "id": 888,
                      "type": "TEXT",
                      "text": "the post body",
                      "createdAt": 30,
                      "siteUrl": "https://anilist.co/activity/888"
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val decoded = Moshi.Builder().build()
            .adapter(NotificationsData::class.java)
            .fromJson(json)
        val row = parseNotifications(requireNotNull(decoded)).notifications.single()
            as ActivityNotification

        assertEquals(888, row.activityId)
        assertEquals("the post body", row.activityText)
        assertEquals("https://anilist.co/activity/888", row.activityUrl)
        assertEquals(NotificationTarget.Activity(888, null), row.target)
    }
}
