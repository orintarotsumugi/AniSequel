package com.anisequel.ui.screens.notifications

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.detailFor
import com.anisequel.data.model.mediaCoverKey
import com.anisequel.data.model.namespaceKey
import com.anisequel.data.model.withSummaryProgress
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.RepositoryEntryEditor
import com.anisequel.ui.components.detail.SequelDetailSheet
import com.anisequel.ui.viewmodel.MediaDetailHost
import com.anisequel.ui.viewmodel.rememberDetailSelection
import com.anisequel.ui.viewmodel.rememberPersonProfileHost
import com.anisequel.ui.viewmodel.toMediaNode

/**
 * A notification's media target, opened as the real title sheet inside the app.
 *
 * The old route left for `anilist.co` because the detail page is a sheet over a
 * list, not a standalone destination. That was true of the *host*, not of the
 * data: the repository can fetch a title by id alone, so the inbox can open the
 * same sheet with the same write access the Library has.
 *
 * The first title is fetched here because this is the only page that opens one
 * from an id with no summary in hand: the shared store has no node to draw while
 * it waits, and this route needs to say why the open failed. Everything after
 * that first title - the friends row and a relation the reader follows - goes
 * through [MediaDetailHost] like every other host, so the same cache, the same
 * loading flags and the same friends request answer this page too.
 */
@Composable
internal fun NotificationMediaScreen(
    mediaId: Int,
    mediaType: String?,
    repository: AniListRepository,
    detailHost: MediaDetailHost,
    entryEditor: RepositoryEntryEditor?,
    onBack: () -> Unit,
    onOpenStudio: (Int, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    // Both the first title and a relation followed from it survive a pushed
    // profile (and a rotation) on the destination's ViewModel; the fetch below
    // only runs when there is no retained node to draw.
    var media by rememberDetailSelection("base:$mediaId:$mediaType")
    var error by remember(mediaId, mediaType) { mutableStateOf<String?>(null) }
    var attempt by remember(mediaId, mediaType) { mutableIntStateOf(0) }
    // A relation followed from the first title replaces the page in place, the
    // way every other host walks a franchise; it does not push a second copy of
    // this route. The shared host then owns that title's detail and friends.
    var navigated by rememberDetailSelection("navigated:$mediaId:$mediaType")

    // The detail page is a Dialog - a window of its own - so pushing the studio
    // route underneath it leaves that window covering the page the reader asked
    // for until the notification route finally leaves the composition. Every other
    // host closes its sheet before opening a studio; this one passed the callback
    // straight through. The flag hides the sheet for the handoff, and the resume
    // effect brings it back when the reader returns from the studio.
    var studioHandoff by remember(mediaId, mediaType) { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        studioHandoff = false
        onPauseOrDispose { }
    }

    // The cast and crew rows' person. This host passed no callbacks before, so
    // the detail sheet drew those cards as captions and a tap on a face did
    // nothing - the one title page in the app where reading about a character
    // or a creator stopped at the row. The sheet is drawn as a sibling below,
    // for the reason every host draws it there: a sheet opened from inside
    // the detail sheet would cover it.
    val profiles = rememberPersonProfileHost(repository)

    val details by detailHost.details.collectAsStateWithLifecycle()
    val friendRows by detailHost.friends.collectAsStateWithLifecycle()
    val friendsLoading by detailHost.friendsLoading.collectAsStateWithLifecycle()
    val detailLoading by detailHost.loading.collectAsStateWithLifecycle()

    LaunchedEffect(mediaId, mediaType, attempt) {
        if (media != null) return@LaunchedEffect
        error = null
        repository.getMediaDetail(mediaId, mediaType)
            .onSuccess { media = it }
            .onFailure { error = it.message ?: "Couldn't open that title." }
    }

    // The first title's detail is the request above; a relation's is the shared
    // host's. Friends are always the host's, which is what was missing here: the
    // sheet's default `onLoadFriends` is a no-op, so this route drew the friends
    // slot as an empty list forever.
    val shown = navigated?.let { summary ->
        details.detailFor(summary)?.withSummaryProgress(summary) ?: summary
    } ?: media
    LaunchedEffect(shown?.id, shown?.type, navigated) {
        shown?.let { node ->
            if (navigated != null) detailHost.onLoadDetail(node.id, node.type)
            detailHost.onLoadFriends(node.id, node.type)
        }
    }

    BackHandler(enabled = !studioHandoff, onBack = onBack)

    val loaded = shown
    when {
        loaded != null && !studioHandoff -> SequelDetailSheet(
            subject = AnimeDetailSubject.Media(loaded),
            onDismiss = {
                profiles.discardSuspendedAppearance()
                onBack()
            },
            onAddToPlanning = { _ -> },
            onLoadDetail = { id, type ->
                // The route handles the title it opened; a relation walked to
                // from inside the sheet goes through the shared cache.
                if (navigated != null) detailHost.onLoadDetail(id, type)
            },
            onLoadFriends = detailHost.onLoadFriends,
            friends = friendRows[loaded.mediaCoverKey].orEmpty(),
            isFriendsLoading = loaded.mediaCoverKey in friendsLoading,
            isDetailLoading = loaded.mediaCoverKey in detailLoading,
            canWriteToAniList = entryEditor != null,
            entryEditor = entryEditor,
            onOpenMedia = { node -> navigated = node },
            onOpenStudio = { id, name ->
                // Close first: a Dialog stays above the route pushed behind it
                // until this screen is disposed.
                studioHandoff = true
                onOpenStudio(id, name)
            },
            onOpenCharacter = profiles.onOpenCharacter,
            onOpenStaff = profiles.onOpenStaff,
            personOriginKey = profiles.appearanceOriginKey,
            onReturnToPerson = { profiles.restoreSuspended() }
        )

        // The studio route is on top; this screen only has to stop drawing a
        // spinner while it waits to come back.
        loaded != null -> Box(modifier = modifier.fillMaxSize())

        error != null -> MediaMessage(
            message = error.orEmpty(),
            onBack = onBack,
            onRetry = { attempt++ },
            modifier = modifier
        )

        else -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator(modifier = Modifier.size(36.dp))
        }
    }

    // The person page, over this title. Drawn after the `when` rather than
    // inside its branch - a statement there ends the branch, and the branches
    // after it stop parsing as branches. An appearance tap replaces the
    // title with the appearance's, through the same `navigated` the detail
    // sheet's own relations use.
    profiles.Sheet(
        originKey = shown?.namespaceKey
    ) { appearance ->
        navigated = appearance.toMediaNode()
    }
}

@Composable
private fun MediaMessage(
    message: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Icon(
                imageVector = AppVectorIcons.ChevronRight,
                contentDescription = "Back",
                modifier = Modifier.graphicsLayer { rotationZ = 180f }
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp),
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
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}
