package com.anisequel.ui.components.update

import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.outlined.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anisequel.data.update.UpdateManifest
import com.anisequel.data.update.formatBytes
import com.anisequel.data.update.formatRate
import com.anisequel.data.update.parseReleaseNotes
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ReleaseNotes
import com.anisequel.ui.components.expressive.WavyIndeterminateProgressBar
import com.anisequel.ui.components.expressive.WavyProgressBar

/**
 * The startup prompt.
 *
 * Shown once per launch, and only when GitHub actually has something newer -
 * never as a "you're up to date" dialog, which would be an interruption with
 * no action in it.
 *
 * It deliberately offers *Later* as the equal-weight negative. An app that can
 * nag about updates on every launch is an app people stop opening, and this one
 * is a sideloaded APK the user updates when they choose.
 *
 * The one exception is a release the publisher marked important (the
 * manifest's `min_version_code` floor, above this build): it takes the
 * whole screen instead of a dialog ([RequiredUpdateScreen]) - no
 * *Later*, no outside tap, no Back - and the same block holds through
 * downloading, the permission detour and install. That is the
 * whole of what "required" means here - the app cannot install anything
 * itself, so the one honest enforcement available is that this prompt
 * does not go away. A build that cannot reach the network still cannot
 * be forced, and is not claimed to be: it simply finds this prompt again
 * on the next launch that can check.
 */
@Composable
fun UpdatePromptHost(controller: UpdateController) {
    val state = controller.state
    // Declared above the early return below, not beside the dialog that reads it: a
    // `remember` after a conditional return is a conditional composable call, and the
    // guide's open flag has to keep the same slot whether or not an update is showing.
    var showPermissionGuide by remember { mutableStateOf(false) }

    // Nothing to say in any of these, so nothing is drawn - critically including
    // UpToDate and Failed, which are results the user asked for on the Settings
    // tab and does not need to also be interrupted about at launch.
    val manifest = when (state) {
        is UpdateUiState.Available -> state.manifest
        is UpdateUiState.Downloading -> state.manifest
        is UpdateUiState.ReadyToInstall -> state.manifest
        is UpdateUiState.NeedsInstallPermission -> state.manifest
        else -> null
    } ?: return

    val downloading = state is UpdateUiState.Downloading
    val required = when (state) {
        is UpdateUiState.Available -> state.required
        is UpdateUiState.Downloading -> state.required
        is UpdateUiState.ReadyToInstall -> state.required
        is UpdateUiState.NeedsInstallPermission -> state.required
        else -> false
    }

    if (required) {
        RequiredUpdateScreen(
            state = state,
            manifest = manifest,
            controller = controller,
            downloading = downloading,
            onNeedsPermission = { showPermissionGuide = true }
        )
    } else {
    AlertDialog(
        // A download in flight cannot be dismissed by tapping outside.
        //
        // It used to be, and the result was a dialog that came back on its own:
        // dismissing reset the state to Idle while the transfer kept running in
        // the controller's scope, and when it finished it set the state to
        // ReadyToInstall - which is one of the states this composable draws. So
        // the pop-up reappeared minutes later, over whatever the user was doing,
        // for an update they had explicitly dismissed. There is no cancel button
        // on the transfer itself, so "dismiss" did not mean what it looked like
        // it meant: the only honest way to end a download is to let it finish.
        onDismissRequest = { if (!downloading) controller.reset() },
        modifier = Modifier.testTag("update_prompt"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.NewReleases,
                contentDescription = null
            )
        },
        title = {
            Text(text = "AniSequel ${manifest.version} is out")
        },
        text = {
            Column {
                Text(
                    text = "A newer build of AniSequel has been published.",
                    style = MaterialTheme.typography.bodyMedium
                )

                UpdatePromptBody(state, manifest, controller)

            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    performUpdateAction(state, controller, onNeedsPermission = { showPermissionGuide = true })
                },
                enabled = !downloading,
                modifier = Modifier.testTag("update_prompt_confirm")
            ) {
                Text(updateConfirmLabel(state))
            }
        },
        // No counterpart on the required screen below: a greyed-out
        // *Later* that does nothing is a control lying about being a
        // control, and that screen's copy already said the update is
        // required - the button would only contradict it.
        dismissButton = {
            // Disabled for the same reason `onDismissRequest` is: there is no way
            // to cancel the transfer, so offering this would be offering
            // something other than what it says.
            TextButton(
                onClick = { controller.reset() },
                enabled = !downloading,
                modifier = Modifier.testTag("update_prompt_dismiss")
            ) { Text("Later") }
        }
    )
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
 * Everything under the prompt's first sentence: size, the real release
 * notes, download progress, the permission hint, the last failure's
 * notice and the release-page link.
 *
 * Extracted because the required-update screen below draws the same
 * document full-screen - two copies of the notes block would drift the
 * first time one of them changed, and the reader deciding whether to
 * update must see the same sentences in both shapes.
 */
