package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.domain.notifications.NotificationAlertPreferences
import com.anisequel.domain.notifications.NotificationDeliveryState
import com.anisequel.ui.components.AppVectorIcons

/**
 * The background-alert switches, schedule and delivery status.
 *
 * Split out of [NotificationSettingsPage] when that page reached the file
 * ceiling. It owns one card with one job; the page keeps the Inbox cards, the
 * permission flow and the dialogs so moving this did not split those.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackgroundAlertsCard(
    enabled: Boolean,
    enabledForAccount: Boolean,
    delivery: NotificationDeliveryState,
    accountName: String?,
    intervalMinutes: Int,
    airing: Boolean,
    likes: Boolean,
    replies: Boolean,
    mentions: Boolean,
    messages: Boolean,
    follows: Boolean,
    mediaUpdates: Boolean,
    submissions: Boolean,
    anyCategoryEnabled: Boolean,
    canResetDelivery: Boolean,
    resetDone: Boolean,
    androidAllowed: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onInterval: (Int) -> Unit,
    onAiring: (Boolean) -> Unit,
    onLikes: (Boolean) -> Unit,
    onReplies: (Boolean) -> Unit,
    onMentions: (Boolean) -> Unit,
    onMessages: (Boolean) -> Unit,
    onFollows: (Boolean) -> Unit,
    onMediaUpdates: (Boolean) -> Unit,
    onSubmissions: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onResetDelivery: () -> Unit
) {
    SectionCard(
        title = "Background alerts",
        icon = AppVectorIcons.Notifications,
        subtitle = "System notifications for new AniList events. Off by default; Android checks on a schedule while the app is closed.",
        badge = { StatusBadge(active = enabled, onLabel = "On", offLabel = "Off") }
    ) {
        SwitchRow(
            title = "Alert me in the background",
            subtitle = if (enabledForAccount) {
                "AniList has no push stream, so AniSequel asks for new activity periodically. Android may delay a check for battery saving, and a check needs a connection."
            } else {
                "Sign in to enable background alerts for your account."
            },
            checked = enabled,
            enabled = enabledForAccount,
            onCheckedChange = onToggleEnabled,
            modifier = Modifier.testTag("notification_background_master")
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Check every",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        // The schedule and the categories are stored preferences, not effects: a
        // reader can choose them before turning the master switch on, and the
        // choice is what the first check uses. Hiding or disabling them while the
        // switch was off made the page look broken to anyone configuring it first.
        // FlowRow rather than a horizontal scroll: every interval is visible at
        // once, the same way the motion and style pickers wrap, and no choice
        // hides past the right edge looking disabled.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("notification_interval_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NotificationAlertPreferences.INTERVAL_CHOICES.forEach { minutes ->
                SettingsChoiceChip(
                    label = intervalLabel(minutes),
                    selected = intervalMinutes == minutes,
                    onClick = { onInterval(minutes) },
                    testTag = "notification_interval_${minutes}",
                    onClickLabel = "Check every ${intervalLabel(minutes)}"
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Android's minimum is 15 minutes. Longer intervals save battery and spend fewer AniList requests.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        DeliveryStatusLine(
            enabled = enabled,
            accountName = accountName,
            delivery = delivery,
            androidAllowed = androidAllowed
        )
        Spacer(Modifier.height(8.dp))
        SettingsButton(
            text = "Check for new events now",
            onClick = onCheckNow,
            enabled = enabled && enabledForAccount && androidAllowed,
            fillWidth = true,
            modifier = Modifier.testTag("notification_check_now")
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "This runs the same detection and delivery pipeline as the background check: " +
                "it establishes a silent baseline the first time, then posts only genuinely new events.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Events that may post",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Off categories never post, and their events still move the delivery cursor so turning one back on cannot unload a backlog.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!anyCategoryEnabled) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Every event category is off. Checks will advance the delivery cursor and post nothing until at least one category is turned on.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Airing",
            subtitle = "A new episode of an anime you follow.",
            checked = airing,
            enabled = enabledForAccount,
            onCheckedChange = onAiring
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Activity likes",
            subtitle = "Likes on your activity, replies and thread comments.",
            checked = likes,
            enabled = enabledForAccount,
            onCheckedChange = onLikes
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Replies",
            subtitle = "Replies to your activity, or to a thread you follow.",
            checked = replies,
            enabled = enabledForAccount,
            onCheckedChange = onReplies
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Mentions",
            subtitle = "Activity posts and thread comments that name you.",
            checked = mentions,
            enabled = enabledForAccount,
            onCheckedChange = onMentions
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Messages",
            subtitle = "A message AniList reports as a notification.",
            checked = messages,
            enabled = enabledForAccount,
            onCheckedChange = onMessages
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Follows",
            subtitle = "A new follower.",
            checked = follows,
            enabled = enabledForAccount,
            onCheckedChange = onFollows
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Media updates",
            subtitle = "Related titles, data changes, merges and deletions.",
            checked = mediaUpdates,
            enabled = enabledForAccount,
            onCheckedChange = onMediaUpdates
        )
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Submission updates",
            subtitle = "A result on a media submission you sent.",
            checked = submissions,
            enabled = enabledForAccount,
            onCheckedChange = onSubmissions
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Reset alert history",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Forget this account's delivery cursor and clear posted alerts from the tray. The next check establishes a new silent baseline; your switches and schedule stay as they are.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsButton(
                text = "Reset alert history",
                variant = SettingsButtonVariant.Text,
                onClick = onResetDelivery,
                enabled = canResetDelivery,
                contentColor = MaterialTheme.colorScheme.error,
                testTag = "notification_reset_alerts"
            )
            if (resetDone) {
                Text(
                    text = "Alert history reset. The next check starts a new silent baseline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
