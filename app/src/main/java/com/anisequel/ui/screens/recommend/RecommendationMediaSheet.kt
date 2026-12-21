package com.anisequel.ui.screens.recommend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.network.missingThingJoke
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.detail.SequelDetailSheet
import com.anisequel.ui.components.detail.rememberDetailHandoff
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.viewmodel.rememberPersonProfileHost
import com.anisequel.ui.viewmodel.rememberPlanningAddHost

/**
 * A recommended title's own page, over the recommendation screen.
 *
 * The same shape a notification's media target uses: fetch by id, then draw the
 * real [SequelDetailSheet]. The recommendation row only handed over an AniList
 * id, so opening the AniList app or a web page would be the only alternative —
 * and the app already has the page.
 *
 * Following a relation replaces the id rather than stacking a second sheet, which
 * is what the detail window does when its host owns the subject. The previous
 * title is kept by that window, so its Back control returns here; this preview
 * keeps the current page mounted while the next id resolves, or the window - and
 * the history with it - would be destroyed at the first hop.
 */
@Composable
internal fun RecommendationMediaSheet(
    mediaId: Int,
    repository: AniListRepository,
    entryEditor: EntryEditor?,
    /**
     * Opens a studio's page from the credits on this title.
     *
     * Required, not defaulted to a no-op: this preview used to pass nothing,
     * so the detail sheet's default swallowed the tap and the studio credit
     * drew as a live control that did nothing - from the one screen whose
     * whole purpose is "who made things like this".
     */
    onOpenStudio: (Int, String?) -> Unit,
    onDismiss: () -> Unit
) {
    // The cast and crew rows' person, on the same terms as the notification
    // route: without it the title this preview opens is the one place in the
    // app where a face in the cast row cannot be tapped.
    val profiles = rememberPersonProfileHost(repository)
    val detailHandoff = rememberDetailHandoff()
    // Saveable, keyed on the root id: pushing a studio from this preview
    // disposes the composition, and returning must open the same title the
    // reader left rather than resetting to the recommendation's root.
    var currentId by rememberSaveable(mediaId) { mutableStateOf(mediaId) }
    // The id's namespace, carried with it. A credit tap can land on a manga
    // (a creator's works, a source novel in the relations), and an id alone
    // resolves against whichever namespace AniList prefers - the fetch then
    // opens the wrong title or none at all, which is the "tapping a manga
    // credit does nothing" report. The root recommendation is anime (the
    // dataset is), so ANIME is only the starting value; every hop replaces it
    // with the node it came from, and a hop with no type keeps the current.
    var currentType by rememberSaveable(mediaId) { mutableStateOf("ANIME") }
    // Keyed on the root id, not on the current one: a relation must not clear the
    // page that is already open. The sheet owns the history of replaced titles,
    // and it cannot keep that history if this host removes it for the length of
    // one network request. The previous page stays behind the new summary until
    // the response arrives.
    var media by remember(mediaId) { mutableStateOf<MediaNode?>(null) }
    var error by remember(currentId) { mutableStateOf<String?>(null) }
    var attempt by remember(currentId) { mutableIntStateOf(0) }
    var loading by remember(mediaId) { mutableStateOf(true) }

    LaunchedEffect(currentId, currentType, attempt) {
        error = null
        loading = true
        repository.getMediaDetail(currentId, currentType)
            .onSuccess { media = it }
            .onFailure { error = it.message ?: "Couldn't open that title." }
        loading = false
    }

    BackHandler(enabled = !detailHandoff.hidden, onBack = onDismiss)

    val loaded = media
    if (loaded != null) {
        val planning = rememberPlanningAddHost(repository, canWrite = entryEditor != null)
        val planningStatuses by planning.statuses.collectAsStateWithLifecycle()
        if (!detailHandoff.hidden) {
            SequelDetailSheet(
                subject = AnimeDetailSubject.Media(loaded),
                onDismiss = {
                    profiles.discardSuspendedAppearance()
                    onDismiss()
                },
                onAddToPlanning = { _ -> },
                onLoadDetail = { _, _ -> },
                // This is the recommendation system's standalone preview: it has no
                // MediaDetailHost, so there is no friends store to ask. Passing the
                // no-op explicitly keeps that a decision rather than an omitted default.
                onLoadFriends = { _, _ -> },
                isDetailLoading = loading,
                canWriteToAniList = entryEditor != null,
                entryEditor = entryEditor,
                onOpenMedia = { node ->
                    currentId = node.id
                    currentType = node.type ?: currentType
                },
                onOpenStudio = { id, name ->
                    detailHandoff.onNavigate()
                    onOpenStudio(id, name)
                },
                onOpenCharacter = profiles.onOpenCharacter,
                onOpenStaff = profiles.onOpenStaff,
                personOriginKey = profiles.appearanceOriginKey,
                onReturnToPerson = { profiles.restoreSuspended() },
                quickAddStatuses = planningStatuses,
                onAddMediaToPlanning = planning.onAddToPlanning,
                onAddMediaToWatching = planning.onAddToWatching
            )
            // The person page, over this preview. An appearance tap swaps the
            // preview's title for the appearance's, the way its own relations do.
            profiles.Sheet(
                originKey = loaded.namespaceKey
            ) { appearance ->
                currentId = appearance.id
                currentType = appearance.type ?: currentType
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        val message = error
        if (message == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(26.dp))
                Text(
                    text = "Opening that title…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "That title didn't open",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // The failure joke every other empty state in the app carries:
                // a title that will not open is a thing AniList could not find,
                // and saying so with a straight face was the whole complaint.
                Text(
                    text = missingThingJoke("recommendation:$currentId:$currentType:$attempt"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
                TextButton(onClick = { attempt++ }) { Text("Try again") }
                TextButton(onClick = onDismiss) { Text("Back to recommendations") }
            }
        }
    }
}
