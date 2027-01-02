package com.anisequel.ui.components.update

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anisequel.data.update.ReleaseNote
import com.anisequel.data.update.UpdateManifest
import com.anisequel.data.update.formatBytes
import com.anisequel.data.update.formatRate
import com.anisequel.data.update.parseReleaseNotes
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ReleaseNotes
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyIndeterminateProgressBar
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.outlined.NewReleases
import com.anisequel.ui.components.releaseNotesTone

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
 * The optional prompt is a rounded modal bottom sheet - a drawer that rises
 * from the bottom edge - rather than a centre dialog. A drawer leaves the app
 * visible behind its scrim, puts the release notes in a natural reading column
 * with the actions pinned to the bottom, and uses the same drag handle and
 * Hidden/Expanded sheet state as every other sheet in the app. The hero is
 * colour-coded from the first release note's tone, version and download size
 * are meta pills, the notes are the same tone-coded cards Settings shows, and
 * the primary action is the shared expressive button with its press spring and
 * shape morph. Every existing test tag and the entire update flow are
 * unchanged; only the presentation is.
 *
 * The one exception is a release the publisher marked important (the
 * manifest's `min_version_code` floor, above this build): it takes the
 * whole screen instead of a drawer ([RequiredUpdateScreen]) - no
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
    val manifest = state.promptManifest ?: return

    if (state.isRequiredPrompt) {
        RequiredUpdateScreen(
            state = state,
            manifest = manifest,
            controller = controller,
            downloading = state is UpdateUiState.Downloading,
            onNeedsPermission = { showPermissionGuide = true }
        )
    } else {
        UpdatePromptSheet(
            state = state,
            manifest = manifest,
            controller = controller,
            onNeedsPermission = { showPermissionGuide = true }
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
 * The manifest for every state that draws an update surface, or null for the
 * idle/results states that must not interrupt at launch.
 */
private val UpdateUiState.promptManifest: UpdateManifest?
    get() = when (this) {
        is UpdateUiState.Available -> manifest
        is UpdateUiState.Downloading -> manifest
        is UpdateUiState.ReadyToInstall -> manifest
        is UpdateUiState.NeedsInstallPermission -> manifest
        else -> null
    }

/** Whether this state came from a release the publisher marked required. */
private val UpdateUiState.isRequiredPrompt: Boolean
    get() = when (this) {
        is UpdateUiState.Available -> required
        is UpdateUiState.Downloading -> required
        is UpdateUiState.ReadyToInstall -> required
        is UpdateUiState.NeedsInstallPermission -> required
        else -> false
    }

/** The optional update drawer: the prompt that can be dismissed with *Later*. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdatePromptSheet(
    state: UpdateUiState,
    manifest: UpdateManifest,
    controller: UpdateController,
    onNeedsPermission: () -> Unit
) {
    val notes = remember(manifest.notes) { parseReleaseNotes(manifest.notes) }
    val heroTone = releaseNotesTone(notes)
    val downloading = state is UpdateUiState.Downloading
    // Keyed on the release version rather than the state: a progress tick
    // must not restart the arrival, and the drawer stays mounted from
    // Available through Downloading and ReadyToInstall.
    val entrance = rememberUpdateEntrance(manifest.version)
    val sheetState = rememberFullHeightSheetState()
    // A download in flight cannot be dismissed by tapping outside, swiping the
    // drawer away or pressing Back. That used to leave a download running behind
    // an Idle state, then set ReadyToInstall minutes later and bring the prompt
    // back over whatever the user had moved on to. There is no cancel button on
    // the transfer, so the only honest way to end a download is to let it finish.
    // The sheet's own hide runs before reset so the drawer slides away instead of
    // being cut off when the state stops drawing it.
    val dismissSheet = rememberSheetDismissal(sheetState) {
        if (!downloading) controller.reset()
    }

    ModalBottomSheet(
        onDismissRequest = { if (!downloading) dismissSheet() },
        sheetState = sheetState,
        sheetGesturesEnabled = !downloading,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !downloading,
            shouldDismissOnClickOutside = !downloading
        ),
        // M3's default sheet insets are safeDrawing trimmed to top and bottom.
        // A three-button navigation bar moves to the side in landscape on some
        // phones, and a display cutout sits on the side there too, so pass the
        // full safeDrawing inset set: the actions always clear both the
        // three-button bar and the gesture handle, on every orientation.
        contentWindowInsets = { WindowInsets.safeDrawing },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            )
        },
        modifier = Modifier.testTag("update_prompt")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Bounded by the sheet, not a dialog's fixed height: the
                    // sheet measures its content against the window, and this
                    // weighted scroll region leaves the action row pinned while
                    // the notes scroll. fill = false keeps short releases compact
                    // instead of stretching the drawer to the top of the screen.
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .updateEntrance(entrance)
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)
            ) {
                UpdateHero(
                    tone = heroTone,
                    icon = heroIcon(state),
                    eyebrow = heroEyebrow(state),
                    title = "AniSequel ${manifest.version} is out",
                    supporting = "A newer build of AniSequel has been published.",
                    version = manifest.version,
                    sizeBytes = manifest.sizeBytes
                )
                UpdatePromptBody(state, manifest, notes, controller)
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
            UpdateActionRow(
                confirmLabel = updateConfirmLabel(state),
                onConfirm = {
                    performUpdateAction(
                        state,
                        controller,
                        onNeedsPermission = onNeedsPermission
                    )
                },
                confirmTag = "update_prompt_confirm",
                confirmEnabled = !downloading,
                confirmLoading = downloading,
                modifier = Modifier.padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = 14.dp,
                    bottom = 20.dp
                ),
                // No counterpart on the required screen below: a greyed-out
                // *Later* that does nothing is a control lying about being a
                // control, and that screen's copy already said the update is
                // required - the button would only contradict it.
                //
                // Disabled for the same reason dismissal is gated on downloading:
                // there is no way to cancel the transfer, so offering this would
                // be offering something other than what it says.
                onDismiss = { dismissSheet() },
                dismissTag = "update_prompt_dismiss",
                dismissEnabled = !downloading
            )
        }
    }
}

/** The hero's icon follows the stage: install pieces get their own glyph. */
private fun heroIcon(state: UpdateUiState): ImageVector = when (state) {
    is UpdateUiState.Downloading -> AppVectorIcons.Download
    is UpdateUiState.ReadyToInstall, is UpdateUiState.NeedsInstallPermission ->
        AppVectorIcons.SystemUpdate
    else -> Icons.Outlined.NewReleases
}

/** The hero eyebrow names the stage before the title repeats the version. */
private fun heroEyebrow(state: UpdateUiState): String = when (state) {
    is UpdateUiState.Downloading -> "Downloading update"
    is UpdateUiState.ReadyToInstall -> "Ready to install"
    is UpdateUiState.NeedsInstallPermission -> "One more permission"
    else -> "Update available"
}

/**
 * Everything under the hero: the real release notes, download progress, the
 * permission hint, the last failure's notice and the release-page link.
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
    notes: List<ReleaseNote>,
    controller: UpdateController
) {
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
    if (notes.isNotEmpty()) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "What's new",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = ExpressiveShapes.full,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text(
                    text = if (notes.size == 1) "1 change" else "${notes.size} changes",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // The notes no longer own a fixed 280dp scroll box: both hosts (the
        // drawer and the required screen) already scroll their whole content
        // region with the actions pinned, so a second nested scroller only
        // fought the surface's own drag. The list flows at its natural height
        // and the host caps and scrolls it against the real window height,
        // which is what makes a short landscape phone or a tall tablet both
        // work without a magic number.
        Box(
            modifier = Modifier
                .fillMaxWidth()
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
        PromptCallout(
            icon = AppVectorIcons.Settings,
            text = InstallPermissionGuide.summary(APP_NAME),
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            content = MaterialTheme.colorScheme.onSurface,
            iconTint = MaterialTheme.colorScheme.primary,
            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
        PromptCallout(
            icon = AppVectorIcons.Warning,
            text = notice,
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer
        )
    }

    manifest.releaseUrl?.let { releaseUrl ->
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = { controller.installation.openReleasePage(releaseUrl) },
            modifier = Modifier.testTag("update_prompt_release_page")
        ) {
            Icon(
                imageVector = AppVectorIcons.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open the release page")
        }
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
 * The hero, notes, progress card and pinned primary action are the same
 * components the optional prompt uses, so the forced update reads as the same
 * update with one affordance removed rather than a second screen.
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
    val notes = remember(manifest.notes) { parseReleaseNotes(manifest.notes) }
    val heroTone = releaseNotesTone(notes)
    val entrance = rememberUpdateEntrance(manifest.version)

    Dialog(
        onDismissRequest = { /* Refused: no dismiss affordance exists to honour. */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .testTag("update_prompt_required"),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .updateEntrance(entrance)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 32.dp, bottom = 16.dp)
                ) {
                    UpdateHero(
                        tone = heroTone,
                        icon = AppVectorIcons.Warning,
                        eyebrow = "Required update",
                        title = "Important update required",
                        titleTag = "update_prompt_required_title",
                        supporting = "AniSequel ${manifest.version} is an important " +
                            "update and is required to keep using AniSequel. " +
                            "Please download and install it to continue.",
                        version = manifest.version,
                        sizeBytes = manifest.sizeBytes
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    UpdatePromptBody(state, manifest, notes, controller)
                }
                UpdateActionRow(
                    confirmLabel = updateConfirmLabel(state),
                    onConfirm = { performUpdateAction(state, controller, onNeedsPermission) },
                    confirmTag = "update_prompt_confirm",
                    confirmEnabled = !downloading,
                    confirmLoading = downloading,
                    dismissLabel = null,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                )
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
 * The numbered steps are cards against the dialog surface, matching the update
 * prompt's containment, and the action pair keeps the same primary-on-the-end
 * arrangement.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InstallPermissionGuideDialog(
    manufacturer: String?,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val entrance = rememberUpdateEntrance()
    val steps = remember(manufacturer) {
        InstallPermissionGuide.steps(APP_NAME, manufacturer)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier
                .updateEntrance(entrance)
                .sizeIn(minWidth = 280.dp, maxWidth = 520.dp)
                .fillMaxWidth()
                .testTag("install_permission_guide"),
            shape = ExpressiveShapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(expressiveShape(ExpressiveShapes.cookie))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppVectorIcons.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = InstallPermissionGuide.title(APP_NAME),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = InstallPermissionGuide.summary(APP_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    steps.forEachIndexed { index, step ->
                        Surface(
                            shape = ExpressiveShapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = ExpressiveShapes.full,
                                    color = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("install_permission_step")
                                )
                            }
                        }
                        if (index != steps.lastIndex) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = InstallPermissionGuide.afterGrant(APP_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                UpdateActionRow(
                    confirmLabel = "Open settings",
                    onConfirm = onOpenSettings,
                    confirmTag = "install_permission_guide_open",
                    dismissLabel = "Not now",
                    onDismiss = onDismiss,
                    dismissTag = "install_permission_guide_close",
                    modifier = Modifier.padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 20.dp
                    )
                )
            }
        }
    }
}

