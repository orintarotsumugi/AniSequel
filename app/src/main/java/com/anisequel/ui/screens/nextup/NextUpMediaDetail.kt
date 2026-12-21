package com.anisequel.ui.screens.nextup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.detailFor
import com.anisequel.data.model.mediaCoverKey
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.withSummaryProgress
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.SequelDetailSheet
import com.anisequel.ui.components.detail.rememberDetailHandoff
import com.anisequel.ui.viewmodel.MediaDetailHost
import com.anisequel.ui.viewmodel.rememberPersonProfileHost
import com.anisequel.ui.viewmodel.rememberPlanningAddHost
import com.anisequel.ui.viewmodel.toMediaNode

/**
 * The shared info page, opened over Next Up rather than pushed as a route.
 *
 * Next Up keeps its deck position, filters and scroll because this is a dialog,
 * not a destination. The sheet is the same one the Library, Schedule, Search and
 * profiles draw; Next Up contributes a summary node and nothing else, which is
 * why a title stored in a collection but since removed from Planning still opens
 * with its full detail and its real AniList actions.
 */
@Composable
fun NextUpMediaDetail(
    media: MediaNode?,
    repository: AniListRepository?,
    detailHost: MediaDetailHost,
    entryEditor: EntryEditor?,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onOpenMedia: (MediaNode) -> Unit,
    onOpenStudio: (Int, String?) -> Unit
) {
    if (media == null) return

    val details by detailHost.details.collectAsStateWithLifecycle()
    val loading by detailHost.loading.collectAsStateWithLifecycle()
    val friends by detailHost.friends.collectAsStateWithLifecycle()
    val friendsLoading by detailHost.friendsLoading.collectAsStateWithLifecycle()
    val planningAdd = rememberPlanningAddHost(
        repository = repository,
        canWrite = canWrite && entryEditor != null
    )
    val quickAddStatuses by planningAdd.statuses.collectAsStateWithLifecycle()
    val profiles = rememberPersonProfileHost(repository)
    val detailHandoff = rememberDetailHandoff()

    val subject = details.detailFor(media)?.withSummaryProgress(media) ?: media
    val key = subject.mediaCoverKey

    if (!detailHandoff.hidden) {
        SequelDetailSheet(
            subject = AnimeDetailSubject.Media(subject),
            onDismiss = {
                profiles.discardSuspendedAppearance()
                onDismiss()
            },
            onAddToPlanning = {},
            onAddToWatching = {},
            onLoadDetail = detailHost.onLoadDetail,
            onLoadFriends = detailHost.onLoadFriends,
            friends = friends[key].orEmpty(),
            isFriendsLoading = key in friendsLoading,
            isDetailLoading = key in loading,
            canWriteToAniList = canWrite && entryEditor != null,
            entryEditor = entryEditor,
            quickAddStatuses = quickAddStatuses,
            onAddMediaToPlanning = planningAdd.onAddToPlanning,
            onAddMediaToWatching = planningAdd.onAddToWatching,
            onOpenMedia = onOpenMedia,
            onOpenStudio = { id, name ->
                detailHandoff.onNavigate()
                onOpenStudio(id, name)
            },
            onOpenCharacter = profiles.onOpenCharacter,
            onOpenStaff = profiles.onOpenStaff,
            personOriginKey = profiles.appearanceOriginKey,
            onReturnToPerson = { profiles.restoreSuspended() }
        )
    }

    profiles.Sheet(
        originKey = media.namespaceKey
    ) { appearance ->
        onOpenMedia(appearance.toMediaNode())
    }
}
