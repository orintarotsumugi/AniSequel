package com.anisequel.ui.navigation

import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument

/**
 * The Wrap-Up page's route and its optional query arguments.
 *
 * The username, user id and demo flag mirror the profile the reader opened the
 * page from, so the page can build the same overview ViewModel key and fetch the
 * same profile answer the profile already showed.
 *
 * Every argument has a non-null default: a composable route is matched exactly,
 * so an omitted query parameter would otherwise find no destination and navigate
 * nowhere silently. The builder always writes all three, encoded where needed.
 */
object WrapUpRoutes {
    const val ROUTE = "profile_wrapup?username={username}&userId={userId}&demo={demo}"
    const val USERNAME_ARG = "username"
    const val USER_ID_ARG = "userId"
    const val DEMO_ARG = "demo"

    fun wrapUp(username: String, userId: Int?, demo: Boolean): String =
        "profile_wrapup?username=${Uri.encode(username)}&userId=${userId ?: -1}&demo=$demo"
}

val WrapUpArguments = listOf(
    navArgument(WrapUpRoutes.USERNAME_ARG) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    },
    navArgument(WrapUpRoutes.USER_ID_ARG) {
        type = NavType.IntType
        defaultValue = -1
    },
    navArgument(WrapUpRoutes.DEMO_ARG) {
        type = NavType.BoolType
        defaultValue = false
    }
)
