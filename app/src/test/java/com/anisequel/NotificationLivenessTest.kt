package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two things that made background alerts go quiet, and the clock that made the
 * inbox lie about how long ago a row arrived.
 *
 * ## Why these are source assertions
 *
 * The worker is a `CoroutineWorker`: its decisions come from WorkManager's
 * `runAttemptCount`, the stored session and the DataStore preferences, and there is
 * no WorkManager test runtime in this module. The failures are not exceptions -
 * they are silence. A run that cannot read a session used to cancel the unique
 * periodic request, so every later check was gone until the app was opened again;
 * a run whose retries were spent used to return success *before* checking, so a
 * whole period passed with nothing posted and nothing recorded. Both look exactly
 * like an account with no new activity, which is why neither was noticed. Pinning
 * the decision in the file is the only check available here, in the same spirit as
 * `InfoFloatingBarKeyingTest`.
 */
class NotificationLivenessTest {

    private val worker =
        source("app/src/main/java/com/anisequel/data/notifications/NotificationCheckWorker.kt")
    private val centre =
        source("app/src/main/java/com/anisequel/ui/screens/notifications/NotificationCenterScreen.kt")
    private val settingsPage =
        source("app/src/main/java/com/anisequel/ui/screens/settings/NotificationSettingsPage.kt")
    private val settingsCard =
        source("app/src/main/java/com/anisequel/ui/screens/settings/NotificationAlertPreferencesCard.kt")
    private val settings
        get() = settingsPage + "\n" + settingsCard

    @Test
    fun `a run that cannot read a session leaves the schedule alone`() {
        val skip = worker.indexOf("skip: no stored session")
        assertTrue("the no-session branch is gone; read the worker before changing this", skip >= 0)
        val firstCancel = worker.indexOf("NotificationAlertsScheduler.cancel")
        assertTrue("the worker no longer cancels anything, so this guard proves nothing", firstCancel >= 0)
        assertTrue(
            "a run that cannot read a session cancels the unique periodic request again: " +
                "the alerts stop arriving and nothing says why",
            skip < firstCancel
        )
        // The authoritative cancellation stays: alerts switched off in Settings.
        assertTrue(
            "turning background alerts off no longer stops the scheduled work",
            worker.contains("if (!preferences.enabled)")
        )
    }

    @Test
    fun `only an invalid session may cancel the schedule`() {
        assertTrue(
            "the worker lost the server's explicit session verdict",
            worker.contains("outcome.invalidSession")
        )
        val retry = worker.substringAfter("private fun retryOrGiveUp")
        assertFalse(
            "a non-retryable failure cancels the unique periodic request again",
            retry.contains("NotificationAlertsScheduler.cancel")
        )
    }

    @Test
    fun `settings do not draw alerts as off before the store answers`() {
        assertTrue(
            "the alert preferences start with a guessed value instead of null",
            settings.contains("initialValue = null as NotificationAlertPreferences?")
        )
        assertTrue(
            "the master switch is drawn before the stored preference arrives",
            settings.contains("alertPreferences?.enabled == true")
        )
        assertTrue(
            "the background card is not gated on the loaded preferences",
            settings.contains("alertPreferences?.let { alerts ->")
        )
    }

    @Test
    fun `spent retries record a failure instead of skipping the check`() {
        assertTrue(
            "giving up no longer ends the run as a failure",
            worker.contains("runAttemptCount + 1 >= MAX_ATTEMPTS -> Result.failure()")
        )
        assertFalse(
            "the give-up guard is back in front of the check, so an exhausted period " +
                "posts nothing and reports nothing",
            worker.contains("if (runAttemptCount >= MAX_ATTEMPTS)")
        )
    }

    @Test
    fun `the inbox clock keeps ticking while the screen is open`() {
        assertTrue(
            "the inbox reads its relative labels against the shared minute clock",
            centre.contains("rememberNowEpochSecond()")
        )
        assertTrue(
            "the clock is no longer rebuilt from the epoch second it ticks",
            centre.contains("Instant.ofEpochSecond(nowEpochSecond)")
        )
        assertFalse(
            "the clock is frozen at the page arrival again: every \"Nm ago\" on a " +
                "screen left open then stays wrong",
            centre.contains("remember(state.items, state.refreshing) { Instant.now() }")
        )
    }

    @Test
    fun `a posted alert carries its cover when one is available`() {
        val alerts = source("app/src/main/java/com/anisequel/data/notifications/NotificationAlerts.kt")
        assertTrue(
            "the alert never loads the draft's image, so the tray has no cover",
            alerts.contains("loadCover(draft.imageUrl)")
        )
        assertTrue(
            "the cover is not set as the collapsed large icon",
            alerts.contains("setLargeIcon(cover)")
        )
        assertTrue(
            "the cover is not shown as the expanded picture",
            alerts.contains("BigPictureStyle()") && alerts.contains("bigPicture(cover)")
        )
        assertFalse(
            "the image client carries the AniList auth interceptor, which must never " +
                "see a public CDN request",
            alerts.contains("AuthInterceptor")
        )
    }

