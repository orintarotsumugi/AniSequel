package com.anisequel.ui.navigation

import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument

/**
 * A character or staff profile opened as a route rather than a sheet.
 *
 * Profiles in the app are sheets over the title that opened them, because that is
 * how a reader explores a cast. A link in a bio or comment has no title underneath
 * it, so the same sheet needs a destination to stand on; this route is that
 * destination. The kind is carried in the path, the id addresses the person and
 * the optional name fills the sheet's loading line on frame one.
 */
object PersonProfileRoutes {
    const val ROUTE = "person/{kind}/{personId}?name={name}"
    const val KIND_ARG = "kind"
    const val ID_ARG = "personId"
    const val NAME_ARG = "name"

    const val KIND_CHARACTER = "character"
    const val KIND_STAFF = "staff"

    fun person(kind: String, personId: Int, name: String? = null): String =
        "person/$kind/$personId?name=${Uri.encode(name.orEmpty())}"

    fun character(personId: Int, name: String? = null): String =
        person(KIND_CHARACTER, personId, name)

    fun staff(personId: Int, name: String? = null): String =
        person(KIND_STAFF, personId, name)
}

val PersonProfileArguments = listOf(
    navArgument(PersonProfileRoutes.KIND_ARG) { type = NavType.StringType },
    navArgument(PersonProfileRoutes.ID_ARG) { type = NavType.IntType },
    navArgument(PersonProfileRoutes.NAME_ARG) {
        type = NavType.StringType
        defaultValue = ""
    }
)
