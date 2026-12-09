package com.anisequel.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.BuildConfig
import com.anisequel.data.diagnostics.CrashReports
import com.anisequel.data.network.AniListOAuth
import com.anisequel.data.diagnostics.DiagnosticsSession
import com.anisequel.data.diagnostics.sessionHeadline
import com.anisequel.data.repository.DiagnosticsPreferences
import com.anisequel.data.security.AppSignature
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.info.COPY_CONFIRMATION_MILLIS
import com.anisequel.ui.components.openExternalUrl
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * One part of About & support.
 *
 * The page was five cards in one scroll. They are three different subjects - what
 * this build is, what it does with your data, and who to thank for it - so they get
 * a row each, two at a time. The version is on the Build row itself: it used to be
 * a separate stamp card above the rows, which repeated the version, version code
 * and package that page draws again.
 */
internal enum class AboutSection(
    override val title: String,
    override val subtitle: String,
    override val icon: ImageVector,
    override val testTag: String
) : SettingsShelfSection {
    BUILD(
        title = "About AniSequel",
        subtitle = "Version, package and where the data comes from",
        icon = AppVectorIcons.SectionAbout,
        testTag = "about_row_build"
    ),
    AUTHENTICITY(
        title = "App authenticity",
        subtitle = "That this copy is the build the release signed",
        icon = AppVectorIcons.CheckCircle,
        testTag = "about_row_authenticity"
    ),
    DIAGNOSTICS(
        title = "Diagnostics",
        subtitle = "The last crash, kept on this device",
        icon = AppVectorIcons.Warning,
        testTag = "about_row_diagnostics"
    ),
    PRIVACY(
        title = "Privacy",
        subtitle = "What leaves this device, and what never does",
        icon = AppVectorIcons.Privacy,
        testTag = "about_row_privacy"
    ),
    LINKS(
        title = "Help & links",
        subtitle = "Source, issues and AniList's documentation",
        icon = AppVectorIcons.SectionHelp,
        testTag = "about_row_links"
    ),
    CREDITS(
        title = "Credits",
        subtitle = "The developer, the helpers and the honourable mentions",
        icon = AppVectorIcons.Star,
        testTag = "about_row_credits"
    )
}

/**
 * About & support.
 *
 * ## What moved out, and why
 *
 * This page used to be the old "Info" tab under a new name, which meant it still
 * carried the profile card, the demo sign-in prompt, the list snapshot, the
 * AniList connection check and the sign-out button - all of them a second copy of
 * something the account page or the account card on the Settings shelf already
 * offered. Two sign-out buttons in one Settings screen is the clearest version of
 * the problem (both called `logout()`; a reader could reasonably wonder if they
 * differed), but the duplication was wider than that.
 *
 * Everything account-shaped now lives on `EditSettingsTab`, and the connection
 * check lives on the account card that opens it.
 *
 * ## The order the parts are in
 *
 * Identity, then trouble and trust, then the way out: what this build is, the
 * crash report if there is one, what leaves the device, where to go with a
 * problem, and who to thank for the app being here at all. Diagnostics sits beside
 * Privacy because Privacy points at it - "off unless you turn them on in
 * Diagnostics" is only true with those two on one screen.
 *
 * The shelf closes with a way to help the project. It is below every row rather
 * than beside them: this is the one place in the app where the reader has just
 * looked at what the build is and where it comes from, and a request to star the
 * repository belongs after that answer, not in front of the exit.
 */
