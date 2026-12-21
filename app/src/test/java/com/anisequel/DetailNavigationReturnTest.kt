package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.ui.components.detail.AnimeDetailSubject
import com.anisequel.ui.components.detail.DetailSubjectStack
import com.anisequel.ui.components.detail.DetailSubjectStackViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Back from a pushed route lands on the title page it came from.
 *
 * `SequelDetailSheet` is a dialog owned by its host, not a navigation route.
 * Opening a studio used to clear the host's selected title before pushing, so
 * popping the studio revealed Home instead of the Info page. The fix hides the
 * dialog without clearing the selection, then clears the handoff on resume.
 *
 * The source half is checked here because the failure is window order and back
 * stack state, neither of which a JVM test can compose. The stack and ViewModel
 * halves are exercised directly.
 */
class DetailNavigationReturnTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun page(id: Int, type: String = "ANIME", synopsis: String? = null) =
        AnimeDetailSubject.Media(MediaNode(id = id, type = type, description = synopsis))

    @Test
    fun `a page opened from a person sheet keeps its origin until popped`() {
        val stack = DetailSubjectStack(page(1))

        stack.adoptExternal(page(2), fromPerson = true)
        assertTrue(stack.currentFromPerson)

        // The detail fetch answering the same page must not clear the marker.
        stack.replaceCurrent(page(2, synopsis = "Loaded"))
        assertTrue(stack.currentFromPerson)

        // A relation pushed above it is not itself from a person; popping back
        // to the appearance page restores the marker. Re-adopting the relation
        // after a pushed route must not mark the relation as the appearance.
        stack.push(page(3))
        stack.adoptExternal(page(3, synopsis = "Relation detail"), fromPerson = true)
        assertFalse(stack.currentFromPerson)
        assertTrue(stack.pop())
        assertTrue(stack.currentFromPerson)

        // Back from the appearance page drops the marker with the page.
        assertTrue(stack.pop())
        assertEquals(page(1), stack.current)
        assertFalse(stack.currentFromPerson)
    }

    @Test
    fun `the stack survives a pushed route and clears on final dismissal`() {
        val viewModel = DetailSubjectStackViewModel()
        val stack = viewModel.stackFor(page(1))
        stack.push(page(2))

        assertSame(stack, viewModel.stackFor(page(1)))
        assertEquals(page(2), viewModel.stackFor(page(1)).current)

        viewModel.clear()
        val fresh = viewModel.stackFor(page(1))
        assertNotSame(stack, fresh)
        assertFalse(fresh.canGoBack)
        assertEquals(page(1), fresh.current)
    }

    @Test
    fun `every host hides and restores the detail window across a studio push`() {
        val hosts = listOf(
            "app/src/main/java/com/anisequel/ui/screens/dashboard/DashboardScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/library/LibraryScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/profile/UserProfileScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/studio/StudioScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaSearchScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaScheduleScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nextup/NextUpMediaDetail.kt",
            "app/src/main/java/com/anisequel/ui/screens/recommend/RecommendationMediaSheet.kt"
        )

        for (path in hosts) {
            val host = source(path)
            assertTrue(
                "$path does not remember the shared detail handoff",
                host.contains("val detailHandoff = rememberDetailHandoff()")
            )
            assertTrue(
                "$path keeps drawing its detail window during a pushed route",
                host.contains("!detailHandoff.hidden")
            )
            assertTrue(
                "$path does not hide the detail window before opening a studio",
                host.contains("detailHandoff.onNavigate()")
            )
            assertTrue(
                "$path does not pass the person-origin return wiring",
                host.contains("personOriginKey = profiles.appearanceOriginKey") &&
                    host.contains("onReturnToPerson = { profiles.restoreSuspended() }")
            )
        }
    }

    @Test
    fun `the notification media screen keeps its handoff and adds person-origin return`() {
        val notification = source(
            "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationMediaScreen.kt"
        )

        assertTrue(
            "the existing notification studio handoff is gone",
            notification.contains("studioHandoff = true") &&
                notification.contains("loaded != null && !studioHandoff -> SequelDetailSheet(")
        )
        assertTrue(
            "the notification route does not pass the person-origin return wiring",
            notification.contains("personOriginKey = profiles.appearanceOriginKey") &&
                notification.contains("onReturnToPerson = { profiles.restoreSuspended() }")
        )
        assertTrue(
            "the notification route does not give the person sheet its origin title",
            notification.contains("originKey = shown?.namespaceKey")
        )
    }

    @Test
    fun `the detail window marks appearance pages and unwinds them before generic history`() {
        val sheet = source(
            "app/src/main/java/com/anisequel/ui/components/detail/SequelDetailSheet.kt"
        )
        val dismiss = sheet
            .substringAfter("onDismissRequest = {")
            .substringBefore("properties = DialogProperties")
        val personReturn = dismiss.indexOf("subjectStack.currentFromPerson")
        val genericBack = dismiss.indexOf("subjectStack.canGoBack")

        assertTrue(
            "the detail window is still built from a local remember stack",
            sheet.contains("val stackViewModel = viewModel<DetailSubjectStackViewModel>()") &&
                sheet.contains("val subjectStack = stackViewModel.stackFor(subject)")
        )
        assertTrue(
            "adopting a person appearance does not mark the page as from a person",
            sheet.contains("subjectStack.adoptExternal(subject, fromPerson = true)") &&
                sheet.contains("subjectStack.adoptExternal(subject)")
        )
        assertTrue(
            "Back does not check the person-origin page first: $dismiss",
            personReturn >= 0 && genericBack >= 0 && personReturn < genericBack
        )
        assertTrue(
            "Back must restore the suspended person as well as pop the page",
            dismiss.substring(personReturn, genericBack).contains("onReturnToPerson()")
        )
        assertTrue(
            "closing the window for good does not clear its history",
            sheet.contains("stackViewModel.clear()")
        )
    }

    @Test
    fun `a host appearance tap no longer clears the prior selection before opening`() {
        val hosts = listOf(
            "app/src/main/java/com/anisequel/ui/screens/dashboard/DashboardScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/library/LibraryScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/profile/UserProfileScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/studio/StudioScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaSearchScreen.kt",
            "app/src/main/java/com/anisequel/ui/screens/nova/NovaScheduleScreen.kt"
        )

        for (path in hosts) {
            val host = source(path)
            assertTrue(
                "$path does not drop a suspended person when the Info page is dismissed",
                host.contains("profiles.discardSuspendedAppearance()")
            )
            assertTrue(
                "$path does not hand the person sheet its current title key",
                host.contains("originKey =")
            )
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
