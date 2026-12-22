package com.anisequel.ui.screens.tier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierMediaType
import com.anisequel.domain.tier.TierNewListScope
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import java.util.Locale

/**
 * The question asked before a new list is made: what should it start with?
 *
 * A dialog rather than a default because the three answers are genuinely
 * different boards - a ranking of this season's watching, a plan list, or the
 * whole shelf - and once the list exists the filter is only a sheet away, but
 * starting on the wrong one means the board opens looking empty or overwhelming.
 *
 * It is shown after the "New ... tier list" button, so the chosen shelf is already
 * known and the wording can follow it (watching/reading, plan to watch/read). The
 * reader can still change the filter on the board afterwards; this only picks the
 * starting state.
 */
@Composable
internal fun TierNewListDialog(
    mediaType: TierMediaType,
    onDismiss: () -> Unit,
    onConfirm: (TierNewListScope) -> Unit
) {
    // Keyed on the shelf so switching the section while the dialog is somehow
    // still alive cannot keep a choice worded for the other media type. The
    // default is in-progress: it is the board most lists are opened for, and it
    // avoids opening a fresh ranking on a wall of planning entries.
    var selected by rememberSaveable(mediaType) {
        mutableStateOf(TierNewListScope.IN_PROGRESS)
    }

    AlertDialog(
        modifier = Modifier.testTag("tier_new_list_dialog"),
        onDismissRequest = onDismiss,
        title = { Text("Start a new tier list") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "What should this " +
                        "${mediaType.label.lowercase(Locale.ROOT)} list include? " +
                        "You can change the filter later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TierNewListScope.entries.forEach { scope ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ExpressiveStateChip(
                                label = scope.label(mediaType),
                                selected = scope == selected,
                                onClick = { selected = scope },
                                role = Role.RadioButton,
                                minTouchTargetHeight = 44.dp,
                                onClickLabel = scope.description(mediaType)
                            )
                            if (scope == selected) {
                                Text(
                                    text = scope.description(mediaType),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) {
                Text("Create list")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
