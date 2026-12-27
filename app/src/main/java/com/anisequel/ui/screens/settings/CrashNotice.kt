@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.anisequel.data.diagnostics.CrashReports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Says what crashed, the moment the app comes back from a crash.
 *
 * [CrashReports.install] only writes a file to disk — the process that
 * crashed is gone, so nothing can tell the reader at the time. This notice
 * is the other half of that deal: on the next launch it reads the stored
 * report and puts its headline — the exception line, the one line that says
 * whether this was a network failure, an out-of-memory, or something in the
 * UI — in front of the reader before anything else asks for their time.
 *
 * The text under it is the regulation, said plainly because a crash dialog
 * that reads like an apology hides the three facts that matter: the report
 * is stored on this device only, nothing was sent anywhere, and it never
 * contains what was watched or anything about the account. Copying is the
 * reader's own act; deleting is offered beside it because a reader who did
 * not ask for diagnostics on should not have to go hunting in Settings to
 * make the notice stop.
 *
 * Close (like back or tapping outside) closes it for this launch only and
 * leaves the file — and the notice's return next launch — intact. Copy and
 * Delete are the actions; Close is the labelled way to take neither.
 */
@Composable
internal fun CrashNoticeDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    var showingReport by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) { CrashReports.read(context) }
    }

    val text = report
    if (text == null || dismissed) return

    if (showingReport) {
        // Reuse the diagnostics card's scrollable, selectable report dialog so
        // the launch notice can show the whole trace instead of only its
        // headline; dismissing returns to the notice for this launch.
        CrashReportDialog(
            report = text,
            onDismiss = { showingReport = false },
            onCopy = {
                copyToClipboard(context, text)
                showingReport = false
                dismissed = true
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = { Text("AniSequel crashed last time") },
        text = {
            Column {
                Text(
                    text = "Here's what crashed:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = CrashReports.headline(text),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "The full report is stored only on this device. Nothing " +
                        "was sent anywhere, and nothing will be unless you copy it " +
                        "yourself. It holds the error and notes about what the app " +
                        "was doing around it — never what you watched, and never " +
                        "anything about your account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            SettingsButton(
                text = "Copy report",
                variant = SettingsButtonVariant.Text,
                onClick = {
                    copyToClipboard(context, text)
                    dismissed = true
                }
            )
        },
        dismissButton = {
            // Close keeps the report for the diagnostics page (or the next
            // launch's notice) and simply leaves. Without it the only ways
            // out were Copy, Delete, or an undiscoverable back/outside tap -
            // a reader who had read the notice had no labelled way to say so.
            SettingsButton(
                text = "Show report",
                variant = SettingsButtonVariant.Text,
                onClick = { showingReport = true }
            )
            SettingsButton(
                text = "Close",
                variant = SettingsButtonVariant.Text,
                onClick = { dismissed = true }
            )
            SettingsButton(
                text = "Delete report",
                variant = SettingsButtonVariant.Text,
                onClick = {
                    CrashReports.clear(context)
                    dismissed = true
                }
            )
        }
    )
}