@Composable
internal fun InfoSettingsTab(
    pageTitle: String,
    pageSubtitle: String,
    onClosePage: () -> Unit,
    modifier: Modifier = Modifier,
    /** A part a Settings search result asked for; consumed once. */
    initialSection: AboutSection? = null,
    onInitialSectionConsumed: () -> Unit = {}
) {
    SettingsShelf<AboutSection>(
        hubTitle = pageTitle,
        hubSubtitle = pageSubtitle,
        initialSection = initialSection,
        onInitialSectionConsumed = onInitialSectionConsumed,
        onClosePage = onClosePage,
        contentTag = "about_tab_content",
        modifier = modifier,
        hub = { onOpen ->
            SettingsScrollColumn {
                SettingsShelfGroup(
                    label = "This build",
                    sections = listOf(AboutSection.BUILD, AboutSection.AUTHENTICITY),
                    // The version, on the row that opens it. It used to be a
                    // separate "build stamp" card above these rows, which drew the
                    // version, the version code and the package - all three of which
                    // the Build page draws again one tap away. A fact belongs on the
                    // row that leads to the page that explains it, not on a card of
                    // its own *and* the page.
                    values = mapOf(AboutSection.BUILD to BuildConfig.VERSION_NAME),
                    onOpen = onOpen
                )
                // Two subjects rather than one heading over four rows:
                // diagnostics and privacy are things the app does *to* the reader
                // and can be checked, and the links and the credits are places to
                // go and people to thank.
                SettingsShelfGroup(
                    label = "Trouble & trust",
                    sections = listOf(AboutSection.DIAGNOSTICS, AboutSection.PRIVACY),
                    onOpen = onOpen
                )
                SettingsShelfGroup(
                    label = "Help & credits",
                    sections = listOf(AboutSection.LINKS, AboutSection.CREDITS),
                    onOpen = onOpen
                )
                StarProjectCard()
                Spacer(modifier = Modifier.height(24.dp))
            }
        },
        body = { section ->
            when (section) {
                AboutSection.BUILD -> SettingsScrollColumn {
                    BuildCard()
                    Spacer(modifier = Modifier.height(24.dp))
                }
                AboutSection.AUTHENTICITY -> SettingsScrollColumn {
                    AppAuthenticityCard()
                    Spacer(modifier = Modifier.height(24.dp))
                }
                AboutSection.DIAGNOSTICS -> SettingsScrollColumn {
                    CrashReportCard()
                    Spacer(modifier = Modifier.height(24.dp))
                }
                AboutSection.PRIVACY -> SettingsScrollColumn {
                    PrivacyCard()
                    Spacer(modifier = Modifier.height(24.dp))
                }
                AboutSection.LINKS -> SettingsScrollColumn {
                    HelpLinksCard()
                    Spacer(modifier = Modifier.height(24.dp))
                }
                AboutSection.CREDITS -> CreditsSectionBody()
            }
        }
    )
}

/**
 * The build, stated plainly.
 *
 * Version and package are the two facts a bug report needs, so they stay rows
 * rather than prose. The application id is shown because this app is installed
 * from GitHub rather than a store, which makes "which AniSequel is this?"
 * a question people actually ask.
 */
@Composable
private fun BuildCard() {
    SectionCard(
        title = "About AniSequel",
        icon = AppVectorIcons.SectionAbout,
        subtitle = "Build and data source"
    ) {
        CollapsibleText(
            text = "AniSequel reads your completed list, follows franchise relations, " +
                "and finds sequels you haven't started.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        // The three facts a bug report needs, grouped on one surface with
        // dividers rather than floated as three loose rows. The version is the
        // one value a reader actually reads here, and a package id is long enough
        // that it needs a line of its own to be copyable at a glance.
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                InfoRow(
                    label = "Version",
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    // The emphasis rung, like every other divider on this screen. A
                    // divider at half of `outlineVariant` is about 1.4:1 on the light
                    // card, which is not a faint line but an absent one - the same
                    // fix the credits and the section cards already carry (`CreditsSection`
                    // and `SectionCard` were moved off this exact alpha in 2.5.5, and
                    // these three were missed).
                    color = AniSequelTheme.emphasis.divider
                )
                InfoRow(label = "Package", value = BuildConfig.APPLICATION_ID)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = AniSequelTheme.emphasis.divider
                )
                InfoRow(label = "Data source", value = "AniList GraphQL API")
            }
        }
    }
}

