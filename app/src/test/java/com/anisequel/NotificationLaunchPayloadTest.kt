package com.anisequel

import com.anisequel.data.notifications.NotificationLaunchPayload
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android delivers a notification tap into a killed process as a *restored*
 * Activity, so `onCreate` gets both a non-null `savedInstanceState` and the new
 * intent. The old fresh-launch guard read the extras only when the bundle was
 * null and otherwise restored the previous request, which is how a tap opened
 * the app wherever it was last left. These cases pin the discrimination between
 * that new payload and the identical intent a rotation replays.
 */
class NotificationLaunchPayloadTest {

    @Test
    fun `rotation replays the handled payload and is not consumed again`() {
        val token = NotificationLaunchPayload.token(
            route = "notifications/media/12?type=ANIME",
            ids = intArrayOf(41, 42),
            openInbox = false,
            openProfileActivity = false
        )
        assertFalse(
            NotificationLaunchPayload.isUnhandled(
                route = "notifications/media/12?type=ANIME",
                ids = intArrayOf(41, 42),
                openInbox = false,
                openProfileActivity = false,
                handledToken = token
            )
        )
    }

    @Test
    fun `a different route after process death is a new tap`() {
        val handled = NotificationLaunchPayload.token(
            route = "notifications/media/12?type=ANIME",
            ids = null,
            openInbox = false,
            openProfileActivity = false
        )
        assertTrue(
            NotificationLaunchPayload.isUnhandled(
                route = "notifications/thread/7?comment=-1",
                ids = null,
                openInbox = false,
                openProfileActivity = false,
                handledToken = handled
            )
        )
    }

    @Test
    fun `the same route with a different group is a new tap`() {
        val handled = NotificationLaunchPayload.token(
            route = "notifications/media/12?type=ANIME",
            ids = intArrayOf(41),
            openInbox = false,
            openProfileActivity = false
        )
        assertTrue(
            NotificationLaunchPayload.isUnhandled(
                route = "notifications/media/12?type=ANIME",
                ids = intArrayOf(41, 42),
                openInbox = false,
                openProfileActivity = false,
                handledToken = handled
            )
        )
    }

    @Test
    fun `the inbox shortcut alone is a payload`() {
        assertTrue(
            NotificationLaunchPayload.isUnhandled(
                route = null,
                ids = null,
                openInbox = true,
                openProfileActivity = false,
                handledToken = null
            )
        )
        val handled = NotificationLaunchPayload.token(null, null, openInbox = true, openProfileActivity = false)
        assertFalse(
            NotificationLaunchPayload.isUnhandled(
                route = null,
                ids = null,
                openInbox = true,
                openProfileActivity = false,
                handledToken = handled
            )
        )
    }

    @Test
    fun `an intent with no request is never consumed`() {
        assertFalse(
            NotificationLaunchPayload.isUnhandled(
                route = null,
                ids = null,
                openInbox = false,
                openProfileActivity = false,
                handledToken = null
            )
        )
    }

    @Test
    fun `a new intent without a route clears the pending alert destination`() {
        val activity = source("app/src/main/java/com/anisequel/MainActivity.kt")
        assertFalse(
            "reading an intent without a route returns before clearing the old pending route",
            activity.contains("?.takeIf { it.isNotBlank() }\n            ?: return")
        )
        assertTrue(activity.contains("pendingNotificationRoute = route"))
        assertTrue(activity.contains("route?.let { intent?.getIntArrayExtra(SystemNotifications.EXTRA_NOTIFICATION_IDS) }"))
        assertTrue(
            "a new intent latches widget/inbox flags instead of replacing the pending request",
            activity.contains(
                "openProfileActivityRequest = intent.getBooleanExtra(EXTRA_WIDGET_OPEN_ACTIVITY, false)"
            )
        )
    }

    private fun source(path: String): String =
        Regex("""/[*][\s\S]*?[*]/""")
            .replace(File(findProjectRoot(), path).readText()) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
