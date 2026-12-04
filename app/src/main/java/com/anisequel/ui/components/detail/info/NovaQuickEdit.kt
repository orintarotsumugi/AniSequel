package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.clampedProgress
import com.anisequel.data.model.hasNotAired
import com.anisequel.data.model.isManga
import com.anisequel.data.model.missingProgressTotalMessage
import com.anisequel.data.model.progressTotalUnits
import com.anisequel.data.model.quickProgressLabel
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.ENTRY_STATUSES
import com.anisequel.ui.components.detail.StepButton
import com.anisequel.ui.components.detail.statusIcon
import com.anisequel.ui.components.detail.statusLabel
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import java.util.Locale

/**
 * Status and progress for the viewer's entry, editable where they are read.
 *
 * ## What this is for
 *
 * The Info page was a read-only summary beside a separate My Entry tab. A reader
 * who had just finished an episode had to leave the page they were reading,
 * switch destination, open the form and save - for one number. The card closes
 * that loop: status, the actual count, one step either way, and the full editor
 * for everything else.
 *
 * ## What it is not
 *
 * Not a replacement for [com.anisequel.ui.components.detail.DetailEditTab]. The
 * form owns the score, both dates, privacy and notes; this card owns the two
 * fields a reader changes while reading. It is drawn only for a title already on
 * the viewer's list, because an untracked title's problem is "add it", which the
 * existing planning row already answers.
 *
 * ## The missing-total state
 *
 * AniList reports no episode total for some airing shows and no chapter total
 * for many ongoing manga. This card must not print "7 / 0" or "7 / null" for
 * those, and it must not refuse the step: the count still moves, and a line
 * says why there is no denominator. The full editor's slider is hidden in the
 * same case - it needs a range - but the stepper there already allowed an
 * unbounded increment, so this is the same rule in a different shape.
 */
@Composable
internal fun NovaQuickEditCard(
    media: MediaNode,
    status: String?,
    progress: Int,
    isEntryLoading: Boolean,
    isSaving: Boolean,
    enabled: Boolean,
    statusMenuOpen: Boolean,
    error: String?,
    loadError: String?,
    unsavedEditorChanges: Boolean,
    onStatusMenuOpenChange: (Boolean) -> Unit,
    onStatusChange: (String) -> Unit,
    onStepProgress: (Int) -> Unit,
    onEditEntry: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val controlsEnabled = enabled && !isEntryLoading && !unsavedEditorChanges
    val editAction = onEditEntry
    val trailing: (@Composable () -> Unit)? = if (editAction != null) {
        { QuickEditEntryButton(editAction, !isSaving) }
    } else {
        null
    }

    InfoCard(
        title = "My Entry",
        icon = AppVectorIcons.EditEntry,
        trailing = trailing,
        modifier = modifier.testTag("nova_quick_edit_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickStatusPicker(
                status = status,
                isManga = media.isManga,
                enabled = controlsEnabled,
                menuOpen = statusMenuOpen,
                onMenuOpenChange = onStatusMenuOpenChange,
                onStatusChange = onStatusChange
            )
            QuickProgressStepper(
                media = media,
                progress = progress,
                enabled = controlsEnabled,
                onStep = onStepProgress
            )
            QuickEditFeedback(
                isEntryLoading = isEntryLoading,
                error = error,
                loadError = loadError,
                unsavedEditorChanges = unsavedEditorChanges,
                isSaving = isSaving
            )
        }
    }
}

/** The one tap out to the full form, disabled while a quick write is in flight. */
@Composable
private fun QuickEditEntryButton(onClick: () -> Unit, enabled: Boolean) {
    TextButton(
        onClick = onClick,
        // Opening the full form mid-save would let it load the entry the server
        // is about to replace, and the response would then land over whatever the
        // reader started editing there.
        enabled = enabled,
        modifier = Modifier.testTag("nova_quick_edit_entry")
    ) {
        Text("Edit Entry")
    }
}

