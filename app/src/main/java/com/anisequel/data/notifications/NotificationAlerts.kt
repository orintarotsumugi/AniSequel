package com.anisequel.data.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import com.anisequel.MainActivity
import com.anisequel.R
import com.anisequel.domain.notifications.NotificationAlertDraft
import com.anisequel.domain.notifications.NotificationAlertTone
import com.anisequel.domain.notifications.NotificationDestinations
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The only place a real event notification is posted.
 *
 * Everything here is chosen for replacement rather than accumulation:
 *
 *  - the tray id is derived from the group key, so a newer like on the same
 *    activity updates one notification instead of stacking a second;
 *  - an update is only silent when the active notification already carries the
 *    exact same event ids. `setOnlyAlertOnce` used to cover retries, but it also
 *    silenced a genuinely new like folded into the same group, so a group could
 *    grow all day without ever making another sound;
 *  - the tap payload is the in-app route plus every id in the group, so the
 *    destination survives the process being killed between the post and the tap.
 *
 * `VISIBILITY_PRIVATE` is deliberate: message and comment previews are shown
 * when the phone is unlocked, but a secure lock screen shows the app name and
 * title rather than the body of somebody's private reply.
 */
internal object NotificationAlerts {

    fun sink(context: Context): NotificationDeliverySink = object : NotificationDeliverySink {
        override fun canDeliver(): Boolean = canPost(context)
        override fun deliver(drafts: List<NotificationAlertDraft>): Int = post(context, drafts)
    }

    fun canPost(context: Context): Boolean = SystemNotifications.isEnabled(context)

    /**
     * Posts each draft, newest last, and returns how many landed.
     *
     * The caller only stores the new delivery cursor when this returns; if it
     * throws, nothing is marked delivered and the next run retries under the
     * same ids.
     */
    fun post(context: Context, drafts: List<NotificationAlertDraft>): Int {
        if (drafts.isEmpty()) return 0
        if (!canPost(context)) return 0
        SystemNotifications.ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return 0
        var posted = 0
        val coverDeadlineNanos =
            System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(COVER_FETCH_BUDGET_MILLIS)
        drafts.asReversed().forEach { draft ->
            val id = notificationIdFor(draft.key)
            // Android can revoke POST_NOTIFICATIONS while this loop runs. Check
            // before every draft so the rest of the group stays pending instead
            // of throwing halfway through or marking unposted events delivered.
            if (!SystemNotifications.hasRuntimePermission(context)) return posted
            // A retry after process death re-posts the same id. If the tray still
            // holds exactly these events, there is nothing new to say and no
            // second sound to make. A group that gained a member has a different
            // set, so it updates and alerts normally; the same set in a different
            // order is still the same events.
            val alreadyShown = manager.activeNotifications.any { active ->
                active.id == id &&
                    notificationIdsMatch(
                        stored = active.notification.extras
                            ?.getIntArray(SystemNotifications.EXTRA_NOTIFICATION_IDS),
                        incoming = draft.notificationIds
                    )
            }
            if (!alreadyShown) {
                val delivered = postNotificationSafely {
                    manager.notify(id, build(context, draft, id, coverDeadlineNanos))
                }
                if (!delivered) return posted
            }
            // A duplicate still counts as handled: the caller saves the delivery
            // cursor on a non-zero result, and zero would call this
            // PermissionBlocked even though the tray already had the events.
            posted += 1
        }
        return posted
    }

