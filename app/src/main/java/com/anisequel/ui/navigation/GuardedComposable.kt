package com.anisequel.ui.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable as composeDestination
import com.anisequel.ui.components.GuardedTransitionContent

/**
 * Registers a Compose destination whose leaving content stops receiving touches.
 *
 * Every route in this package goes through here rather than importing
 * navigation-compose's `composable` directly. The plain registration lets the
 * outgoing destination stay on top and hit-testable during a pop, so the first
 * scroll on the revealed page was swallowed by the page that was already
 * leaving - the same bug [GuardedTransitionContent] fixes inside Settings.
 *
 * Only the transition parameters are left at their defaults (null): when a
 * destination sets none of its own, NavHost falls back to the project's
 * route-level enter/exit/popEnter/popExit transitions in `AppNavigation`, so the
 * guard does not replace the app's motion. Passing `enterTransition = null`
 * explicitly also selects navigation-compose's transition-aware overload while
 * leaving that fallback intact.
 */
fun NavGraphBuilder.composable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) {
    composeDestination(
        route = route,
        arguments = arguments,
        deepLinks = deepLinks,
        enterTransition = null
    ) { entry ->
        GuardedTransitionContent {
            content(entry)
        }
    }
}
