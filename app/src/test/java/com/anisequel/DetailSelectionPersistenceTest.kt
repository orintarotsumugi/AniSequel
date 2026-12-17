package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.ui.viewmodel.DetailSelectionViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The title page survives a pushed profile route.
 *
 * The detail sheet is a Dialog owned by its host screen, and tapping a friend in
 * the sheet pushes a profile destination over it. The host destination leaves
 * composition, so its plain `remember` selected title used to vanish; Back then
 * landed on the host's list/Home instead of the anime or manga being read. The
 * host's NavBackStackEntry stays alive, so its ViewModel keeps the selection for
 * the round trip.
 */
class DetailSelectionPersistenceTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `the selection ViewModel keeps a title per destination key`() {
        val viewModel = DetailSelectionViewModel()
        val first = viewModel.stateFor(Unit)
        val title = MediaNode(id = 42, type = "MANGA")

        first.value = title

        assertSame(first, viewModel.stateFor(Unit))
        assertEquals(title, viewModel.stateFor(Unit).value)
        assertNull(viewModel.stateFor(7).value)
    }

    @Test
    fun `every host that draws the title sheet retains its selection across navigation`() {
        val hosts = listOf(
            "app/src/main/java/com/anisequel/ui/screens/dashboard/DashboardScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/library/LibraryScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/profile/UserProfileScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaScheduleScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaSearchScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/studio/StudioScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nextup/NovaNextUpScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationMediaScreen.kt"
        )

        for (path in hosts) {
            val screen = source(path)
            if (path.endsWith("NotificationMediaScreen.kt")) {
                // This route fetches its first title by id and lets a relation
                // replace it; both states have to come back to the same page.
                assertTrue(
                    "$path drops its fetched title when a profile covers it",
                    screen.contains("var media by rememberDetailSelection(\"base:\$mediaId:\$mediaType\")")
                )
                assertTrue(
                    "$path drops a followed relation when a profile covers it",
                    screen.contains("var navigated by rememberDetailSelection(\"navigated:\$mediaId:\$mediaType\")")
                )
            } else {
                assertTrue(
                    "$path still keeps the open title in plain remember state",
                    screen.contains("rememberDetailSelection(")
                )
            }
        }
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
