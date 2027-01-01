package com.anisequel.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.BuildConfig
import com.anisequel.data.update.BETA_MANUAL_UPDATE_MESSAGE
import com.anisequel.data.update.formatBytes
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.update.DownloadProgress
import com.anisequel.ui.components.update.InstallPermissionGuideDialog
import com.anisequel.ui.components.update.UpdateUiState
import com.anisequel.ui.components.update.rememberUpdateController

@Composable
fun UpdateSectionCard(modifier: Modifier = Modifier) {
    val controller = rememberUpdateController()
    val state = controller.state
    // The same guide the launch prompt shows, for the same reason: the permission
    // switch lives in another app's screens and is named differently on every
    // manufacturer's build, so the row sends the user to the steps before it sends
    // them to Settings.
    var showPermissionGuide by remember { mutableStateOf(false) }

    // `rememberUpdateController()` hands back the process-wide controller, which
    // the launch prompt already checked. So this only fires on a genuinely cold
    // start that never got that far, and reopening Settings does not re-check.
    // Beta has no check to run at all: the card explains the manual artifact
    // install instead and never exposes a Download/Install action.
    LaunchedEffect(Unit) {
        if (!BuildConfig.IS_BETA && controller.state == UpdateUiState.Idle) controller.check()
    }

    SectionCard(
        title = "Updates",
        icon = AppVectorIcons.SectionUpdates,
        subtitle = if (BuildConfig.IS_BETA) {
            "Beta builds update manually"
        } else {
            "Check for a newer build"
        },
        modifier = modifier
    ) {
        if (BuildConfig.IS_BETA) {
            UpdateStatusHeader(state = UpdateUiState.BetaManualUpdates)
        } else {
            UpdateStatusHeader(state = state)
            UpdateStateActions(
                state = state,
                onDismiss = { controller.reset() },
                onDownload = { controller.download() },
                onInstall = { controller.install() },
                onOpenPermissionGuide = { showPermissionGuide = true },
                onOpenReleasePage = { releaseUrl ->
                    controller.installation.openReleasePage(releaseUrl)
                }
            )
            UpdateCheckButton(state = state, onCheck = { controller.check() })
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "AniSequel asks GitHub for the latest release. Nothing about you is sent.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showPermissionGuide) {
        InstallPermissionGuideDialog(
            manufacturer = Build.MANUFACTURER,
            onOpenSettings = {
                showPermissionGuide = false
                controller.requestInstallPermission()
            },
            onDismiss = { showPermissionGuide = false }
        )
    }
}

/**
 * The icon, tint and status sentence for the current updater state.
 *
 * One tint for the whole status row, chosen from the state rather than a single
 * primary: "ready to install" and "could not check" used to be the same colour
 * and the same word weight, so the only difference was the sentence. The colour
 * is a second, faster signal for the same fact.
 */
@Composable
private fun UpdateStatusHeader(state: UpdateUiState) {
    val statusTint = updateStatusTint(state)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppVectorIcons.SystemUpdate,
            contentDescription = null,
            tint = statusTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = updateStatusMessage(state),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                // The same tint as the icon. Failure was the only arm that used
                // it, so an available update and "checking" were the same colour;
                // the icon alone is easy to miss at 22dp.
                color = statusTint
            )

            if (state is UpdateUiState.Available) {
                Text(
                    text = "Size: ${formatBytes(state.manifest.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun updateStatusTint(state: UpdateUiState) = when (state) {
    is UpdateUiState.Failed -> MaterialTheme.colorScheme.error
    is UpdateUiState.NeedsInstallPermission -> MaterialTheme.colorScheme.tertiary
    is UpdateUiState.ReadyToInstall, is UpdateUiState.Available ->
        MaterialTheme.colorScheme.primary
    is UpdateUiState.BetaManualUpdates -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun updateStatusMessage(state: UpdateUiState): String = when (state) {
    UpdateUiState.Idle, UpdateUiState.Checking ->
        "Checking GitHub for a newer build…"

    is UpdateUiState.UpToDate ->
        "You're on v${state.installedVersion}, the latest release."

    is UpdateUiState.BetaManualUpdates -> BETA_MANUAL_UPDATE_MESSAGE

    is UpdateUiState.Available ->
        if (state.required) {
            "AniSequel v${state.manifest.version} is an important " +
                "update and is required. Please update to keep " +
                "using AniSequel."
        } else {
            "AniSequel v${state.manifest.version} is available."
        }

    is UpdateUiState.ReadyToInstall ->
        "Downloaded. Ready to install."

    is UpdateUiState.NeedsInstallPermission ->
        "Downloaded. AniSequel needs permission to install apps."

    is UpdateUiState.Failed ->
        state.message

    is UpdateUiState.Downloading -> "Downloading update…"
}

/** Progress and the primary action for states that have one. */
@Composable
private fun UpdateStateActions(
    state: UpdateUiState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenPermissionGuide: () -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    when (state) {
        is UpdateUiState.Downloading -> {
            Spacer(modifier = Modifier.height(12.dp))
            DownloadProgress(state = state)
        }

        is UpdateUiState.Available -> AvailableActions(
            state = state,
            onDismiss = onDismiss,
            onDownload = onDownload,
            onOpenReleasePage = onOpenReleasePage
        )

        is UpdateUiState.ReadyToInstall -> ReadyToInstallActions(
            state = state,
            onInstall = onInstall
        )

        is UpdateUiState.NeedsInstallPermission -> InstallPermissionActions(
            state = state,
            onOpenPermissionGuide = onOpenPermissionGuide
        )

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AvailableActions(
    state: UpdateUiState.Available,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    Spacer(modifier = Modifier.height(12.dp))
    val releaseUrl = state.manifest.releaseUrl?.takeIf { it.isNotBlank() }

    // Absent on a required update for the same reason the prompt has no
    // *Later*: reset() here would silently un-block a build the publisher
    // said must move, and this row is the one place that reset is reachable
    // without the dialog.
    if (!state.required) {
        SettingsButton(
            text = "Not now",
            onClick = onDismiss,
            variant = SettingsButtonVariant.Outlined,
            fillWidth = true,
            testTag = "dismiss_update_button"
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (releaseUrl != null) {
        // A split button is the M3 Expressive action for one primary job with a
        // secondary detail beside it: downloading the update and reading what is
        // in that release. The pair used to be two unrelated buttons - a filled
        // Download and a text link below it - so the link read as an afterthought
        // and the two shapes did not belong to the same control.
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = onDownload,
                    modifier = Modifier.testTag("download_update_button")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download")
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    onClick = { onOpenReleasePage(releaseUrl) },
                    modifier = Modifier.testTag("release_notes_button")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.OpenInNew,
                        contentDescription = "What's changed in v${state.manifest.version}"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        SettingsButton(
            text = "Download",
            onClick = onDownload,
            icon = AppVectorIcons.Download,
            variant = SettingsButtonVariant.Filled,
            fillWidth = true,
            testTag = "download_update_button"
        )
    }
}

@Composable
private fun ReadyToInstallActions(
    state: UpdateUiState.ReadyToInstall,
    onInstall: () -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))

    // Why the last attempt to open the installer did not work.
    //
    // The state is still ReadyToInstall and the file is still on disk, so the row
    // does not say "failed" and does not drop its button: the APK is one more
    // press away from installed, and saying otherwise is what made this look like
    // the download had been thrown away.
    state.notice?.let { notice ->
        Text(
            text = notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    SettingsButton(
        text = "Install now",
        onClick = onInstall,
        icon = AppVectorIcons.Download,
        fillWidth = true,
        testTag = "install_update_button"
    )
}

@Composable
private fun InstallPermissionActions(
    state: UpdateUiState.NeedsInstallPermission,
    onOpenPermissionGuide: () -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))
    CollapsibleText(
        text = if (state.sentToSettings) {
            "Still not allowed to install apps. Grant it in Settings, then " +
                "come back - AniSequel will pick up where it left off."
        } else {
            "Android will not let AniSequel open the installer until you allow it " +
                "to install apps. This only has to be done once."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // The same notice the ready-to-install branch carries: the file is downloaded
    // either way, so a launcher that would not open is one more press away from
    // being installed, not a dead end.
    state.notice?.let { notice ->
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    Spacer(modifier = Modifier.height(8.dp))
    SettingsButton(
        text = if (state.sentToSettings) "Open settings again" else "Open settings",
        onClick = onOpenPermissionGuide,
        icon = AppVectorIcons.Settings,
        fillWidth = true,
        testTag = "grant_install_permission_button"
    )
}

/**
 * The retry action, shown for every state that is not mid-download or offering
 * a primary action. While a check is running the button stays visible but
 * disabled and says so, instead of letting a second tap start another check.
 */
@Composable
private fun UpdateCheckButton(state: UpdateUiState, onCheck: () -> Unit) {
    val checking = state is UpdateUiState.Checking
    val canCheck = state is UpdateUiState.Idle ||
        state is UpdateUiState.UpToDate ||
        state is UpdateUiState.Failed
    if (!checking && !canCheck) return
    Spacer(modifier = Modifier.height(8.dp))
    SettingsButton(
        text = if (checking) "Checking…" else "Check again",
        onClick = onCheck,
        icon = AppVectorIcons.Refresh,
        variant = SettingsButtonVariant.Tonal,
        enabled = canCheck,
        fillWidth = true,
        testTag = "check_updates_button"
    )
}