/**
 * Why Play Protect asks, and the one fact the reader can verify.
 *
 * ## What this can and cannot fix
 *
 * The "app scan recommended" sheet is the platform responding to an app it has
 * not seen before, which is every GitHub release and no Play release. Nothing in
 * this APK can pre-approve it: the trust is a Play/Google-side fact, and the only
 * complete fix is distributing through Play with Play App Signing. Telling the
 * reader the prompt is a bug in the app would be false, and telling them to ignore
 * security prompts would be worse.
 *
 * What the app *can* do is make the other half checkable. The certificate digest
 * below is the same one the release workflow verifies and the update manager
 * pins; a copy of the APK that does not match it did not come from this project.
 * The debug/release line matters too: a debug-signed build is treated as unknown
 * by Play Protect and cannot install over a release build, which is exactly the
 * `INSTALL_FAILED_UPDATE_INCOMPATIBLE` a reader would otherwise blame on the
 * download.
 */
@Composable
private fun AppAuthenticityCard() {
    val context = LocalContext.current
    var fingerprint by remember { mutableStateOf("Reading the certificate…") }
    var releaseBuild by remember { mutableStateOf<Boolean?>(null) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        fingerprint = withContext(Dispatchers.IO) { AppSignature.sha256(context) }
        releaseBuild = !AppSignature.isDebugBuild(context)
    }
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(COPY_CONFIRMATION_MILLIS)
        copied = false
    }

    val ready = fingerprint != "Reading the certificate…" && fingerprint != "Unavailable"
    SectionCard(
        title = "App authenticity",
        icon = AppVectorIcons.CheckDouble,
        subtitle = "Why the phone asks, and how to check this copy"
    ) {
        CollapsibleText(
            text = "Play Protect shows \"app scan recommended\" for an app Google has " +
                "not seen before. It is not a finding - it is an offer to send this " +
                "APK's hash for a scan. Tap Scan app if you want that check; nothing " +
                "about your AniList account is included. AniSequel cannot dismiss the " +
                "prompt from inside the app, because trust is decided by Play, and " +
                "this build arrives from a GitHub release.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                InfoRow(
                    label = "Build",
                    value = when (releaseBuild) {
                        null -> "Reading…"
                        true -> "Release-signed"
                        false -> "Debug-signed"
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = AniSequelTheme.emphasis.divider
                )
                Text(
                    text = "Signing certificate · SHA-256",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                SelectionContainer {
                    Text(
                        text = fingerprint,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        SettingsButton(
            text = if (copied) "Fingerprint copied" else "Copy the fingerprint",
            onClick = {
                copyToClipboard(
                    context = context,
                    report = fingerprint,
                    label = "AniSequel signing certificate"
                )
                copied = true
            },
            icon = AppVectorIcons.CopyLink,
            variant = SettingsButtonVariant.Outlined,
            enabled = ready,
            fillWidth = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        CollapsibleText(
            text = "Compare it with the fingerprint on the release page before installing " +
                "an APK somebody sent you. If they differ, it is not this app. A " +
                "debug-signed copy is also why an update can refuse to install over " +
                "the release.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Crash reports, and the last one if there is one.
 *
 * ## Why this is in the app at all
 *
 * The app has no crash backend - that is deliberate, and the Privacy card below
 * promises it. But a crash with no trace is a bug nobody can fix, and the comment
 * sheet proved it: the report was "it closes when loading the comments", which is
 * true and unfixable, because reading the source can only rule a line out and never
 * confirm it. This card is the smallest thing that closes that gap: the trace is
 * captured on the device, stays on the device, and is one tap from the clipboard
 * when the reader is willing to send it.
 *
 * ## Why it is off until the reader turns it on
 *
 * An app whose About page says there is no telemetry does not get to start writing
 * its own failures to disk because the code found it useful. The switch is the
 * permission, and it is the first thing on the card so nobody has to look for it.
 * The cost is honest: a reader who never opens this page sends no report, so the
 * comment sheet's crash has to be reproduced after the switch is flipped. That is
 * why the copy above the switch says so in as many words.
 *
 * ## Why the card is present even with nothing to show
 *
 * It has to be, now that it holds the switch: a card that only appears after a
 * crash is a card whose setting cannot be found before one. The *report* half is
 * what appears conditionally - the switch, the promise and the explanation are the
 * permanent part, and they are three lines rather than a section.
 *
 * ## Why turning it off deletes what is stored
 *
 * "Stop keeping this" and "keep the one you already have" are different requests,
 * and the second one is not what the switch says. Turning it off clears the file
 * so the setting means what a reader would assume it means; the Delete button stays
 * for the reader who has copied it and wants the file gone without changing the
 * setting.
 *
 * ## Why "Copy" confirms in the button rather than a toast
 *
 * Android only draws its own "Copied" toast from API 33, and this app's floor is 31
 * - the same reason the title page's copy row confirms in place. See `CopyLinkRow`.
 */
@Composable
private fun CrashReportCard() {
    val context = LocalContext.current
    val preferences = remember(context) { DiagnosticsPreferences(context) }
    var enabled by remember { mutableStateOf(preferences.crashReportsEnabled) }
    // Read once per entry to the page, off the main thread: the file only changes
    // when the process dies, which is not a thing that happens while this screen is
    // on top, but `CrashReports.read` is a `File` read and this composable used to
    // call it straight from composition - a disk access in the frame that draws the
    // page. Null until the read lands, which is the same thing the card draws when
    // there is no report, so the only visible difference is that the block appears
    // a frame later on a page that has one.
    var report by remember { mutableStateOf<String?>(null) }
    var showing by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    // The session half: frame health and warnings for this run (or the last
    // flushed one). Read from disk alongside the crash report; the live
    // monitor's numbers take precedence once it has measured frames.
    var sessionReport by remember { mutableStateOf<String?>(null) }
    var shownSession by remember { mutableStateOf<String?>(null) }
    var sessionCopied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) { CrashReports.read(context) }
        sessionReport = withContext(Dispatchers.IO) { DiagnosticsSession.readStored(context) }
    }

    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(COPY_CONFIRMATION_MILLIS)
        copied = false
    }

    LaunchedEffect(sessionCopied) {
        if (!sessionCopied) return@LaunchedEffect
        delay(COPY_CONFIRMATION_MILLIS)
        sessionCopied = false
    }

    // Read once, then smart-cast: the card, its dialog and the copy button must all
    // draw the same string, and it only changes here when the reader clears it.
    val current = report

    SectionCard(
        title = "Diagnostics",
        // The icon says what the card is, not what happened: a warning triangle
        // on a card whose subtitle reads "Crash reports are off" is a warning
        // about nothing, and it is the first thing a reader sees on this page.
        // Once there is a report to look at, the warning is accurate.
        icon = if (enabled && current != null) AppVectorIcons.Warning else AppVectorIcons.Info,
        subtitle = if (enabled) {
            "Crashes, lag and warnings, kept on this device"
        } else {
            "Crash reports are off"
        }
    ) {
        CrashReportPromise(enabled = enabled)
        Spacer(modifier = Modifier.height(10.dp))
        SwitchRow(
            title = "Keep crash, lag and warning reports",
            subtitle = "Stored on this device only, and never uploaded",
            checked = enabled,
            onCheckedChange = { next ->
                enabled = next
                preferences.crashReportsEnabled = next
                // The live monitor follows the switch in the same tap: on
                // starts measuring now, off stops it and (below) deletes
                // what was kept, crash and session files together.
                DiagnosticsSession.setEnabled(context, next)
                if (!next) {
                    // See the doc above: off means the files go too.
                    CrashReports.clear(context)
                    report = null
                    sessionReport = null
                }
            }
        )

        // The report half. The switch, the promise and the explanation above are the
        // permanent part; this appears only when there is something to show.
        if (enabled && current != null) {
            Spacer(modifier = Modifier.height(12.dp))
            CrashReportActions(
                report = current,
                copied = copied,
                onCopy = {
                    copyToClipboard(context, current)
                    copied = true
                },
                onShow = { showing = true },
                onDelete = {
                    // The block disappears with the report: `report` is the state
                    // read above, so clearing it and forgetting the file are the
                    // same act.
                    CrashReports.clear(context)
                    report = null
                    sessionReport = null
                }
            )
        }

        // The session half: this run's frame health and warnings. Shown
        // whenever there is anything measured to show - a live session with
        // frames, or a flushed file from an earlier one. The live summary
        // wins once the monitor has frames; before that, the stored file's
        // own frames line headlines the block.
        val liveSummary = if (enabled) DiagnosticsSession.summaryLine() else ""
        val storedSession = sessionReport
        if (enabled && (current != null || storedSession != null || liveSummary.isNotBlank())) {
            Spacer(modifier = Modifier.height(12.dp))
            SessionReportActions(
                headline = liveSummary.ifBlank {
                    storedSession?.let(::sessionHeadline).orEmpty()
                },
                copied = sessionCopied,
                onCopy = {
                    copyToClipboard(
                        context,
                        sessionDiagnosticsText(context, storedSession, current),
                        label = "AniSequel diagnostics report"
                    )
                    sessionCopied = true
                },
                onShow = {
                    shownSession = sessionDiagnosticsText(context, storedSession, current)
                },
                onDelete = {
                    CrashReports.clear(context)
                    report = null
                    sessionReport = null
                }
            )
        }
    }

    // `current` is the function-scope read above: the dialog and the card draw the
    // same string, and it only changes here by the reader clearing it.
    if (showing && current != null) {
        CrashReportDialog(
            report = current,
            onDismiss = { showing = false },
            onCopy = {
                copyToClipboard(context, current)
                copied = true
                showing = false
            }
        )
    }

    shownSession?.let { text ->
        CrashReportDialog(
            report = text,
            title = "Session diagnostics",
            onDismiss = { shownSession = null },
            onCopy = {
                copyToClipboard(context, text, label = "AniSequel diagnostics report")
                sessionCopied = true
                shownSession = null
            }
        )
    }
}

/**
 * What the card promises, in the tense the switch is in.
 *
 * Its own composable rather than two `if` branches inside [CrashReportCard]:
 * the card is state, a switch and an optional report, and the paragraphs were
 * three of the decision points that made the whole thing read as one long
 * conditional.
 */
@Composable
private fun CrashReportPromise(enabled: Boolean) {
    CollapsibleText(
        text = if (enabled) {
            "The next time AniSequel closes unexpectedly, the error and your " +
                "Android version are saved here - along with this session's " +
                "frame drops, stalls and warnings, so a lag report carries the " +
                "lag with it. Nothing about your account, nothing is sent " +
                "anywhere on its own, and measuring stops the moment this " +
                "switch goes off."
        } else {
            "AniSequel keeps no record of a crash, a lag or a warning. Turn " +
                "this on before reproducing a bug you want to report, then " +
                "come back here to copy it out."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * The report itself: its first line, then copy / show / delete.
 *
 * Split out because it only exists when there is a report, and because the
 * `copied` flag is read twice here (the label and the icon) - inline, both reads
 * sat inside the stateful composable and doubled its branch count.
 */
@Composable
private fun CrashReportActions(
    report: String,
    copied: Boolean,
    onCopy: () -> Unit,
    onShow: () -> Unit,
    onDelete: () -> Unit
) {
    // The exception itself, which is the one line that says whether this is a
    // network failure, an out-of-memory, or something in the UI - the question the
    // whole card exists to answer.
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = CrashReports.headline(report),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp)
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    SettingsButton(
        text = if (copied) "Report copied" else "Copy crash report",
        onClick = onCopy,
        icon = if (copied) AppVectorIcons.CheckCircle else AppVectorIcons.CopyLink,
        variant = SettingsButtonVariant.Filled,
        fillWidth = true,
        testTag = "crash_report_copy"
    )
    Spacer(modifier = Modifier.height(4.dp))
    SettingsButton(
        text = "Show the whole report",
        onClick = onShow,
        variant = SettingsButtonVariant.Text,
        fillWidth = true,
        testTag = "crash_report_show"
    )
    SettingsButton(
        text = "Delete report",
        onClick = onDelete,
        variant = SettingsButtonVariant.Text,
        fillWidth = true,
        testTag = "crash_report_clear"
    )
}

/**
 * The whole trace, scrollable and selectable.
 *
 * Selectable as well as copyable: a reader who would rather send the two frames
 * that matter than the whole trace can take them.
 */
@Composable
private fun CrashReportDialog(
    report: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    title: String = "Last crash report"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SelectionContainer {
                Text(
                    text = report,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            TextButton(onClick = onCopy) { Text("Copy") }
        }
    )
}

/**
 * The session block: its one-line summary, then copy / show / delete -
 * the crash block's shape, because a reader who learned one reads the other.
 *
 * The copy carries the crash report too when there is one (see
 * [sessionDiagnosticsText]): a bug report pasted into an issue is one
 * paste, not two, and the crash is usually why the session was opened.
 */
@Composable
private fun SessionReportActions(
    headline: String,
    copied: Boolean,
    onCopy: () -> Unit,
    onShow: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("diagnostics_summary")
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp)
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    SettingsButton(
        text = if (copied) "Diagnostics copied" else "Copy diagnostics report",
        onClick = onCopy,
        icon = if (copied) AppVectorIcons.CheckCircle else AppVectorIcons.CopyLink,
        variant = SettingsButtonVariant.Filled,
        fillWidth = true,
        testTag = "diagnostics_copy"
    )
    Spacer(modifier = Modifier.height(4.dp))
    SettingsButton(
        text = "Show the diagnostics",
        onClick = onShow,
        variant = SettingsButtonVariant.Text,
        fillWidth = true,
        testTag = "diagnostics_show"
    )
    SettingsButton(
        text = "Delete diagnostics",
        onClick = onDelete,
        variant = SettingsButtonVariant.Text,
        fillWidth = true,
        testTag = "diagnostics_clear"
    )
}

/**
 * The text the diagnostics buttons copy and show: this session's report
 * (live when the monitor is running, the stored file otherwise), with the
 * last crash appended when there is one.
 */
private fun sessionDiagnosticsText(
    context: Context,
    storedSession: String?,
    crashReport: String?
): String {
    val session = if (DiagnosticsSession.isRunning()) {
        DiagnosticsSession.liveReport(context)
    } else {
        storedSession
    }
    return listOfNotNull(session, crashReport).joinToString("\n\n")
}

/** The platform clipboard, `as?` because a device can in principle not publish one. */
private fun copyToClipboard(
    context: Context,
    report: String,
    // The label is what the clipboard preview shows in the system UI. The
    // fingerprint was copied under "AniSequel crash report", which is the wrong
    // story to tell somebody who just copied a certificate digest.
    label: String = "AniSequel crash report"
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, report))
}

/**
 * The privacy promise, as three separate sentences.
 *
 * It was a wall of body text under the version rows, which is where a promise
 * goes to be skipped. Each line now answers one question - what is sent, what it
 * may write, what else it contacts - and the card has a heading of its own so it
 * can be found by somebody looking for it rather than read past on the way to
 * the version number.
 */
@Composable
private fun PrivacyCard() {
    SectionCard(
        title = "Privacy",
        icon = AppVectorIcons.Privacy,
        subtitle = "What leaves this device"
    ) {
        AboutPoint(
            "Your AniList token is stored on this device and never leaves it. " +
                "There is no AniSequel server to send it to."
        )
        Spacer(modifier = Modifier.height(10.dp))
        AboutPoint(
            "AniSequel asks for read access to your lists, and write access only " +
                "when you tap Add to Planning."
        )
        Spacer(modifier = Modifier.height(10.dp))
        AboutPoint(
            "It talks only to AniList and GitHub Releases. There is no analytics, " +
                "no telemetry, and no third-party tracker."
        )
        Spacer(modifier = Modifier.height(10.dp))
        // The Diagnostics card sits directly above this one and is the only thing
        // in the build that writes a record of a failure. Saying so here is the
        // difference between a promise and a promise with an asterisk.
        AboutPoint(
            "Crash reports are off unless you turn them on in Diagnostics above. " +
                "Even then they stay on this device until you copy one out."
        )
    }
}

/** One bulleted fact. The dot is the same one the release notes use. */
@Composable
private fun AboutPoint(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp, end = 10.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The one ask at the bottom of About & support.
 *
 * A GitHub star is not a donation and does not unlock anything; it is the only
 * signal the repository gets that the app is being used, and it puts AniSequel in
 * front of people who would otherwise never find a release-only app. The button
 * opens the repository itself - GitHub decides whether the reader is signed in,
 * and the Star control lives on that page - so this never pretends to star on the
 * reader's behalf.
 */
@Composable
private fun StarProjectCard() {
    val context = LocalContext.current

    SectionCard(
        title = "Help the developer",
        icon = AppVectorIcons.Star,
        subtitle = "AniSequel is free and has no ads. A star on GitHub takes a " +
            "second, helps other people find it, and tells the developer the app " +
            "is worth keeping around."
    ) {
        SettingsButton(
            text = "Star AniSequel on GitHub",
            onClick = { openExternalUrl(context, GITHUB_REPOSITORY_URL) },
            icon = AppVectorIcons.GitHub,
            variant = SettingsButtonVariant.Filled,
            fillWidth = true,
            testTag = "about_star_project"
        )
    }
}

/**
 * Where the app comes from, and where to say it is broken.
 *
 * AniSequel is installed from GitHub Releases rather than a store, so the
 * repository is more than a "star us" link - it is the download page, the changelog
 * and the issue tracker for the build in the reader's hand. The crash report above is
 * only useful if there is somewhere to paste it, which is why the issues link
 * sits here next to it rather than being left to a search.
 */
@Composable
private fun HelpLinksCard() {
    val context = LocalContext.current

    SectionCard(
        title = "Help & links",
        icon = AppVectorIcons.SectionHelp,
        subtitle = "Source, issues and AniList's documentation"
    ) {
        SettingsButton(
            text = "AniSequel on GitHub",
            onClick = { openExternalUrl(context, GITHUB_REPOSITORY_URL) },
            icon = AppVectorIcons.GitHub,
            variant = SettingsButtonVariant.Text,
            fillWidth = true,
            testTag = "link_github_repository"
        )
        SettingsButton(
            text = "Report a problem",
            onClick = { openExternalUrl(context, GITHUB_ISSUES_URL) },
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            variant = SettingsButtonVariant.Text,
            fillWidth = true,
            testTag = "link_github_issues"
        )
        SettingsButton(
            text = "AniList API documentation",
            onClick = { openExternalUrl(context, AniListOAuth.DEVELOPER_SETTINGS_URL) },
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            variant = SettingsButtonVariant.Text,
            fillWidth = true
        )
    }
}

/**
 * The project's own repository.
 *
 * This app is installed from its releases, so this is the download page as much
 * as the source: the reader who is on Settings > Info looking for "where does this
 * come from" wants the same place the updater reads `update.json` from.
 */
internal const val GITHUB_REPOSITORY_URL = "https://github.com/orintarotsumugi/AniSequel"

/** Where a crash report goes once it is on the clipboard. */
private const val GITHUB_ISSUES_URL = "$GITHUB_REPOSITORY_URL/issues"