@Composable
private fun UpdatePromptBody(
    state: UpdateUiState,
    manifest: UpdateManifest,
    controller: UpdateController
) {
                if (manifest.sizeBytes != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = formatBytes(manifest.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // The real release notes, not a link to them.
                //
                // This used to skip the manifest's `notes` and offer the release
                // page instead, because `notes` once held the GitHub release body -
                // "## AniSequel / Find the anime sequels you finished..." - which
                // was identical in every release and said nothing about what had
                // changed. The workflow now writes that field from
                // `assets/changelog.json`, the same file Settings > What's new
                // renders, so the one moment somebody decides whether to update
                // shows the same sentences as the page they would read afterwards.
                //
                // A manifest that predates that change (or was truncated to
                // nothing) parses to no entries, and the link below is still the
                // honest fallback for it.
                val notes = remember(manifest.notes) { parseReleaseNotes(manifest.notes) }
                if (notes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "What's new",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Bounded and scrollable: a dialog cannot grow, and a release
                    // with six entries would push the buttons off a phone if it
                    // were drawn at its natural height. The workflow's own cap is
                    // only a size sanity bound (6000 bytes) - it is not what
                    // decides this height.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("update_prompt_notes")
                    ) {
                        ReleaseNotes(notes = notes)
                    }
                }

                if (state is UpdateUiState.Downloading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    DownloadProgress(state = state)
                }

                // The permission, said before the button is pressed rather than after.
                //
                // This dialog's copy is about the release; in this state the action the
                // button takes is on another app entirely, and a user who taps "Open
                // settings" without knowing that lands in a Settings screen asking what
                // they were sent there to change. The guide is the step-by-step answer,
                // and it is offered from the button as well for a phone whose row this
                // text cannot name.
                if (state is UpdateUiState.NeedsInstallPermission) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = InstallPermissionGuide.summary(APP_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("update_permission_hint")
                    )
                }

                // What went wrong the last time the installer was asked for, if
                // it did. The download is still on disk and this button is still
                // the way to install it, so the message sits above both rather
                // than replacing the dialog with an error.
                val notice = state.installNotice()
                if (notice != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                manifest.releaseUrl?.let { releaseUrl ->
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { controller.installation.openReleasePage(releaseUrl) },
                        modifier = Modifier.testTag("update_prompt_release_page")
                    ) { Text("Open the release page") }
                }
}


/**
 * The important-release prompt: the whole screen, until the update is taken.
 *
 * Full-screen rather than a bigger dialog, because a dialog a user must
 * repeatedly dismiss is a suggestion with better marketing. The
 * publisher marked this release important - the manifest's
 * `min_version_code` floor is above the installed build - and the screen
 * says so in its title before it says anything else. There is
 * deliberately no dismiss affordance of any kind: no *Later*, Back and
 * outside touches are refused by the dialog properties themselves (not
 * merely by an ignored callback, so there is no window in which the
 * prompt has gone but the state has not), and the one button continues
 * the same flow the dialog's confirm button drives - including staying
 * blocked, with its failure notice, if the download fails (see
 * `UpdateController.download`).
 *
 * What this cannot do is install anything, or reach a phone that cannot
 * reach GitHub. Android asks the user to confirm every install anyway;
 * the screen's job is only to still be here, full-screen, on every
 * launch until they have.
 */
@Composable
private fun RequiredUpdateScreen(
    state: UpdateUiState,
    manifest: UpdateManifest,
    controller: UpdateController,
    downloading: Boolean,
    onNeedsPermission: () -> Unit
) {
    Dialog(
        onDismissRequest = { /* Refused: no dismiss affordance exists to honour. */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("update_prompt_required"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(top = 40.dp, bottom = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NewReleases,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Important update required",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("update_prompt_required_title")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "AniSequel ${manifest.version} is an important " +
                            "update and is required to keep using AniSequel. " +
                            "Please download and install it to continue.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    UpdatePromptBody(state, manifest, controller)
                }
                Button(
                    onClick = { performUpdateAction(state, controller, onNeedsPermission) },
                    enabled = !downloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 32.dp)
                        .testTag("update_prompt_confirm")
                ) {
                    Text(updateConfirmLabel(state))
                }
            }
        }
    }
}

