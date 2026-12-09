package com.anisequel.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.anisequel.ui.screens.login.LoginScreen
import com.anisequel.ui.viewmodel.AuthUiState
import com.anisequel.ui.viewmodel.AuthViewModel

/**
 * The sign-in destination.
 *
 * Offers AniList OAuth sign-in, token paste, username scan (read-only), and the
 * offline demo fixture.
 */
fun NavGraphBuilder.authDestinations(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    authState: AuthUiState
) {
    composable(AppRoutes.LOGIN) {
        LoginScreen(
            authViewModel = authViewModel,
            authState = authState,
            // `navigateSingle`, not a raw `navigate`: this button keeps accepting
            // taps while the dashboard is still travelling in, and a raw navigate
            // pushed a second copy of it per tap - Back then walked through
            // identical demo dashboards that looked like the button had done
            // nothing. No `popUpTo`, deliberately: Back from the demo still
            // returns to sign-in, which is the behaviour this route has always
            // had; only the duplicate push was wrong.
            onStartDemo = {
                navController.navigateSingle(AppRoutes.DASHBOARD_DEMO)
            },
            onScanUsername = { username ->
                navController.navigateSingle(AppRoutes.userDashboard(username))
            }
        )
    }
}
