@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.diagnostics.CrashReports
import com.anisequel.data.diagnostics.DiagnosticsSession
import com.anisequel.data.diagnostics.sessionHeadline
import com.anisequel.data.repository.DiagnosticsPreferences
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.info.COPY_CONFIRMATION_MILLIS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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
internal fun CrashReportCard() {
    val context = LocalContext.current
    val preferences = remember(context) { DiagnosticsPreferences(context) }
    var enabled by remember { mutableStateOf(preferences.crashReportsEnabled) }
    // Read once per entry to the page, off the main thread: the files only change
    // when the process dies, which is not a thing that happens while this screen is
    // on top, but these are `File` reads and this composable used to call one
    // straight from composition - a disk access in the frame that draws the page.
    // Null until the read lands, which is the same thing the card draws when there
    // is no report, so the only visible difference is that a block appears a frame
    // later on a page that has one.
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
    CopyConfirmationReset(copied) { copied = false }
    CopyConfirmationReset(sessionCopied) { sessionCopied = false }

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

        CrashReportBlock(
            enabled = enabled,
            report = current,
            copied = copied,
            onCopy = {
                copyToClipboard(context, current.orEmpty())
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

        SessionDiagnosticsBlock(
            enabled = enabled,
            crashReport = current,
            storedSession = sessionReport,
            copied = sessionCopied,
            onCopied = { sessionCopied = true },
            onShow = { shownSession = it },
            onDelete = {
                CrashReports.clear(context)
                report = null
                sessionReport = null
            }
        )
    }

    ReportDialogs(
        crashReport = current,
        showingCrash = showing,
        shownSession = shownSession,
        onDismissCrash = { showing = false },
        onCopyCrash = {
            copyToClipboard(context, current.orEmpty())
            copied = true
            showing = false
        },
        onDismissSession = { shownSession = null },
        onCopySession = { text ->
            copyToClipboard(context, text, label = "AniSequel diagnostics report")
            sessionCopied = true
            shownSession = null
        }
    )
}

/** Un-marks a copy confirmation after the shared pause. Its own composable so the two flags cost the card no branches. */
@Composable
private fun CopyConfirmationReset(confirmed: Boolean, onReset: () -> Unit) {
    LaunchedEffect(confirmed) {
        if (!confirmed) return@LaunchedEffect
        delay(COPY_CONFIRMATION_MILLIS)
        onReset()
    }
}

/**
 * The crash half of the card: headline and copy / show / delete, present only
 * while the switch is on and a report exists.
 */
@Composable
private fun CrashReportBlock(
    enabled: Boolean,
    report: String?,
    copied: Boolean,
    onCopy: () -> Unit,
    onShow: () -> Unit,
    onDelete: () -> Unit
) {
    if (enabled && report != null) {
        Spacer(modifier = Modifier.height(12.dp))
        CrashReportActions(
            report = report,
            copied = copied,
            onCopy = onCopy,
            onShow = onShow,
            onDelete = onDelete
        )
    }
}

/**
 * The session half: this run's frame health and warnings. Shown whenever
 * there is anything measured to show - a live session with frames, or a
 * flushed file from an earlier one. The live summary wins once the monitor
 * has frames; before that, the stored file's own frames line headlines it.
 */
@Composable
private fun SessionDiagnosticsBlock(
    enabled: Boolean,
    crashReport: String?,
    storedSession: String?,
    copied: Boolean,
    onCopied: () -> Unit,
    onShow: (String) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val liveSummary = if (enabled) DiagnosticsSession.summaryLine() else ""
    if (enabled && (crashReport != null || storedSession != null || liveSummary.isNotBlank())) {
        Spacer(modifier = Modifier.height(12.dp))
        SessionReportActions(
            headline = liveSummary.ifBlank {
                storedSession?.let(::sessionHeadline).orEmpty()
            },
            copied = copied,
            onCopy = {
                copyToClipboard(
                    context,
                    sessionDiagnosticsText(context, storedSession, crashReport),
                    label = "AniSequel diagnostics report"
                )
                onCopied()
            },
            onShow = {
                onShow(sessionDiagnosticsText(context, storedSession, crashReport))
            },
            onDelete = onDelete
        )
    }
}

/** Both report dialogs. `current` is the function-scope read in the card: dialog and card draw the same string. */
@Composable
private fun ReportDialogs(
    crashReport: String?,
    showingCrash: Boolean,
    shownSession: String?,
    onDismissCrash: () -> Unit,
    onCopyCrash: () -> Unit,
    onDismissSession: () -> Unit,
    onCopySession: (String) -> Unit
) {
    if (showingCrash && crashReport != null) {
        CrashReportDialog(
            report = crashReport,
            onDismiss = onDismissCrash,
            onCopy = onCopyCrash
        )
    }
    shownSession?.let { text ->
        CrashReportDialog(
            report = text,
            title = "Session diagnostics",
            onDismiss = onDismissSession,
            onCopy = { onCopySession(text) }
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
internal fun CrashReportDialog(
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
            SettingsButton(
                text = "Close",
                variant = SettingsButtonVariant.Text,
                onClick = onDismiss
            )
        },
        dismissButton = {
            SettingsButton(
                text = "Copy",
                variant = SettingsButtonVariant.Text,
                onClick = onCopy
            )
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
internal fun copyToClipboard(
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
