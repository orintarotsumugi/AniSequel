package com.anisequel.ui.components.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MissedSequel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.pageUrl
import com.anisequel.domain.list.ListStatuses
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.components.cards.HoldAndSwipePlanningButton
import com.anisequel.ui.components.cards.QuickAddPlanningButton
import androidx.compose.foundation.shape.RoundedCornerShape
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.viewmodel.QuickAddStatus

/**
 * The action row on the title page, under the hero.
 *
 * The external AniList link is always offered. The interactive Hold-and-Swipe
 * quick add is offered for **any title that is not already on one of the
 * viewer's lists**:
 *
 *  - A [AnimeDetailSubject.Sequel] from the dashboard keeps the dashboard's own
 *    write, because that write also recomputes the recommendation list the card
 *    came from.
 *  - Any other title ([AnimeDetailSubject.Media]) goes through the screen's
 *    [com.anisequel.ui.viewmodel.PlanningAddStore], so a title opened from the
 *    Library, a studio page, a profile's favourites or the activity feed can be
 *    planned without leaving the sheet.
 *
 * A title that is already tracked shows a badge instead of an add button. That
 * is not decoration: AniList's mutations *overwrite* the entry, so offering
 * "Add to Planning" on a completed show would silently move it back to Planning
 * and lose the status the reader chose. The badge names the status exactly -
 * completed, on-hold, dropped, and rewatching, which used to be drawn as the
 * generic watching badge. The status is read from the viewer's own
 * `mediaListEntry` (the detail query is viewer-scoped), and the hosts that
 * open titles straight off a list fold the list entry's status into the summary
 * they hand the sheet so the badge is right on the first frame. See
 * [DetailActionState.trackedStatus].
 *
 * It sits in the page's own scroll rather than pinned to the bottom of the sheet,
 * because the sheet's bottom edge belongs to the capsule that switches between the
 * page and the entry editor - two floating bars over one page is one too many.
 *
 * The row is one action or two. When there is nothing to add it does not stretch
 * its one button to fill the space - see the note on the button.
 */
@Composable
fun DetailActionRow(
    subject: AnimeDetailSubject,
    canWriteToAniList: Boolean,
    context: Context,
    modifier: Modifier = Modifier,
    /**
     * This title's quick-add state, from the screen's
     * [com.anisequel.ui.viewmodel.PlanningAddHost].
     *
     * Defaulted so a host that never wires the store still draws the row; a
     * title that is already listed then gets its badge from `mediaListEntry`
     * alone, and one that is not gets a button that only reports the failure.
     */
    quickAddStatus: QuickAddStatus = QuickAddStatus(),
    onAddMediaToPlanning: (MediaNode) -> Unit = {},
    onAddMediaToWatching: (MediaNode) -> Unit = {},
    onAddToPlanning: (MissedSequel) -> Unit = {},
    onAddToWatching: (MissedSequel) -> Unit = {},
    /**
     * Whether the detail query for this title is still in flight.
     *
     * The quick add is held back until it answers: the detail is what says
     * whether the viewer already tracks this show (`mediaListEntry`), and a
     * button that offers to plan a completed title - then flips to its badge a
     * frame later - is a control that can silently rewrite a status the reader
     * chose. AniList's mutation overwrites the entry. A summary that already
     * knows the status (a Library row, an arriving entry) draws its badge
     * immediately either way.
     */
    isDetailLoading: Boolean = false,
    holdDurationSeconds: Int = 3,
    swipeEnabled: Boolean = true,
    onEditEntry: (() -> Unit)? = null,
    /**
     * Opens the recommendation destination seeded with this title.
     *
     * Null on a host that has no recommendation route to open — the demo
     * dashboard, a preview — where the button would be a control that navigates
     * nowhere. The host closes this sheet before navigating: it is a full-screen
     * page, and a sheet left drawn over it would be the "window floating over the
     * destination" this action replaced.
     */
    onFindSimilar: (() -> Unit)? = null
) {
    val sequel = subject.sequel
    val media = subject.media
    val listStatus = media.mediaListEntry?.status
    val state = DetailActionState(
        listStatus = listStatus,
        quickAddStatus = quickAddStatus,
        isDetailLoading = isDetailLoading,
        hasSequel = sequel != null
    )

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackActions = maxWidth < 380.dp
            if (stackActions) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AniListLinkButton(context, subject, Modifier.fillMaxWidth())
                    DetailQuickAdd(
                        subject = subject,
                        state = state,
                        quickAddStatus = quickAddStatus,
                        canWriteToAniList = canWriteToAniList,
                        onAddMediaToPlanning = onAddMediaToPlanning,
                        onAddMediaToWatching = onAddMediaToWatching,
                        onAddToPlanning = onAddToPlanning,
                        onAddToWatching = onAddToWatching,
                        holdDurationSeconds = holdDurationSeconds,
                        swipeEnabled = swipeEnabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AniListLinkButton(context, subject, Modifier.weight(1f))
                    DetailQuickAdd(
                        subject = subject,
                        state = state,
                        quickAddStatus = quickAddStatus,
                        canWriteToAniList = canWriteToAniList,
                        onAddMediaToPlanning = onAddMediaToPlanning,
                        onAddMediaToWatching = onAddMediaToWatching,
                        onAddToPlanning = onAddToPlanning,
                        onAddToWatching = onAddToWatching,
                        holdDurationSeconds = holdDurationSeconds,
                        swipeEnabled = swipeEnabled,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
        }

        EntryStatusEditAction(
            visible = state.showEntryEdit && canWriteToAniList && onEditEntry != null,
            label = ListStatuses.label(
                status = state.editableStatus,
                isManga = media.isManga
            ),
            onClick = { onEditEntry?.invoke() }
        )

        if (onFindSimilar != null) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onFindSimilar,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("find_similar_anime")
            ) {
                Icon(
                    imageVector = AppVectorIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Find Similar Anime")
            }
        }

        // The sheet is opened from four screens and only the dashboard owns a
        // snackbar, so a failed write says so here, under the control that made
        // it. Was silently swallowed when the hosts passed empty lambdas.
        quickAddStatus.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("sheet_quick_add_error")
            )
        }
    }
}