/** What the prompt's one button does in each state. */
private fun performUpdateAction(
    state: UpdateUiState,
    controller: UpdateController,
    onNeedsPermission: () -> Unit
) {
    when (state) {
        is UpdateUiState.Available -> controller.download()
        is UpdateUiState.ReadyToInstall -> controller.install()
        // The steps, not the jump: this is the one place in the app
        // that sends the user into another app's screens, and those
        // screens are named differently on every manufacturer's build.
        // Landing them in Settings with no idea what to tap is how an
        // update becomes "this app can't install".
        is UpdateUiState.NeedsInstallPermission -> onNeedsPermission()
        else -> Unit
    }
}

/** The prompt button's label in each state. */
private fun updateConfirmLabel(state: UpdateUiState): String = when (state) {
    is UpdateUiState.ReadyToInstall -> "Install"
    // Once the hand-off has been offered, the button says so: the
    // reader has been to that screen already, and what they need is
    // the way back to it.
    is UpdateUiState.NeedsInstallPermission ->
        if (state.sentToSettings) "Open settings again" else "Open settings"

    // Asking for a download that is already running reads as
    // though the tap did nothing, which it did.
    is UpdateUiState.Downloading -> "Downloading…"

    else -> "Download & install"
}

/**
 * The step-by-step guide for the one permission this app cannot ask for.
 *
 * Android's grant lives in whichever Settings app the phone's manufacturer shipped,
 * under a name that changes between them, so the dialog spells the path out for the
 * brand in hand and keeps a search-box fallback for a build nobody predicted. The
 * sentences are [InstallPermissionGuide]'s - a pure object, because the only thing
 * worth verifying without a device is that a Samsung reader is given Samsung's steps
 * and an unknown reader is not given Samsung's.
 *
 * Its confirm button is the actual hand-off, so the user reads the instructions
 * *before* leaving the app rather than after landing somewhere they cannot explain.
 */
@Composable
fun InstallPermissionGuideDialog(
    manufacturer: String?,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("install_permission_guide"),
        icon = {
            Icon(
                imageVector = AppVectorIcons.Settings,
                contentDescription = null
            )
        },
        title = { Text(InstallPermissionGuide.title(APP_NAME)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // The step list is five lines on a Samsung and three elsewhere,
                    // and a dialog cannot grow: without the scroll the last step - the
                    // search fallback, the one that always works - is the first thing
                    // to run off the bottom of a short screen.
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = InstallPermissionGuide.summary(APP_NAME),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                InstallPermissionGuide.steps(APP_NAME, manufacturer).forEachIndexed { index, step ->
                    Text(
                        text = "${index + 1}.  $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .testTag("install_permission_step")
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = InstallPermissionGuide.afterGrant(APP_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("install_permission_guide_open")
            ) { Text("Open settings") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("install_permission_guide_close")
            ) { Text("Not now") }
        }
    )
}

/** The name the permission copy uses for itself; the launcher label is the same. */
private const val APP_NAME = "AniSequel"

/**
 * The failure message this state is carrying, if any.
 *
 * Only the two states holding a downloaded APK can have one - see
 * [UpdateUiState.ReadyToInstall.notice].
 */
private fun UpdateUiState.installNotice(): String? = when (this) {
    is UpdateUiState.Available -> notice
    is UpdateUiState.ReadyToInstall -> notice
    is UpdateUiState.NeedsInstallPermission -> notice
    else -> null
}

/**
 * Download progress, as a determinate bar where possible.
 *
 * Falls back to indeterminate when the server sends no `Content-Length` - which
 * GitHub's asset CDN sometimes does through a redirect - rather than showing a
 * bar stuck at 0% that looks broken.
 *
 * The speed is here because "downloading…" alone is the one state a user cannot
 * tell apart from a stalled transfer: a 2.6 MB file at 30 KB/s looks identical
 * to one that is not moving, and the only way to know which is to put a rate on
 * the screen. It is a reading over the last couple of seconds rather than the
 * average, because on a phone connection the average is a history of the signal
 * rather than an answer about now - see [TransferRate].
 */
@Composable
fun DownloadProgress(
    state: UpdateUiState.Downloading,
    modifier: Modifier = Modifier
) {
    val progress = state.progress
    val speed = formatRate(state.bytesPerSecond)

    Column(modifier = modifier.fillMaxWidth().testTag("update_download_progress")) {
        if (progress == null) {
            WavyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
        } else {
            WavyProgressBar(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = when {
                progress != null && speed.isNotEmpty() ->
                    "${(progress * 100).toInt()}% · ${formatBytes(state.bytesRead)} " +
                        "of ${formatBytes(state.totalBytes)} · $speed"

                progress != null ->
                    "${(progress * 100).toInt()}% · ${formatBytes(state.bytesRead)} " +
                        "of ${formatBytes(state.totalBytes)}"

                speed.isNotEmpty() -> "Downloading… · $speed"

                else -> "Downloading…"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}