/**
 * A tinted inline notice with a leading icon, shared by the permission hint and
 * the install failure notice so the two callouts cannot drift in geometry.
 */
@Composable
private fun PromptCallout(
    icon: ImageVector,
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    iconTint: Color = content,
    textColor: Color = content
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.medium,
        color = container,
        contentColor = content
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = textColor
            )
        }
    }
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
 *
 * Drawn as a tonal `primaryContainer` card with its own header and percentage:
 * inside a surfaceContainerHigh dialog a bare primary bar read as a decoration,
 * and the reader had to parse one detail sentence to find the percentage. The
 * bar's colour and track are the card's own content role and a translucent
 * version of it, because the default track (`surfaceContainerHighest`) is the
 * same tone as the header around it.
 */
@Composable
fun DownloadProgress(
    state: UpdateUiState.Downloading,
    modifier: Modifier = Modifier
) {
    val progress = state.progress
    val speed = formatRate(state.bytesPerSecond)
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val track = onContainer.copy(alpha = 0.18f)

    Surface(
        modifier = modifier.fillMaxWidth().testTag("update_download_progress"),
        shape = ExpressiveShapes.large,
        color = container,
        contentColor = onContainer
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppVectorIcons.Download,
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Downloading update",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = onContainer,
                    modifier = Modifier.weight(1f)
                )
                if (progress != null) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (progress == null) {
                WavyIndeterminateProgressBar(
                    modifier = Modifier.fillMaxWidth(),
                    color = onContainer,
                    trackColor = track
                )
            } else {
                WavyProgressBar(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = onContainer,
                    trackColor = track
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when {
                    progress != null && speed.isNotEmpty() ->
                        "${formatBytes(state.bytesRead)} of ${formatBytes(state.totalBytes)} · $speed"

                    progress != null ->
                        "${formatBytes(state.bytesRead)} of ${formatBytes(state.totalBytes)}"

                    speed.isNotEmpty() -> "Downloading… · $speed"

                    else -> "Downloading…"
                },
                style = MaterialTheme.typography.bodySmall,
                color = onContainer.copy(alpha = 0.82f)
            )
        }
    }
}
