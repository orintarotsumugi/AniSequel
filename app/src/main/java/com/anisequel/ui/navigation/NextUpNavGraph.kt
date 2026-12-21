package com.anisequel.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anisequel.data.repository.AniListPlanningSource
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.NextUpStore
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.components.nova.NovaBackdrop
import com.anisequel.ui.screens.nextup.NextUpMessage
import com.anisequel.ui.screens.nextup.NextUpViewModel
import com.anisequel.ui.screens.nextup.NovaNextUpScreen
import com.anisequel.ui.viewmodel.MediaDetailHost

/**
 * Next Up's destination.
 *
 * The ViewModel is keyed on the account id, so signing in as somebody else in
 * the same process cannot reuse the previous reader's deck, filters or picker
 * session. The store is account-keyed as well; the key here is a second wall,
 * not the only one.
 *
 * A null viewer id is either a dashboard that has not answered yet or the
 * signed-out demo, whose Other hub exposes Next Up; the waiting copy follows
 * [signedIn] so the demo is told it is signed out instead of waiting for a
 * session that is never coming.
 */
fun NavGraphBuilder.nextUpDestination(
    navController: NavHostController,
    viewerId: Int?,
    aniListRepository: AniListRepository,
    nextUpStore: NextUpStore,
    detailHost: MediaDetailHost,
    entryEditor: EntryEditor?,
    signedIn: Boolean,
    onOpenStudio: (Int, String?) -> Unit
) {
    composable(AppRoutes.NEXT_UP) {
        if (viewerId == null) {
            // The hub exposes Next Up in the signed-out demo too; claiming the
            // dashboard is still loading there sent a demo reader looking for a
            // session that does not exist.
            NextUpWaiting(forDashboard = signedIn) { navController.popBackStack() }
        } else {
            val viewModel: NextUpViewModel = viewModel(
                key = "next_up_$viewerId",
                factory = NextUpViewModel.factory(
                    source = AniListPlanningSource(aniListRepository, viewerId),
                    store = nextUpStore,
                    accountId = viewerId
                )
            )
            NovaNextUpScreen(
                viewModel = viewModel,
                repository = aniListRepository,
                detailHost = detailHost,
                entryEditor = entryEditor,
                canWrite = signedIn && entryEditor != null,
                onBack = { navController.popBackStack() },
                onOpenStudio = onOpenStudio
            )
        }
    }
}

@Composable
private fun NextUpWaiting(
    forDashboard: Boolean,
    onBack: () -> Unit
) {
    NovaBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
        ) {
            NextUpMessage(
                icon = AppVectorIcons.AnimeSparkle,
                title = if (forDashboard) "Waiting for your session" else "Signed out",
                body = "Next Up needs the AniList profile it should read Planning from. " +
                    "If this stays here, open Home once so the session finishes loading, " +
                    "then come back.",
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp),
                actionLabel = "Go back",
                onAction = onBack
            )
        }
    }
}
