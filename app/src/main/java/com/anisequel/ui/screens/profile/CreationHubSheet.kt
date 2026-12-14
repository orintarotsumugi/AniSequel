package com.anisequel.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.FollowUser
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.viewmodel.UserActivityViewModel

/**
 * The + button's front door: a new activity, or a message to somebody.
 *
 * The two are different AniList operations and the sheet says so before either is
 * chosen. "New activity" is `SaveTextActivity` - a public post to the viewer's own
 * stream, with no recipient and no privacy to pick. "Send a message" is
 * `SaveActivityMessage` via the inbox's own conversation opening, where the
 * recipient is chosen here and the audience (private by default) is chosen in the
 * message composer itself. Routing a message through the activity composer, or a
 * status through the message mutation, would publish one thing while naming the
 * other - the failure this sheet exists to prevent.
 *
 * "Open" is a state on the feed's ViewModel ([UserActivityViewModel.creationHubOpen]),
 * not a tab-local boolean, for the reason every host here is a sibling of the tab
 * content: the sheet is a window, and the tab's `AnimatedContent` would dispose it.
 *
 * ## Who can be messaged from here
 *
 * The picker lists the people the viewer follows - the accounts their following
 * feed already names. Messaging a stranger is still possible the other way in (a
 * profile's Message action), but this door does not pretend to an address book the
 * app does not hold: with nobody followed, it says so rather than drawing an
 * empty list over a dead end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreationHubSheetHost(
    activityViewModel: UserActivityViewModel,
    following: List<FollowUser>,
    onPickRecipient: (FollowUser) -> Unit
) {
    val open by activityViewModel.creationHubOpen.collectAsStateWithLifecycle()
    if (!open) return

    val sheetState = rememberFullHeightSheetState()
    // Choosing a row leaves through the sheet's own exit first and only then
    // reports: the old startActivity flipped the hub's boolean in the same
    // write as opening the composer, which unmounted the hub on that frame -
    // no exit, whatever the comment beside it claimed about dismissing first
    // (a flow flip is not a hide). The chosen action parks here and runs in
    // the dismissal callback, after the hide, beside the hub's own dismissal.
    var pickingRecipient by rememberSaveable { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val dismissAfterAction = rememberSheetDismissal(sheetState) {
        pendingAction?.invoke()
        pendingAction = null
        // Every exit lands back on the Create menu next time: the pane flag is
        // saveable (it survives the host's early return below), so leaving
        // from the picker used to reopen the hub straight on the picker.
        pickingRecipient = false
        activityViewModel.dismissCreationHub()
    }

    fun startActivity() {
        pendingAction = { activityViewModel.openComposer() }
        dismissAfterAction()
    }

    ModalBottomSheet(
        onDismissRequest = {
            pickingRecipient = false
            activityViewModel.dismissCreationHub()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("creation_hub_sheet")
        ) {
            if (pickingRecipient) {
                Text(
                    text = "Send a message",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose who receives it. You will pick private or public before sending.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (following.isEmpty()) {
                    Text(
                        text = "Follow someone first, or open their profile and tap Message.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("creation_hub_no_recipients")
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .testTag("creation_hub_recipients"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(following, key = { it.id }) { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pendingAction = { onPickRecipient(person) }
                                        dismissAfterAction()
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("creation_hub_recipient_${person.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MessageAvatar(counterpart = person, size = 36.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { pickingRecipient = false }) {
                    Text("Back")
                }
            } else {
                Text(
                    text = "Create",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                CreationHubRow(
                    icon = AppVectorIcons.NewActivity,
                    title = "New activity",
                    description = "A public post to your AniList profile stream.",
                    tag = "creation_hub_activity",
                    onClick = ::startActivity
                )
                CreationHubRow(
                    icon = AppVectorIcons.ProfileMessages,
                    title = "Send a message",
                    description = "Message someone you follow - private by default.",
                    tag = "creation_hub_message",
                    onClick = { pickingRecipient = true }
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = {
                        pendingAction = null
                        dismissAfterAction()
                    }
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

/** One executable choice in the hub: glyph, what it does, and what it posts to. */
@Composable
private fun CreationHubRow(
    icon: ImageVector,
    title: String,
    description: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
