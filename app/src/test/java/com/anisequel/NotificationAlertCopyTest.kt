package com.anisequel

import com.anisequel.domain.notifications.ActivityNotification
import com.anisequel.domain.notifications.AiringNotification
import com.anisequel.domain.notifications.CharacterSubmissionNotification
import com.anisequel.domain.notifications.FollowNotification
import com.anisequel.domain.notifications.InboxNotification
import com.anisequel.domain.notifications.NotificationActor
import com.anisequel.domain.notifications.NotificationAlertTone
import com.anisequel.domain.notifications.NotificationDestinations
import com.anisequel.domain.notifications.NotificationKind
import com.anisequel.domain.notifications.NotificationMedia
import com.anisequel.domain.notifications.StaffSubmissionNotification
import com.anisequel.domain.notifications.buildNotificationAlertDraft
import com.anisequel.domain.notifications.groupNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The tray copy for the two person-submission notifications.
 *
 * AniList documents `StaffSubmissionUpdateNotification` and
 * `CharacterSubmissionUpdateNotification` as first-class union members. They are
 * not media submissions: the payload carries a staff or character entry, so a
 * tap cannot open a title sheet and the copy has to name the entry instead.
 * The query had no fragment for either, so the response carried no id and the
 * mapper dropped both before they could be drawn or alert; there was nothing
 * for `buildNotificationAlertDraft` to post. The mapping and the copy are both
 * pinned here now.
 */
class NotificationAlertCopyTest {

    private fun staff(
        id: Int = 31,
        status: String? = "PENDING",
        notes: String? = "Portal art",
        actorName: String? = "Yamada"
    ): StaffSubmissionNotification = StaffSubmissionNotification(
        id = id,
        createdAt = 1_700_000_000,
        actor = actorName?.let { NotificationActor(id = 9, name = it, avatarUrl = null) },
        staffId = 44,
        status = status,
        notes = notes,
        contexts = listOf("Context line")
    )

    private fun character(
        id: Int = 32,
        status: String? = null,
        notes: String? = null,
        actorName: String? = null
    ): CharacterSubmissionNotification = CharacterSubmissionNotification(
        id = id,
        createdAt = 1_700_000_001,
        actor = actorName?.let { NotificationActor(id = 10, name = it, avatarUrl = null) },
        characterId = 77,
        status = status,
        notes = notes,
        contexts = emptyList()
    )

    private fun draft(notification: InboxNotification) =
        buildNotificationAlertDraft(groupNotifications(listOf(notification)) { true }.single())

    @Test
    fun `a staff submission names the entry and reads as a submission`() {
        val alert = draft(staff())
        assertNotNull(alert)
        assertEquals("Submission update", alert!!.title)
        // "Yamada is Pending" described the person; the status is the entry's.
        assertEquals("Yamada's staff submission is Pending.", alert.text)
        assertEquals("Portal art", alert.expandedText)
        assertEquals(NotificationAlertTone.STATUS, alert.tone)
        // The inbox hosts no staff sheet, so the safe destination is the inbox.
        assertEquals(NotificationDestinations.INBOX, alert.route)
        assertEquals(listOf(31), alert.notificationIds)
    }

    @Test
    fun `a character submission without a status falls back to updated`() {
        val alert = draft(character())
        assertNotNull(alert)
        assertEquals("Your character submission was updated.", alert!!.text)
        assertEquals(NotificationDestinations.INBOX, alert.route)
    }

    @Test
    fun `a character submission with an actor and a status names both`() {
        val alert = draft(character(status = "REJECTED", actorName = "Ana"))
        assertNotNull(alert)
        assertEquals("Ana's character submission is Rejected.", alert!!.text)
    }

    @Test
    fun `a person submission without an actor still describes the status`() {
        val alert = draft(staff(actorName = null))
        assertNotNull(alert)
        assertEquals("Your staff submission is Pending.", alert!!.text)
    }