    @Test
    fun `a permission revoked mid-post is contained per draft`() {
        val system =
            source("app/src/main/java/com/anisequel/data/notifications/SystemNotifications.kt")
        val alerts = source("app/src/main/java/com/anisequel/data/notifications/NotificationAlerts.kt")
        assertTrue(
            "the test post does not guard its notify call",
            system.contains("postNotificationSafely { manager.notify(TEST_NOTIFICATION_ID, notification) }")
        )
        assertTrue(
            "the alert loop checks the runtime permission only before the loop",
            alerts.contains("if (!SystemNotifications.hasRuntimePermission(context)) return posted")
        )
        assertTrue(
            "an alert post failure is not turned into fewer posted drafts",
            alerts.contains("if (!delivered) return posted")
        )
    }

    @Test
    fun `cancelling alerts removes only owned tray entries`() {
        val alerts = source("app/src/main/java/com/anisequel/data/notifications/NotificationAlerts.kt")
        assertTrue(alerts.contains("manager.activeNotifications.forEach"))
        assertTrue(alerts.contains("isOwnedAlertNotification("))
        assertTrue(alerts.contains("manager.cancel(active.tag, active.id)"))
        assertFalse(
            "cancelAll deletes notifications that do not belong to the alert pipeline",
            alerts.contains("?.cancelAll()")
        )
    }

    @Test
    fun `cover work and duplicate ids are bounded and order independent`() {
        val alerts = source("app/src/main/java/com/anisequel/data/notifications/NotificationAlerts.kt")
        assertTrue(alerts.contains("COVER_FETCH_BUDGET_MILLIS"))
        assertTrue(alerts.contains("remainingCoverFetchMillis(deadlineNanos)"))
        assertTrue(alerts.contains("readCappedBytes(body.source(), body.contentLength())"))
        assertTrue(alerts.contains("notificationIdsMatch("))
    }

    @Test
    fun `the worker binds the remembered account to the current token`() {
        assertTrue(
            worker.contains("val tokenFingerprint = NotificationSessionBinding.fingerprint(accessToken)")
        )
        assertTrue(worker.contains("alertStore.activeAccountId(tokenFingerprint)"))
        assertTrue(worker.contains("alertStore.recordActiveAccount(viewer.id, tokenFingerprint)"))
        assertFalse(worker.contains("alertStore.activeAccountId()"))
    }

    @Test
    fun `notification settings can be configured before alerts are on`() {
        assertTrue(
            "the background category switches are disabled until the master switch is on",
            settings.contains("enabled = enabledForAccount")
        )
        assertFalse(
            "the schedule chips are hidden until alerts are on, so the page cannot be " +
                "configured before enabling",
            settings.contains("Turn background alerts on to choose a schedule")
        )
        assertTrue(
            "the schedule chips are not drawn at all",
            settings.contains("NotificationAlertPreferences.INTERVAL_CHOICES.forEach")
        )
    }

    @Test
    fun `a permission handoff finishes the pending enable instead of dropping it`() {
        assertTrue(
            "returning from system settings no longer evaluates the pending enable",
            settingsPage.contains("awaitingSettingsGrant && settingsHandoffPaused")
        )
        assertTrue(
            "a grant made in system settings cannot finish the enable the master switch asked for",
            settingsPage.contains(
                "fresh == SystemNotifications.ChannelStatus.ALLOWED && enableAfterGrant ->"
            )
        )
        assertTrue(
            "granting the permission while alerts are already on no longer wakes the blocked check",
            settingsPage.contains("} else if (enabled) {") &&
                settingsPage.contains("NotificationAlertsScheduler.checkNow(context)")
        )
        val permanentDenialBranch = settingsPage
            .substringAfter("Android will not show the permission dialog again")
            .substringBefore("openSettingsForPendingEnable()")
        assertTrue(
            "the permanent-denial callback no longer hands off to Settings",
            settingsPage.contains("openSettingsForPendingEnable()")
        )
        assertFalse(
            "the permanent-denial callback clears enableAfterGrant before opening settings",
            permanentDenialBranch.contains("enableAfterGrant = false")
        )
    }

    @Test
    fun `a cold-start account switch clears the previous account's tray`() {
        val wiring = source(
            "app/src/main/java/com/anisequel/ui/navigation/NotificationAlertWiring.kt"
        )
        assertTrue(
            "the effect trusts only its in-memory lastAccount, which resets to null after process death",
            wiring.contains("store.lastRecordedAccountId()")
        )
        assertTrue(
            "a persisted account mismatch is not passed to the tray-clearing decision",
            wiring.contains("NotificationSessionBinding.shouldClearPostedAlerts(")
        )
    }

    @Test
    fun `alert settings expose a history reset and warn when every category is off`() {
        assertTrue(
            "settings cannot reset a stuck delivery cursor",
            settingsPage.contains("alertStore.resetDeliveryState(viewer.id)") &&
                settingsCard.contains("onResetDelivery")
        )
        assertTrue(
            "all categories off is allowed silently even though no alert can post",
            settingsPage.contains("anyCategoryEnabled = alerts.anyCategoryEnabled") &&
                settingsCard.contains("if (!anyCategoryEnabled)")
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
