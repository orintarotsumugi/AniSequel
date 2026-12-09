package com.anisequel.ui.navigation

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepository
import com.anisequel.ui.components.detail.EntryEditor
import com.anisequel.ui.screens.recommend.RecommendationScreen
import com.anisequel.ui.screens.recommend.RecommendationViewModel

/**
 * The recommendation destination, reachable from Home and from a title page.
 *
 * One destination for both entry points, because the two are the same question
 * asked with different starting values: an optional seed id and an optional
 * "apply now". Two routes would be two implementations of one page, and the one
 * added second would drift.
 *
 * The ViewModel is keyed on both arguments rather than on the route. A route key
 * is enough for a page with one state, but this page's whole input is "which
 * title" and "should it already have run"; opening a second title from a title
 * page while one is still on the back stack must not reuse the first one's
 * profile.
 */
fun NavGraphBuilder.recommendationDestination(
    navController: NavHostController,
    recommendationRepository: RecommendationRepository,
    recommendationPreferences: RecommendationPreferences,
    aniListRepository: AniListRepository,
    entryEditor: EntryEditor?
) {
    composable(
        route = AppRoutes.RECOMMENDATIONS,
        arguments = listOf(
            navArgument(AppRoutes.RECOMMENDATION_SEED_ARG) {
                type = NavType.IntType
                defaultValue = -1
            },
            navArgument(AppRoutes.RECOMMENDATION_APPLY_ARG) {
                type = NavType.BoolType
                defaultValue = false
            }
        )
    ) { backStackEntry ->
        val seedId = backStackEntry.arguments
            ?.getInt(AppRoutes.RECOMMENDATION_SEED_ARG)
            ?.takeIf { it > 0 }
        val autoApply = backStackEntry.arguments
            ?.getBoolean(AppRoutes.RECOMMENDATION_APPLY_ARG) == true

        val viewModel: RecommendationViewModel = viewModel(
            key = "recommendations_${seedId ?: 0}_$autoApply",
            factory = RecommendationViewModel.factory(
                repository = recommendationRepository,
                preferences = recommendationPreferences,
                seedAnimeId = seedId,
                autoApply = autoApply
            )
        )

        RecommendationScreen(
            viewModel = viewModel,
            repository = aniListRepository,
            entryEditor = entryEditor,
            onBack = { navController.popBackStack() },
            // The studio a previewed title credits, as a destination above
            // this one - the same route every other host navigates to.
            onOpenStudio = { id, name ->
                navController.navigateSingle(StudioRoutes.studio(id, name))
            }
        )
    }
}
