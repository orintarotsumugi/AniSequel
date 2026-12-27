package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import com.anisequel.data.storage.AppStorageArea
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
 * Every folder AniSequel owns, as a standalone screen.
 *
 * ## Why this is not one card on Device Manager
 *
 * The storage card used to show twelve folders inside a single card that was
 * already the fourth card down the Device Manager scroll. That made the one
 * question ("what is taking space, and which of it can I clear?") a wall of
 * small rows squeezed between frame-rate controls and the backup card. On its
 * own screen the reader gets the summary, the folder list and an explicit
 * clear action per row without losing their place.
 *
 * The rows are the same list [AppStorageManager.read] returns; the clear switch
 * is [AppStorageEntry.clearable], so a saved-data folder cannot be deleted from
 * here even if the label is reworded. Every clear is confirmed because an
 * accidental tap on "Clear" beside an offline cache is still a removed cache.
 */
@Composable
internal fun AppStoragePage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberIsResumed()
    var snapshot by remember { mutableStateOf<AppStorageSnapshot?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var clearingArea by remember { mutableStateOf<AppStorageArea?>(null) }
    var confirmEntry by remember { mutableStateOf<AppStorageEntry?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resumed, refreshToken) {
        if (resumed && clearingArea == null) {
            snapshot = runCatching { AppStorageManager.read(context) }
                .getOrElse {
                    error = "Couldn't measure app files. Try again in a moment."
                    null
                }
        }
    }

    SettingsScrollColumn(modifier.testTag("app_storage_page")) {
        SettingsButton(
            text = "Back to Device Manager",
            variant = SettingsButtonVariant.Text,
            onClick = onBack,
            modifier = Modifier.testTag("app_storage_page_back")
        )
        val current = snapshot
        if (current == null) {
            SectionCard(
                title = "Saved & cached data",
                icon = AppVectorIcons.Library,
                subtitle = "Every private folder AniSequel writes"
            ) {
                WavyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Measuring app files…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            StorageOverviewCard(snapshot = current)
            StorageEntriesCard(
                snapshot = current,
                clearingArea = clearingArea,
                error = error,
                onClear = { entry -> confirmEntry = entry }
            )
            StorageNoteCard()
        }
    }

    val pending = confirmEntry
    if (pending != null) {
        AlertDialog(
            onDismissRequest = {
                if (clearingArea == null) confirmEntry = null
            },
            title = { Text("Clear ${pending.label}?") },
            text = {
                Text(
                    if (pending.area == AppStorageArea.TEMPORARY) {
                        "Removes temporary exports and staging files. Saved preferences, " +
                            "offline lists and your custom logo stay."
                    } else {
                        "Removes ${AppStorageManager.formatBytes(pending.bytes)} from " +
                            "${pending.label.lowercase()}. AniSequel will rebuild or " +
                            "re-download this the next time it is needed."
                    }
                )
            },
            confirmButton = {
                SettingsButton(
                    text = "Clear",
                    variant = SettingsButtonVariant.Text,
                    enabled = clearingArea == null,
                    onClick = {
                        confirmEntry = null
                        clearingArea = pending.area
                        error = null
                        scope.launch {
                            runCatching {
                                AppStorageManager.clearArea(context, pending.area)
                            }.onFailure {
                                error = "Couldn't clear ${pending.label.lowercase()}."
                            }
                            clearingArea = null
                            refreshToken++
                        }
                    }
                )
            },
            dismissButton = {
                SettingsButton(
                    text = "Cancel",
                    variant = SettingsButtonVariant.Text,
                    enabled = clearingArea == null,
                    onClick = { confirmEntry = null }
                )
            }
        )
    }
}

@Composable
private fun StorageOverviewCard(snapshot: AppStorageSnapshot) {
    SectionCard(
        title = "Saved & cached data",
        icon = AppVectorIcons.Library,
        subtitle = "Every private folder AniSequel writes, grouped by what a clear removes",
        modifier = Modifier.testTag("app_storage_page_summary")
    ) {
        Text(
            text = AppStorageManager.formatBytes(snapshot.totalBytes) + " on this device",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        val animatedSavedFraction by animateFloatAsState(
            targetValue = snapshot.savedFraction,
            animationSpec = ExpressiveMotion.FastSpatial,
            label = "storage_page_saved_fraction"
        )
        WavyProgressBar(
            progress = { animatedSavedFraction },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StorageMetric(
                label = "Kept",
                value = AppStorageManager.formatBytes(snapshot.savedBytes),
                modifier = Modifier.weight(1f)
            )
            StorageMetric(
                label = "Cache",
                value = AppStorageManager.formatBytes(snapshot.cacheBytes),
                modifier = Modifier.weight(1f)
            )
            StorageMetric(
                label = "Temporary",
                value = AppStorageManager.formatBytes(snapshot.temporaryBytes),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StorageMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun StorageEntriesCard(
    snapshot: AppStorageSnapshot,
    clearingArea: AppStorageArea?,
    error: String?,
    onClear: (AppStorageEntry) -> Unit
) {
    SectionCard(
        title = "Folders",
        icon = AppVectorIcons.DevicePhone,
        subtitle = "Tap clear beside a cache or temporary folder to reclaim its size"
    ) {
        val totalBytes = snapshot.totalBytes
        snapshot.entries.forEachIndexed { index, entry ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(12.dp))
            }
            StoragePageRow(
                entry = entry,
                totalBytes = totalBytes,
                clearing = clearingArea == entry.area,
                anyClearing = clearingArea != null,
                onClear = { onClear(entry) }
            )
        }
        if (snapshot.entries.none { it.bytes > 0L }) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No files have been saved yet. Once AniSequel caches covers, lists " +
                    "or a custom logo, they appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        error?.let { message ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun StoragePageRow(
    entry: AppStorageEntry,
    totalBytes: Long,
    clearing: Boolean,
    anyClearing: Boolean,
    onClear: () -> Unit
) {
    val fraction = if (totalBytes <= 0L) 0f else (entry.bytes.toDouble() / totalBytes).toFloat()
    val kindColor = when (entry.kind) {
        AppStorageKind.SAVED -> MaterialTheme.colorScheme.primary
        AppStorageKind.CACHE -> MaterialTheme.colorScheme.tertiary
        AppStorageKind.TEMPORARY -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val kindLabel = when (entry.kind) {
        AppStorageKind.SAVED -> "Kept"
        AppStorageKind.CACHE -> "Cache"
        AppStorageKind.TEMPORARY -> "Temporary"
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "storage_page_entry_fraction_${entry.area.name.lowercase()}"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_storage_entry_${entry.area.name.lowercase()}")
    ) {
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
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text(
                    text = AppStorageManager.formatBytes(entry.bytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = kindColor
                )
                Text(
                    text = kindLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        WavyProgressBar(
            progress = { animatedFraction },
            modifier = Modifier.fillMaxWidth(),
            color = kindColor
        )
        if (entry.clearable) {
            Spacer(modifier = Modifier.height(4.dp))
            SettingsButton(
                text = when {
                    clearing -> "Clearing…"
                    entry.area == AppStorageArea.TEMPORARY -> "Clear temporary files"
                    else -> "Clear ${entry.label.lowercase()}"
                },
                variant = SettingsButtonVariant.Text,
                enabled = !anyClearing,
                onClick = onClear,
                modifier = Modifier.testTag(
                    "app_storage_clear_${entry.area.name.lowercase()}"
                )
            )
        }
    }
}

@Composable
private fun StorageNoteCard() {
    SectionCard(
        title = "What survives an update",
        icon = AppVectorIcons.SectionAbout,
        subtitle = "Why covers and lists are not in Android's disposable cache"
    ) {
        Text(
            text = "Cover artwork, widget covers, offline list snapshots and the SVG card " +
                "cache are stored in the app's private no-backup files, so an update " +
                "does not throw them away and make AniSequel download everything again. " +
                "Temporary exports, bundled GIF copies and restore staging live in cacheDir " +
                "and are safe to clear at any time. Preferences, snapshots, fonts, your " +
                "logo and the imported GIF are yours and are never removed by a cache clear.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