    /**
     * Removes every AniSequel alert post from the tray.
     *
     * Called on sign-out, on disabling background alerts and when the signed-in
     * account changes. Only entries this pipeline owns are cancelled: a blanket
     * `cancelAll` would also delete an unrelated notification another feature
     * posts later (for example an update download that must outlive sign-out).
     */
    fun cancelAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.forEach { active ->
            val extras = active.notification.extras
            val owned = isOwnedAlertNotification(
                id = active.id,
                hasOwnedMarker = extras
                    ?.getBoolean(SystemNotifications.EXTRA_OWNED_ALERT, false) == true,
                carriesGroupIds = extras
                    ?.containsKey(SystemNotifications.EXTRA_NOTIFICATION_IDS) == true
            )
            if (owned) manager.cancel(active.tag, active.id)
        }
    }

    private fun build(
        context: Context,
        draft: NotificationAlertDraft,
        id: Int,
        coverDeadlineNanos: Long
    ): Notification {
        // Bound the whole post pass, not just each request: several drafts at
        // eight seconds each could outlive WorkManager's background window.
        val loadCover: (String?) -> Bitmap? = { url -> fetchCover(url, coverDeadlineNanos) }
        val cover = loadCover(draft.imageUrl)
        val ids = canonicalNotificationIds(draft.notificationIds)
        val builder = Notification.Builder(context, SystemNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(draft.title)
            .setContentText(draft.text)
            .setWhen(draft.timestampSeconds?.times(1000L) ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setCategory(draft.tone.notificationCategory())
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .addExtras(
                Bundle().apply {
                    putBoolean(SystemNotifications.EXTRA_OWNED_ALERT, true)
                    putIntArray(SystemNotifications.EXTRA_NOTIFICATION_IDS, ids)
                }
            )
            .setContentIntent(openIntent(context, draft, id))
        if (cover != null) {
            // The cover is both the collapsed large icon and the expanded picture.
            // BigPictureStyle replaces BigTextStyle only when there is a picture to
            // show; the expanded line moves to the summary so the context is not
            // lost behind the artwork.
            builder
                .setLargeIcon(cover)
                .setStyle(
                    Notification.BigPictureStyle()
                        .bigPicture(cover)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(draft.expandedText ?: draft.text)
                )
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(draft.expandedText ?: draft.text))
        }
        return builder.build()
    }

    /**
     * Fetches and decodes a notification's artwork, or null when it cannot be had.
     *
     * A notification must still post when the CDN is slow or the URL is stale, so
     * every failure here is swallowed and the alert falls back to text. The client
     * has no interceptors on purpose: the AniList auth interceptor must never see
     * a public image request, the same rule the other public clients follow.
     */
    private fun fetchCover(url: String?, deadlineNanos: Long): Bitmap? {
        if (url.isNullOrBlank()) return null
        val timeoutMillis = remainingCoverFetchMillis(deadlineNanos)
        if (timeoutMillis <= 0L) return null
        return try {
            val request = Request.Builder().url(url).build()
            val call = imageClient.newCall(request)
            call.timeout().timeout(timeoutMillis, TimeUnit.MILLISECONDS)
            call.execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val bytes = readCappedBytes(body.source(), body.contentLength()) ?: return null
                decodeCover(bytes)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeCover(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > MAX_COVER_EDGE || bounds.outHeight / sample > MAX_COVER_EDGE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private val imageClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private const val MAX_COVER_EDGE = 1024

    private fun openIntent(
        context: Context,
        draft: NotificationAlertDraft,
        requestCode: Int
    ): PendingIntent {
        // Re-checked at post time as well as at build time: the route is a
        // string, and a malformed one would push a destination that matches
        // nothing. Falling back to the inbox is always a working destination.
        val route = draft.route.takeIf(NotificationDestinations::isSafe)
            ?: NotificationDestinations.INBOX
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(SystemNotifications.EXTRA_OPEN_ROUTE, route)
            putExtra(
                SystemNotifications.EXTRA_NOTIFICATION_IDS,
                canonicalNotificationIds(draft.notificationIds)
            )
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun NotificationAlertTone.notificationCategory(): String = when (this) {
        NotificationAlertTone.SOCIAL -> Notification.CATEGORY_SOCIAL
        NotificationAlertTone.MEDIA -> Notification.CATEGORY_RECOMMENDATION
        NotificationAlertTone.STATUS -> Notification.CATEGORY_STATUS
    }

    /**
     * A stable, positive tray id for a group key.
     *
     * Kept above the test post's id so a diagnostic can never replace a real
     * alert (or the other way round) no matter what a key hashes to.
     */
    internal fun notificationIdFor(key: String): Int {
        val hash = key.hashCode().toLong() and 0x7FFFFFFFL
        return (hash % 900_000L + 100_000L).toInt()
    }
}