    @Test
    fun `a blank status and blank notes do not produce an empty alert`() {
        val alert = draft(staff(status = "  ", notes = "  "))
        assertNotNull(alert)
        assertEquals("Your staff submission was updated.", alert!!.text)
        assertNull(alert.expandedText)
    }

    @Test
    fun `an airing alert carries the title cover`() {
        val alert = draft(
            AiringNotification(
                id = 41,
                createdAt = 1_700_000_000,
                episode = 12,
                media = NotificationMedia(
                    id = 5,
                    title = "Frieren",
                    coverUrl = "https://img.example/frieren.jpg",
                    type = "ANIME"
                )
            )
        )
        assertNotNull(alert)
        assertEquals("https://img.example/frieren.jpg", alert!!.imageUrl)
    }

    @Test
    fun `an activity alert prefers the title cover over the actor avatar`() {
        val alert = draft(
            ActivityNotification(
                id = 42,
                kind = NotificationKind.ACTIVITY_LIKE,
                createdAt = 1_700_000_000,
                actor = NotificationActor(9, "Ana", "https://img.example/ana.jpg"),
                activityId = 7,
                context = "liked your activity",
                activityText = null,
                activityUrl = null,
                media = NotificationMedia(
                    id = 5,
                    title = "Frieren",
                    coverUrl = "https://img.example/frieren.jpg",
                    type = "ANIME"
                )
            )
        )
        assertNotNull(alert)
        assertEquals("https://img.example/frieren.jpg", alert!!.imageUrl)
    }

    @Test
    fun `a social alert falls back to the actor avatar when there is no cover`() {
        val alert = draft(
            FollowNotification(
                id = 43,
                createdAt = 1_700_000_000,
                actor = NotificationActor(9, "Ana", "https://img.example/ana.jpg"),
                context = null
            )
        )
        assertNotNull(alert)
        assertEquals("https://img.example/ana.jpg", alert!!.imageUrl)
    }

    @Test
    fun `a follow request alert names the request and prefers the note`() {
        val alert = draft(
            FollowNotification(
                id = 45,
                kind = NotificationKind.FOLLOW_REQUEST,
                createdAt = 1_700_000_000,
                actor = NotificationActor(9, "Ana", null),
                context = "requested to follow you",
                note = "I loved your reviews",
                pending = true
            )
        )
        assertNotNull(alert)
        assertEquals("Ana requested to follow you", alert!!.title)
        assertEquals("I loved your reviews", alert.text)
        assertNull(alert.expandedText)
    }

    @Test
    fun `a follow request without a note falls back to context`() {
        val alert = draft(
            FollowNotification(
                id = 46,
                kind = NotificationKind.FOLLOW_REQUEST,
                createdAt = 1_700_000_000,
                actor = NotificationActor(9, "Ana", null),
                context = "requested to follow you"
            )
        )
        assertNotNull(alert)
        assertEquals("Ana requested to follow you", alert!!.title)
        assertEquals("requested to follow you", alert.text)
    }

    @Test
    fun `an accepted follow request says the request was accepted`() {
        val alert = draft(
            FollowNotification(
                id = 47,
                kind = NotificationKind.FOLLOW_REQUEST_ACCEPTED,
                createdAt = 1_700_000_000,
                actor = NotificationActor(9, "Ana", null),
                context = "accepted your follow request"
            )
        )
        assertNotNull(alert)
        assertEquals("Ana accepted your follow request", alert!!.title)
        assertEquals("accepted your follow request", alert.text)
    }

    @Test
    fun `a blank cover url is omitted rather than posted`() {
        val alert = draft(
            AiringNotification(
                id = 44,
                createdAt = 1_700_000_000,
                episode = 1,
                media = NotificationMedia(5, "Frieren", "  ", "ANIME")
            )
        )
        assertNotNull(alert)
        assertNull(alert!!.imageUrl)
    }
}
