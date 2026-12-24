package com.anisequel.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.ContentLimits
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.viewmodel.ProfileFollowStore

/**
 * What can be done *to* another person's profile: follow them, message them, and
 * the contextual plus that gathers both.
 *
 * Composed only for somebody else's profile with a signed-in viewer (the screen
 * decides, and passes null actions otherwise): every control here acts on the
 * relationship between the viewer and this account, so on the viewer's own profile
 * each of them would be a button with nothing behind it - following yourself is
 * refused by the store, and messaging yourself opens a conversation with nobody.
 *
 * ## The confirmation is not decorative
 *
 * Both directions ask first, and the dialog is the only road to the mutation: the
 * button arms [ProfileFollowStore.FollowState.confirming] and `ToggleFollow` runs
 * only from the dialog's confirm, because the mutation flips both ways and a
 * doubled tap would undo the first. The pending state disables the button and
 * shows the indicator, so a slow answer cannot be tapped into a second flip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSocialActions(
    username: String,
    followState: ProfileFollowStore.FollowState,
    isBlocked: Boolean,
    /** True only for a `FOLLOWER_REQUESTS` profile, where a note can be attached. */
    allowFollowRequestNote: Boolean = false,
    /** Arms the confirmation; the mutation itself waits for [onConfirmToggle]. */
    onRequestToggle: () -> Unit,
    /** Receives the optional note when filing a new follow request, otherwise null. */
    onConfirmToggle: (String?) -> Unit,
    onCancelToggle: () -> Unit,
    onMessageClick: () -> Unit
) {
    if (isBlocked) {
        // A block withholds the profile's list and activity, and a follow or
        // message control drawn over it would promise an action AniList will
        // refuse. Say so instead of offering the tap.
        Column(modifier = Modifier.testTag("profile_blocked")) {
            Text(
                text = "Blocked",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "You blocked this account, so its actions are unavailable.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var plusOpen by rememberSaveable(username) { mutableStateOf(false) }
    var followNote by rememberSaveable(username) { mutableStateOf("") }
    val cancelToggle = {
        followNote = ""
        onCancelToggle()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // The second direction is stated by the relationship badge in the
        // header's identity row, not repeated here: the button says what the
        // viewer does, the badge says what they do back, and two copies of
        // that sentence on one screen would argue over which is stale.

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (followState.isFollowing || followState.followRequested) {
                // Requested shares the Following face: the viewer has done the
                // asking either way, and a filled button for a request still
                // waiting on approval would claim the follow already exists.
                FilledTonalButton(
                    onClick = onRequestToggle,
                    enabled = !followState.isPending,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .bouncyPress()
                        .testTag("profile_follow_button")
                ) {
                    FollowButtonContent(
                        following = followState.isFollowing,
                        requested = followState.followRequested && !followState.isFollowing,
                        pending = followState.isPending
                    )
                }
            } else {
                Button(
                    onClick = onRequestToggle,
                    enabled = !followState.isPending,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .bouncyPress()
                        .testTag("profile_follow_button")
                ) {
                    FollowButtonContent(
                        following = false,
                        pending = followState.isPending
                    )
                }
            }

            OutlinedButton(
                onClick = onMessageClick,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .bouncyPress()
                    .testTag("profile_message_button")
            ) {
                Icon(
                    imageVector = AppVectorIcons.ProfileMessages,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Message")
            }

            IconButton(
                onClick = { plusOpen = true },
                modifier = Modifier
                    .bouncyPress()
                    .testTag("profile_plus_button")
            ) {
                Icon(
                    imageVector = AppVectorIcons.NewActivity,
                    contentDescription = "More actions for $username"
                )
            }
        }

        followState.error?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("profile_follow_error")
            )
        }
    }

    if (followState.confirming) {
        val following = followState.isFollowing
        // A pending request toggles the same AniList way - tapping again
        // withdraws it - so the dialog has to say that, not the unfollow
        // story: nothing is in the feed yet to remove.
        val requested = followState.followRequested && !following
        val showFollowNote = allowFollowRequestNote && !following && !requested
        AlertDialog(
            onDismissRequest = cancelToggle,
            title = {
                Text(
                    when {
                        requested -> "Cancel follow request?"
                        following -> "Unfollow $username?"
                        else -> "Follow $username?"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        when {
                            requested ->
                                "$username has not accepted yet. Cancelling withdraws the request."
                            following ->
                                "Their activity will no longer appear in your following feed."
                            else ->
                                "Their activity will appear in your following feed."
                        }
                    )
                    if (showFollowNote) {
                        OutlinedTextField(
                            value = followNote,
                            onValueChange = {
                                followNote = ContentLimits.clipFollowRequestNote(it)
                            },
                            label = { Text("Note (optional)") },
                            supportingText = {
                                Text(
                                    "Sent with your follow request · " +
                                        "${followNote.length}/${ContentLimits.FOLLOW_REQUEST_NOTE_MAX}"
                                )
                            },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_follow_note")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val note = followNote
                            .trim()
                            .takeIf { showFollowNote && it.isNotBlank() }
                        followNote = ""
                        onConfirmToggle(note)
                    },
                    modifier = Modifier.testTag("profile_follow_confirm")
                ) {
                    Text(
                        when {
                            requested -> "Cancel request"
                            following -> "Remove"
                            else -> "Follow"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = cancelToggle,
                    modifier = Modifier.testTag("profile_follow_cancel")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (plusOpen) {
        ProfilePlusSheet(
            username = username,
            isFollowing = followState.isFollowing,
            onDismiss = { plusOpen = false },
            // The sheet flips `plusOpen` itself once its exit has run (see
            // ProfilePlusSheet); these only act.
            onMessage = onMessageClick,
            onToggleFollow = onRequestToggle
        )
    }
}

/** The follow button's face: its glyph, its pending spinner and its word. */
@Composable
private fun FollowButtonContent(
    following: Boolean,
    requested: Boolean = false,
    pending: Boolean
) {
    if (pending) {
        ExpressiveLoadingIndicator(
            modifier = Modifier
                .size(16.dp)
                .testTag("profile_follow_pending")
        )
        Spacer(modifier = Modifier.width(8.dp))
    } else {
        Icon(
            imageVector = if (following) {
                AppVectorIcons.FollowingPerson
            } else {
                AppVectorIcons.FollowPerson
            },
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
        when {
            requested -> "Requested"
            following -> "Following"
            else -> "Follow"
        }
    )
}

/**
 * The contextual plus on another person's profile.
 *
 * Every row executes: the message row opens the conversation with this person
 * (existing or new, resolved by the messages ViewModel), and the follow row arms
 * the same confirmation the header button arms. Nothing here belongs to the
 * profile's owner - no new activity, which is the owner's own stream to write on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilePlusSheet(
    username: String,
    isFollowing: Boolean,
    onDismiss: () -> Unit,
    onMessage: () -> Unit,
    onToggleFollow: () -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    // A row choice leaves through the sheet's own exit first: the host used to
    // flip `plusOpen` in the same write as the action, unmounting the sheet on
    // that frame while Cancel (which had the helper) animated - two exits for
    // one sheet. The action parks here and runs after the hide, beside the
    // dismissal itself; Cancel parks nothing.
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val dismissAfterAction = rememberSheetDismissal(sheetState) {
        pendingAction?.invoke()
        pendingAction = null
        onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("profile_plus_sheet")
        ) {
            Text(
                text = username,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))
            SheetActionRow(
                icon = AppVectorIcons.ProfileMessages,
                title = "Message $username",
                description = "Start a conversation - choose private or public before sending.",
                tag = "profile_plus_message",
                onClick = {
                    pendingAction = onMessage
                    dismissAfterAction()
                }
            )
            SheetActionRow(
                icon = if (isFollowing) {
                    AppVectorIcons.FollowingPerson
                } else {
                    AppVectorIcons.FollowPerson
                },
                title = if (isFollowing) "Unfollow $username" else "Follow $username",
                description = if (isFollowing) {
                    "Their activity leaves your following feed."
                } else {
                    "Their activity joins your following feed."
                },
                tag = "profile_plus_follow",
                onClick = {
                    pendingAction = onToggleFollow
                    dismissAfterAction()
                }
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

