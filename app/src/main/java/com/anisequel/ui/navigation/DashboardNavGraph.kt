package com.anisequel.ui.navigation

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.ArrivingPreferences
import com.anisequel.data.repository.HiddenSequelsPreferences
import com.anisequel.data.repository.QuickAddPreferences
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepository
import com.anisequel.data.repository.RefreshIntervalPreferences
import com.anisequel.ui.screens.dashboard.DashboardScreen
import com.anisequel.ui.screens.recommend.MadeForYouViewModel
import com.anisequel.ui.viewmodel.DashboardViewModel

/**
 * Destinations for the three dashboard flavours:
 *
 *  - [AppRoutes.DASHBOARD]: the signed-in viewer's live sequel recommendations.
 *  - [AppRoutes.DASHBOARD_DEMO]: the offline demo fixture with bundled anime data.
 *  - [AppRoutes.DASHBOARD_USER]: a public profile's sequel recommendations by username scan.
 */
fun NavGraphBuilder.dashboardDestinations(
    navController: NavHostController,
    aniListRepository: AniListRepository,
    mainDashboardViewModel: DashboardViewModel?,
    quickAddPreferences: QuickAddPreferences,
    hiddenSequelsPreferences: HiddenSequelsPreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences,
    arrivingPreferences: ArrivingPreferences,
    /**
     * Opens the Library on one media type, or null for whatever it remembers.
     *
     * The type is a string rather than the profile package's enum because this
     * graph's only job is to hand the choice to `LibraryPreferences`, which
     * stores the enum's name. That keeps the navigation layer from depending on a
     * screen's types just to spell one word.
     */
    onOpenLibrary: (String?) -> Unit,
    onSignInAgain: () -> Unit,
    /**
     * The local, AniList-backed service behind Home's "Made for You" rail.
     *
     * Passed rather than reached for inside the screen: the rail and the full
     * recommendation page must read one profile and one configuration, and this is
     * the graph the app wires them in.
     */
    recommendationRepository: RecommendationRepository,
    recommendationPreferences: RecommendationPreferences,
    /** Where "See all" and "Customize", and a title page's "Find Similar Anime", land. */
    onOpenRecommendations: (seedId: Int?, apply: Boolean) -> Unit,
    /** Hides the rail from its own header; Interface > Nova Home sections restores it. */
    onHideRecommendations: () -> Unit,
    /**
     * Whether the app itself is in the foreground.
     *
     * Passed rather than read here: the freshness check that re-buys the list
     * belongs to the *app* coming back, while a page resumes every time the reader
     * returns to it (from Settings, from a title page, from a sheet). Reading
     * `LocalLifecycleOwner` inside a destination gets the second event, which is
     * what made a Settings round trip re-download the collection. See
     * [com.anisequel.ui.viewmodel.DashboardViewModel.onShown].
     */
    appResumed: Boolean
) {
    composable(AppRoutes.DASHBOARD) {
        // Null until a session exists; the route is only reachable once one
        // does, and a brief hold beats rendering a dashboard that cannot
        // possibly have a token behind it.
        mainDashboardViewModel?.let { dashboardViewModel ->
            // The rail's own view model, keyed on this route. It collects the saved
            // profile, so applying preferences on the full screen updates Home
            // without either page knowing about the other.
            val madeForYouViewModel: MadeForYouViewModel = viewModel(
                factory = MadeForYouViewModel.factory(
                    repository = recommendationRepository,
                    preferences = recommendationPreferences
                )
            )

            DashboardScreen(
                dashboardViewModel = dashboardViewModel,
                appResumed = appResumed,
                quickAddPreferences = quickAddPreferences,
                madeForYouViewModel = madeForYouViewModel,
                onOpenRecommendations = onOpenRecommendations,
                onHideRecommendations = onHideRecommendations,
                // The cast and crew rows open a profile sheet in-app. Null on the
                // demo route below, which is why this is passed rather than read
                // off a ViewModel: the demo deliberately has none.
                repository = aniListRepository,
                onSignInAgain = onSignInAgain,
                onOpenSettings = {
                    navController.navigateSingle(AppRoutes.SETTINGS)
                },
                onOpenNotifications = {
                    navController.navigateSingle(AppRoutes.NOTIFICATIONS)
                },
                // Guarded on the viewer existing rather than on the route:
                // the button only appears on a loaded dashboard, and an
                // avatar that can be tapped before there is a name to open
                // is a route that would have to look one up - which is the
                // request this wiring exists to avoid.
                //
                // The same hop the main bar's Profile tab makes: both ways
                // into the viewer's own profile go through
                // `navigateToMainTab`, so the two cannot disagree about
                // the route - or about what Back does from it.
                onOpenProfile = { viewer ->
                    if (viewer != null) {
                        navController.navigateToMainTab(MainTab.PROFILE, signedIn = true)
                    }
                },
                onOpenStudio = { studioId, studioName ->
                    navController.navigateSingle(StudioRoutes.studio(studioId, studioName))
                },
                onOpenOther = { navController.navigateSingle(AppRoutes.OTHER) },
                onOpenSearch = { navController.navigateToMainTab(MainTab.SEARCH, signedIn = true) },
                onOpenTiers = { navController.navigateToMainTab(MainTab.TIERS, signedIn = true) },
                onOpenLibrary = onOpenLibrary
            )
        }
    }

    composable(AppRoutes.DASHBOARD_DEMO) {
        val demoViewModel: DashboardViewModel = viewModel(
            factory = DashboardViewModel.Factory(aniListRepository, isDemo = true)
        )

        DashboardScreen(
            dashboardViewModel = demoViewModel,
            appResumed = appResumed,
            quickAddPreferences = quickAddPreferences,
            // No rail on the demo: it is an offline fixture with no dataset behind
            // it, and a recommendation card that could only ever say "not
            // connected" on a page that is otherwise a working demo is noise.
            onOpenRecommendations = onOpenRecommendations,
            onSignInAgain = {
                navController.navigate(AppRoutes.LOGIN) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            },
            onOpenSettings = { navController.navigateSingle(AppRoutes.SETTINGS) },
            onOpenStudio = { studioId, studioName ->
                navController.navigateSingle(StudioRoutes.studio(studioId, studioName))
            },
            // The profile is a tab in the demo too: it stacks on the
            // demo dashboard so its back arrow returns Home. See
            // `navigateToMainTab`.
            onOpenProfile = {
                navController.navigateToMainTab(MainTab.PROFILE, signedIn = false)
            },
            onOpenOther = { navController.navigateSingle(AppRoutes.OTHER) },
            onOpenSearch = { navController.navigateToMainTab(MainTab.SEARCH, signedIn = false) },
            onOpenTiers = { navController.navigateToMainTab(MainTab.TIERS, signedIn = false) },
            onOpenLibrary = onOpenLibrary
        )
    }

    composable(
        route = AppRoutes.DASHBOARD_USER,
        arguments = listOf(navArgument("username") { type = NavType.StringType })
    ) { backStackEntry ->
        val username = backStackEntry.arguments?.getString("username").orEmpty()

        // Keyed on the username so switching profiles cannot reuse the
        // ViewModel that is still holding the previous user's list.
        val userViewModel: DashboardViewModel = viewModel(
            key = "dashboard_user_$username",
            factory = DashboardViewModel.Factory(
                aniListRepository = aniListRepository,
                targetUsername = username,
                hiddenSequelsPreferences = hiddenSequelsPreferences,
                refreshIntervalPreferences = refreshIntervalPreferences,
                arrivingPreferences = arrivingPreferences
            )
        )

        DashboardScreen(
            dashboardViewModel = userViewModel,
            appResumed = appResumed,
            quickAddPreferences = quickAddPreferences,
            // "Made for You" is a fact about the viewer, not about the person whose
            // dashboard is being read, so this route deliberately has no rail.
            onOpenRecommendations = onOpenRecommendations,
            repository = aniListRepository,
            onSignInAgain = {
                navController.navigate(AppRoutes.LOGIN) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            },
            onOpenSettings = { navController.navigateSingle(AppRoutes.SETTINGS) },
            // The scanned person, not the viewer. Passing the viewer's name
            // here would have opened the user's own profile from a dashboard
            // that is showing somebody else's list - which looks exactly
            // right on the top bar and is completely wrong.
            onOpenProfile = {
                if (username.isNotBlank()) {
                    navController.navigateSingle(ProfileRoutes.byUsername(username))
                }
            },
            onOpenStudio = { studioId, studioName ->
                navController.navigateSingle(StudioRoutes.studio(studioId, studioName))
            },
            onOpenOther = { navController.navigateSingle(AppRoutes.OTHER) },
            // A scanned dashboard is not the main Home route, so its top-bar
            // shortcuts push destinations rather than popping to a Home that is
            // not on this stack.
            onOpenSearch = { navController.navigateSingle(AppRoutes.SEARCH) },
            onOpenTiers = { navController.navigateSingle(AppRoutes.TIER_LIST) },
            onOpenLibrary = onOpenLibrary
        )
    }
}
