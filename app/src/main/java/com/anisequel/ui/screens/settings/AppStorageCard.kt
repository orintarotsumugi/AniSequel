package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.storage.AppStorageEntry
import com.anisequel.data.storage.AppStorageKind
import com.anisequel.data.storage.AppStorageManager
import com.anisequel.data.storage.AppStorageSnapshot
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.WavyIndeterminateProgressBar
import com.anisequel.ui.components.expressive.WavyProgressBar
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.launch

/**
 * The storage summary card on Device Manager.
 *
 * It used to list every folder inline, which turned Device Manager into a long
 * ledger between the device card and Backup & restore. The full ledger now lives
 * on its own [AppStoragePage]; this card keeps the one-line answer and a
 * shortcut into that screen, with the temporary-files quick action still at
 * hand.
 */
@Composable
internal fun AppStorageCard(
    onOpen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberIsResumed()
    var snapshot by remember { mutableStateOf<AppStorageSnapshot?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(resumed, refreshToken) {
        // Unguarded this read the folders twice on entry (the effect runs for
        // the initial not-yet-resumed frame, then again on resume) and once
        // more on every pause, when nothing is looking at the numbers.
        if (resumed) snapshot = AppStorageManager.read(context)
    }

    SectionCard(
        title = "App files & cache",
        icon = AppVectorIcons.Library,
        subtitle = "Every private folder AniSequel writes, and what a clear removes",
        modifier = modifier.testTag("app_storage_card")
    ) {
        val current = snapshot
        if (current == null) {
            WavyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Measuring app files…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            StorageSummary(current)
            Spacer(modifier = Modifier.height(12.dp))
            val largest = current.entries
                .filter { it.bytes > 0L }
                .sortedByDescending { it.bytes }
                .take(3)
            if (largest.isEmpty()) {
                Text(
                    text = "No files saved yet. Covers, list snapshots and your custom logo " +
                        "will show up here once AniSequel writes them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                largest.forEach { entry ->
                    StorageRow(entry = entry, totalBytes = current.totalBytes)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                val hidden = current.entries.count { it.bytes > 0L } - largest.size
                if (hidden > 0) {
                    Text(
                        text = "+ $hidden more folder${if (hidden == 1) "" else "s"} on the saved-data screen",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Covers and list snapshots live in the app's private files, " +
                    "not in Android's disposable cache, so updating AniSequel does not " +
                    "make the app download them again.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            error?.let { message ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (onOpen != null) {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsButton(
                    text = "See all saved files",
                    variant = SettingsButtonVariant.Tonal,
                    onClick = onOpen,
                    fillWidth = true,
                    modifier = Modifier.testTag("app_storage_open")
                )
            }
            if (current.temporaryBytes > 0L) {
                SettingsButton(
                    text = if (clearing) "Clearing temporary files…" else "Clear temporary files",
                    variant = SettingsButtonVariant.Text,
                    onClick = {
                        if (!clearing) {
                            clearing = true
                            error = null
                            scope.launch {
                                runCatching {
                                    AppStorageManager.clearTemporary(context)
                                }.onFailure {
                                    error = "Couldn't clear temporary files."
                                }
                                clearing = false
                                refreshToken++
                            }
                        }
                    },
                    enabled = !clearing,
                    modifier = Modifier.testTag("app_storage_clear_temporary")
                )
            }
        }
    }
}

@Composable
private fun StorageSummary(snapshot: AppStorageSnapshot) {
    Text(
        text = AppStorageManager.formatBytes(snapshot.totalBytes) + " on this device",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(modifier = Modifier.height(6.dp))
    val animatedSavedFraction by animateFloatAsState(
        targetValue = snapshot.savedFraction,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "app_storage_saved_fraction"
    )
    WavyProgressBar(
        progress = { animatedSavedFraction },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(5.dp))
    Text(
        text = AppStorageManager.formatBytes(snapshot.savedBytes) + " kept · " +
            AppStorageManager.formatBytes(snapshot.cacheBytes) + " cache · " +
            AppStorageManager.formatBytes(snapshot.temporaryBytes) + " temporary",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun StorageRow(entry: AppStorageEntry, totalBytes: Long) {
    val fraction = if (totalBytes <= 0L) 0f else (entry.bytes.toDouble() / totalBytes).toFloat()
    val kindColor = when (entry.kind) {
        AppStorageKind.SAVED -> MaterialTheme.colorScheme.primary
        AppStorageKind.CACHE -> MaterialTheme.colorScheme.tertiary
        AppStorageKind.TEMPORARY -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "app_storage_entry_fraction"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = AppStorageManager.formatBytes(entry.bytes),
                style = MaterialTheme.typography.labelMedium,
                color = kindColor
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        WavyProgressBar(
            progress = { animatedFraction },
            modifier = Modifier.fillMaxWidth(),
            color = kindColor
        )
    }
}
