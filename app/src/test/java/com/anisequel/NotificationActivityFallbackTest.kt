package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An activity notification opens the activity, not its comment sheet.
 *
 * The profile feed is the normal destination and scrolls to the post. When the
 * post is older than the loaded pages the feed used to call
 * `onOpenComments`, which meant every activity alert looked like a comment
 * alert. The fallback is now the standalone post card; comments are a sheet
 * opened by the card's own control. These are source checks because the flow
 * lives across a NavHost destination and a Compose effect, neither of which this
 * unit-test source set can compose.
 */
class NotificationActivityFallbackTest {

    private val screen = source("app/src/main/java/com/anisequel/ui/screens/notifications/NotificationActivityScreen.kt")
    private val nav = source("app/src/main/java/com/anisequel/ui/navigation/NotificationNavGraph.kt")
    private val tab = source("app/src/main/java/com/anisequel/ui/screens/profile/ProfileActivityTab.kt")
    private val appNav = source("app/src/main/java/com/anisequel/ui/navigation/AppNavigation.kt")

    @Test
    fun `the standalone activity screen draws the post card first`() {
        assertTrue(
            "the fallback screen must draw the shared ActivityCard instead of jumping to comments",
            screen.contains("ActivityCard(")
        )
        assertTrue(
            "comments open from the card's tap handler",
            screen.contains("onComments = {") &&
                screen.contains("viewModel.openComments(")
        )
        assertTrue(
            "likers open from the card's tap handler",
            screen.contains("onOpenLikers = { viewModel.openLikers(activityId) }")
        )
        assertTrue(
            "a like tap must call the activity like API rather than being inert",
            screen.contains("repository.toggleActivityLike(activityId)")
        )
        assertFalse(
            "the old auto-open fallback navigated away on its own",
            screen.contains("if (comments == null) BackHandler(onBack = onBack)")
        )
    }

    @Test
    fun `the notification route supplies the standalone fallback and replaces itself`() {
        assertTrue(
            "the profile route must be given the standalone activity-post destination",
            nav.contains("onOpenActivityPost = {")
        )
        assertTrue(
            "Back from the standalone post must not return to the empty profile feed",
            nav.contains("popUpTo(AppRoutes.NOTIFICATION_ACTIVITY) { inclusive = true }")
        )
        assertTrue(
            "the standalone post destination must be registered",
            nav.contains("route = AppRoutes.NOTIFICATION_ACTIVITY_POST")
        )
    }

    @Test
    fun `the feed fallback uses the post route when one is supplied`() {
        assertTrue(
            "the feed must know which route to call when the post is not in its rows",
            tab.contains("onOpenActivityPost")
        )
        assertTrue(
            "the fallback must open the post rather than calling onOpenComments",
            tab.contains("openPost(step.activityId)")
        )
    }

    @Test
    fun `AniList links are routed in-app before the external fallback`() {
        assertTrue(
            "the root must provide the AniList link opener beside the profile opener",
            appNav.contains("LocalAniListLinkOpener provides")
        )
        assertTrue(
            "recognised AniList URLs must be parsed and routed through the NavController",
            appNav.contains("AniListLink.parse(url)") &&
                appNav.contains("navController.navigateSingle(routeForAniListLink(link))")
        )
    }

    private fun source(path: String): String =
        File(findProjectRoot(), path).readText()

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