/**
 * The status row and its menu.
 *
 * Split out of the card so the card keeps one branch per concern rather than
 * the menu's five. The menu is also where the selected row's three colours are
 * decided; that belongs beside the rows it colours, not beside the stepper.
 */
@Composable
private fun QuickStatusPicker(
    status: String?,
    isManga: Boolean,
    enabled: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onStatusChange: (String) -> Unit
) {
    Box {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.65f)
                .clickable(
                    enabled = enabled,
                    onClick = { onMenuOpenChange(true) }
                )
                .testTag("nova_quick_status")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = statusIcon(status),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Status",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = statusLabel(status, isManga),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = AppVectorIcons.ExpandMore,
                    contentDescription = "Change status",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { onMenuOpenChange(false) }
        ) {
            ENTRY_STATUSES.forEach { option ->
                val selected = ListStatuses.normalize(status) == option.apiValue
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.labelFor(isManga),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = statusIcon(option.apiValue),
                            contentDescription = null,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = AppVectorIcons.Done,
                                contentDescription = "Current status",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onMenuOpenChange(false)
                        onStatusChange(option.apiValue)
                    },
                    modifier = Modifier.testTag(
                        "nova_quick_status_option_" +
                            option.apiValue.lowercase(Locale.ROOT)
                    )
                )
            }
        }
    }
}

/**
 * The progress count and its two steps, plus the missing-total explanation.
 *
 * The clamp and the ceiling are read here rather than in the card: this is the
 * only widget that needs to know whether a plus tap is allowed, and the estimate
 * above it reads the same pure helpers from the effective entry.
 */
@Composable
private fun QuickProgressStepper(
    media: MediaNode,
    progress: Int,
    enabled: Boolean,
    onStep: (Int) -> Unit
) {
    if (media.hasNotAired) return
    val safeProgress = media.clampedProgress(progress)
    val total = media.progressTotalUnits
    val canStepUp = (total == null || safeProgress < total) && safeProgress < Int.MAX_VALUE
    val canStepDown = safeProgress > 0

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StepButton(
            icon = AppVectorIcons.StepDown,
            contentDescription = "Decrease progress",
            testTag = "nova_quick_minus",
            enabled = enabled && canStepDown,
            onClick = { onStep(-1) }
        )
        Text(
            text = media.quickProgressLabel(safeProgress),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .testTag("nova_quick_progress")
        )
        StepButton(
            icon = AppVectorIcons.StepUp,
            contentDescription = "Increase progress",
            testTag = "nova_quick_plus",
            enabled = enabled && canStepUp,
            onClick = { onStep(+1) }
        )
    }

    val missingTotal = media.missingProgressTotalMessage()
    if (missingTotal != null) {
        Text(
            text = missingTotal,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("nova_quick_unknown_total")
        )
    }
}

/** Loading, save failure, blocked-editor and saving lines, one per state. */
@Composable
private fun QuickEditFeedback(
    isEntryLoading: Boolean,
    error: String?,
    loadError: String?,
    unsavedEditorChanges: Boolean,
    isSaving: Boolean
) {
    // The unsaved-editor line has its own row below; repeating the same
    // sentence here would be one reason printed twice.
    val message = loadError ?: if (!unsavedEditorChanges) error else null
    if (isEntryLoading && loadError == null) {
        QuickLoadingRow("Loading your entry…")
    } else if (message != null) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("nova_quick_error")
        )
    }
    if (unsavedEditorChanges && !isEntryLoading) {
        Text(
            text = com.anisequel.ui.components.detail.UNSAVED_EDITOR_MESSAGE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("nova_quick_unsaved_editor")
        )
    }
    if (isSaving) {
        QuickLoadingRow(
            label = "Saving…",
            modifier = Modifier.testTag("nova_quick_saving")
        )
    }
}

@Composable
private fun QuickLoadingRow(label: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExpressiveLoadingIndicator(modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}