@Composable
private fun AniListLinkButton(
    context: Context,
    subject: AnimeDetailSubject,
    modifier: Modifier
) {
    OutlinedButton(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(subject.media.pageUrl)))
            }
        },
        modifier = modifier
            .height(48.dp)
            .bouncyPress(pressedScale = 0.96f),
        shape = MaterialTheme.shapes.small
    ) {
        Icon(
            imageVector = AppVectorIcons.OpenInBrowser,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("AniList", maxLines = 1)
    }
}

@Composable
private fun DetailQuickAdd(
    subject: AnimeDetailSubject,
    state: DetailActionState,
    quickAddStatus: QuickAddStatus,
    canWriteToAniList: Boolean,
    onAddMediaToPlanning: (MediaNode) -> Unit,
    onAddMediaToWatching: (MediaNode) -> Unit,
    onAddToPlanning: (MissedSequel) -> Unit,
    onAddToWatching: (MissedSequel) -> Unit,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    modifier: Modifier
) {
    subject.sequel?.let { sequel ->
        SequelQuickAdd(
            sequel = sequel,
            canWriteToAniList = canWriteToAniList,
            onAddToPlanning = onAddToPlanning,
            onAddToWatching = onAddToWatching,
            holdDurationSeconds = holdDurationSeconds,
            swipeEnabled = swipeEnabled,
            modifier = modifier
        )
    } ?: if (state.showMediaAction || state.trackedStatus != null) {
        MediaQuickAdd(
            media = subject.media,
            isPlanned = state.isPlanned,
            isWatching = state.isWatching,
            trackedStatus = state.trackedStatus,
            isManga = subject.media.isManga,
            canWriteToAniList = canWriteToAniList,
            status = quickAddStatus,
            onAddToPlanning = onAddMediaToPlanning,
            onAddToWatching = onAddMediaToWatching,
            holdDurationSeconds = holdDurationSeconds,
            swipeEnabled = swipeEnabled,
            modifier = modifier
        )
    } else {
        Unit
    }
}

