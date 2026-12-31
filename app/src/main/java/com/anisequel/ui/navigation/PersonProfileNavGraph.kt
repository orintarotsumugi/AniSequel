package com.anisequel.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.screens.profile.PersonProfileRouteScreen

/**
 * The standalone character/staff destination for AniList links in Markdown.
 */
fun NavGraphBuilder.personProfileDestinations(
    navController: NavHostController,
    aniListRepository: AniListRepository
) {
    composable(
        route = PersonProfileRoutes.ROUTE,
        arguments = PersonProfileArguments
    ) { entry ->
        val kind = entry.arguments?.getString(PersonProfileRoutes.KIND_ARG).orEmpty()
        val personId = entry.arguments?.getInt(PersonProfileRoutes.ID_ARG) ?: 0
        val name = entry.arguments
            ?.getString(PersonProfileRoutes.NAME_ARG)
            ?.takeIf { it.isNotBlank() }
        PersonProfileRouteScreen(
            kind = kind,
            personId = personId,
            initialName = name,
            repository = aniListRepository,
            onBack = { navController.popBackStack() },
            onOpenAppearance = { appearance ->
                navController.navigateSingle(
                    AppRoutes.notificationMedia(appearance.id, appearance.type)
                )
            }
        )
    }
}
