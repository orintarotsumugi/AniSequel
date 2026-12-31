package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.anisequel.data.model.ProfileAppearance
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.navigation.PersonProfileRoutes
import com.anisequel.ui.viewmodel.rememberPersonProfileHost

/**
 * A character or staff profile opened from an AniList link.
 *
 * The sheet is the same one a title exposes from its cast and crew rows; this
 * screen supplies the destination it otherwise lacks, so a link in a bio or a
 * comment can stay inside the app. An appearance tap leaves for the media route:
 * on return the session restores the suspended person, so Back from the title
 * lands on the person the reader came from.
 */
@Composable
internal fun PersonProfileRouteScreen(
    kind: String,
    personId: Int,
    initialName: String?,
    repository: AniListRepository,
    onBack: () -> Unit,
    onOpenAppearance: (ProfileAppearance) -> Unit
) {
    val profiles = rememberPersonProfileHost(repository)

    LaunchedEffect(kind, personId) {
        if (kind != PersonProfileRoutes.KIND_CHARACTER &&
            kind != PersonProfileRoutes.KIND_STAFF
        ) {
            onBack()
            return@LaunchedEffect
        }
        if (profiles.hasSuspendedAppearance) {
            profiles.restoreSuspended()
        } else if (kind == PersonProfileRoutes.KIND_CHARACTER) {
            profiles.openCharacter(personId, initialName)
        } else {
            profiles.openStaff(personId, initialName)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    )

    profiles.Sheet(
        originKey = null,
        onDismiss = {
            profiles.discardSuspendedAppearance()
            onBack()
        }
    ) { appearance ->
        onOpenAppearance(appearance)
    }
}