@Composable
private fun EntryStatusEditAction(
    visible: Boolean,
    label: String,
    onClick: () -> Unit
) {
    if (!visible) return
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .padding(top = 4.dp)
            .testTag("info_edit_list_entry")
    ) {
        Icon(
            imageVector = AppVectorIcons.EditEntry,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Edit $label entry")
    }
}

/** The dashboard recommendation's own path, unchanged: its write moves the card. */
@Composable
private fun SequelQuickAdd(
    sequel: MissedSequel,
    canWriteToAniList: Boolean,
    onAddToPlanning: (MissedSequel) -> Unit,
    onAddToWatching: (MissedSequel) -> Unit,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    modifier: Modifier
) {
    if (!canWriteToAniList && !sequel.isSavedToList) {
        SignInToAddButton(
            onClick = { onAddToPlanning(sequel) },
            modifier = modifier
        )
    } else {
        HoldAndSwipePlanningButton(
            sequel = sequel,
            onAddToPlanning = { onAddToPlanning(sequel) },
            onAddToWatching = { onAddToWatching(sequel) },
            holdDurationSeconds = holdDurationSeconds,
            swipeEnabled = swipeEnabled,
            modifier = modifier
        )
    }
}

/**
 * Any other title's quick add: tap for Planning, hold or swipe for Watching.
 *
 * Recommends the store's write even when it cannot work - the store turns that
 * into the inline "sign in" line rather than the row hiding the control, which
 * is what tells a signed-out reader *why* they cannot do it.
 */
@Composable
private fun MediaQuickAdd(
    media: MediaNode,
    isPlanned: Boolean,
    isWatching: Boolean,
    trackedStatus: String? = null,
    isManga: Boolean = false,
    canWriteToAniList: Boolean,
    status: QuickAddStatus,
    onAddToPlanning: (MediaNode) -> Unit,
    onAddToWatching: (MediaNode) -> Unit,
    holdDurationSeconds: Int,
    swipeEnabled: Boolean,
    modifier: Modifier
) {
    if (trackedStatus != null) {
        TrackedStatusBadge(
            mediaId = media.id,
            status = trackedStatus,
            isManga = isManga,
            modifier = modifier
        )
        return
    }

    if (!canWriteToAniList && !isPlanned && !isWatching) {
        SignInToAddButton(
            onClick = { onAddToPlanning(media) },
            modifier = modifier
        )
        return
    }

    QuickAddPlanningButton(
        mediaId = media.id,
        isAddedToPlanning = isPlanned,
        isAddedToWatching = isWatching,
        isBusy = status.isBusy,
        onAddToPlanning = { onAddToPlanning(media) },
        onAddToWatching = { onAddToWatching(media) },
        holdDurationSeconds = holdDurationSeconds,
        swipeEnabled = swipeEnabled,
        isManga = isManga,
        modifier = modifier
    )
}

@Composable
private fun TrackedStatusBadge(
    mediaId: Int,
    status: String,
    isManga: Boolean,
    modifier: Modifier
) {
    val statusColors = AniSequelTheme.statusColors
    val label = ListStatuses.label(status = status, isManga = isManga)
    OutlinedButton(
        onClick = {},
        enabled = false,
        modifier = modifier
            .fillMaxWidth()
            // A floor, not a fixed height: the status label is text the reader
            // can enlarge, and a Material button's own vertical padding already
            // spends 16dp of the 44. Pinning the box clipped the label at large
            // Text sizes instead of letting the badge grow with it.
            .heightIn(min = 44.dp)
            .clearAndSetSemantics { contentDescription = label }
            .testTag("tracked_status_button_$mediaId"),
        shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
        colors = ButtonDefaults.outlinedButtonColors(
            disabledContentColor = statusColors.info,
            disabledContainerColor = statusColors.infoContainer
        )
    ) {
        Icon(
            imageVector = AppVectorIcons.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SignInToAddButton(
    onClick: () -> Unit,
    modifier: Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            // Matches the AniList button beside it; see the note there.
            .height(48.dp)
            .bouncyPress(pressedScale = 0.96f)
            .testTag("sheet_sign_in_to_add_button"),
        shape = MaterialTheme.shapes.small
    ) {
        Icon(
            imageVector = AppVectorIcons.Login,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Sign in to add")
    }
}
